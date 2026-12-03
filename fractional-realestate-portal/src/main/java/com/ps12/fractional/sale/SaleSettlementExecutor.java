package com.ps12.fractional.sale;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.payout.Payout;
import com.ps12.fractional.payout.PayoutCalculator;
import com.ps12.fractional.payout.PayoutRepository;
import com.ps12.fractional.payout.dto.PayoutResponse;
import com.ps12.fractional.sale.dto.SaleResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SaleSettlementExecutor {

    static final String FUNDED = "FUNDED";
    static final String SOLD = "SOLD";

    private final PortAdapters ports;
    private final SaleRepository saleRepository;
    private final ProceedsLedgerWriter proceedsLedgerWriter;
    private final PayoutRepository payoutRepository;

    @Transactional
    public SaleResponse execute(SettleCommand command) {
        PropertyView property = ports.property(command.propertyId())
                .orElseThrow(() -> notFound(command.propertyId()));
        authorize(property, command);

        if (SOLD.equals(property.status())) {
            return replayStored(command);
        }
        if (!FUNDED.equals(property.status())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Only FUNDED properties can be sold, current status is " + property.status());
        }

        Optional<Instant> claimed = saleRepository.claimSale(command.propertyId(), command.salePrice());
        if (claimed.isEmpty()) {
            SaleState state = saleRepository.state(command.propertyId())
                    .orElseThrow(() -> notFound(command.propertyId()));
            if (SOLD.equals(state.status())) {
                return replayStored(command);
            }
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Only FUNDED properties can be sold, current status is " + state.status());
        }

        List<HolderView> holders = ports.holdersOfProperty(command.propertyId());
        if (holders.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Property has no holders to pay out");
        }

        List<PayoutCalculator.Share> shares = computeShares(command, property, holders);

        proceedsLedgerWriter.postSaleProceeds(command.propertyId(), command.salePrice());

        List<PayoutResponse> responses = new ArrayList<>(shares.size());
        BigDecimal totalPaid = BigDecimal.ZERO;
        for (PayoutCalculator.Share share : shares) {
            Payout saved = payoutRepository.save(Payout.builder()
                    .propertyId(command.propertyId())
                    .investorId(share.investorId())
                    .units(share.units())
                    .ownershipPct(share.ownershipPct())
                    .amount(share.amount())
                    .idempotencyKey(command.idempotencyKey())
                    .build());
            if (share.amount().signum() > 0) {
                ports.creditInvestorFromEscrow(
                        share.investorId(),
                        command.propertyId(),
                        share.amount(),
                        payoutKey(command.propertyId(), share.investorId()),
                        saved.getId());
            }
            totalPaid = totalPaid.add(share.amount());
            responses.add(PayoutResponse.from(saved));
        }

        return new SaleResponse(
                command.propertyId(),
                SOLD,
                command.salePrice(),
                totalPaid,
                claimed.get(),
                responses);
    }

    @Transactional(readOnly = true)
    public SaleResponse replay(SettleCommand command) {
        PropertyView property = ports.property(command.propertyId())
                .orElseThrow(() -> notFound(command.propertyId()));
        authorize(property, command);
        return replayStored(command);
    }

    @Transactional(readOnly = true)
    public boolean isSold(Long propertyId) {
        return saleRepository.state(propertyId).map(state -> SOLD.equals(state.status())).orElse(false);
    }

    static String payoutKey(Long propertyId, Long investorId) {
        return "payout:" + propertyId + ":" + investorId;
    }

    private SaleResponse replayStored(SettleCommand command) {
        SaleState state = saleRepository.state(command.propertyId())
                .orElseThrow(() -> notFound(command.propertyId()));
        if (!SOLD.equals(state.status())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Property is not sold, current status is " + state.status());
        }
        List<Payout> stored = payoutRepository.findByPropertyIdOrderByInvestorIdAsc(command.propertyId());
        boolean sameKey = !stored.isEmpty()
                && stored.stream().allMatch(p -> Objects.equals(p.getIdempotencyKey(), command.idempotencyKey()));
        boolean samePrice = state.salePrice() != null && state.salePrice().compareTo(command.salePrice()) == 0;

        if (!sameKey) {
            throw new BusinessException(ErrorCode.ALREADY_SETTLED, HttpStatus.CONFLICT,
                    "Property " + command.propertyId() + " has already been settled");
        }
        if (!samePrice) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY,
                    "Idempotency key was already used with a different sale price");
        }

        BigDecimal totalPaid = stored.stream().map(Payout::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<PayoutResponse> responses = stored.stream().map(PayoutResponse::from).toList();
        return new SaleResponse(command.propertyId(), SOLD, state.salePrice(), totalPaid, state.soldAt(), responses);
    }

    private List<PayoutCalculator.Share> computeShares(SettleCommand command, PropertyView property,
                                                       List<HolderView> holders) {
        List<PayoutCalculator.Holder> input = holders.stream()
                .map(h -> new PayoutCalculator.Holder(h.investorId(), h.units()))
                .toList();
        try {
            return PayoutCalculator.calculate(command.salePrice(), property.totalUnits(), input);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Cannot compute payouts: " + e.getMessage());
        }
    }

    private static void authorize(PropertyView property, SettleCommand command) {
        if (command.admin()) {
            return;
        }
        if (!Objects.equals(property.brokerId(), command.actorId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN,
                    "Only the owning broker or an admin can settle this sale");
        }
    }

    private static BusinessException notFound(Long propertyId) {
        return new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND,
                "Property " + propertyId + " not found");
    }
}
