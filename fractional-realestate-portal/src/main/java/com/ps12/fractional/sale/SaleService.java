package com.ps12.fractional.sale;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.payout.PayoutRepository;
import com.ps12.fractional.payout.dto.PayoutResponse;
import com.ps12.fractional.sale.dto.SaleResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SaleService {

    static final int MAX_KEY_LENGTH = 64;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999999.99");

    private final SaleSettlementExecutor executor;
    private final PortAdapters ports;
    private final PayoutRepository payoutRepository;

    public SaleResponse settle(SettleCommand raw) {
        SettleCommand command = normalize(raw);
        try {
            return executor.execute(command);
        } catch (DataIntegrityViolationException e) {
            if (!executor.isSold(command.propertyId())) {
                throw e;
            }
            return executor.replay(command);
        }
    }

    @Transactional(readOnly = true)
    public List<PayoutResponse> payoutsFor(Long propertyId, Long actorId, boolean admin) {
        PropertyView property = ports.property(propertyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND,
                        "Property " + propertyId + " not found"));
        if (!admin && !Objects.equals(property.brokerId(), actorId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN,
                    "Only the owning broker or an admin can view payouts");
        }
        return payoutRepository.findByPropertyIdOrderByInvestorIdAsc(propertyId).stream()
                .map(PayoutResponse::from)
                .toList();
    }

    static SettleCommand normalize(SettleCommand command) {
        String key = command.idempotencyKey();
        if (key == null || key.isBlank()) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED, HttpStatus.BAD_REQUEST,
                    "Idempotency-Key header is required");
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        BigDecimal price = command.salePrice();
        if (price == null || price.signum() <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST,
                    "salePrice must be greater than zero");
        }
        if (price.stripTrailingZeros().scale() > 2) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST,
                    "salePrice must have at most 2 decimal places");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST,
                    "salePrice is too large");
        }
        return new SettleCommand(command.propertyId(), price.setScale(2), key.trim(), command.actorId(), command.admin());
    }
}
