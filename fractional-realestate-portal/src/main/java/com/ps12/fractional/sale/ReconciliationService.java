package com.ps12.fractional.sale;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.payout.PayoutRepository;
import com.ps12.fractional.sale.dto.ReconciliationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class ReconciliationService {

    private final PortAdapters ports;
    private final SaleRepository saleRepository;
    private final PayoutRepository payoutRepository;

    @Transactional(readOnly = true)
    public ReconciliationResponse reconcile(Long propertyId) {
        PropertyView property = ports.property(propertyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND,
                        "Property " + propertyId + " not found"));
        SaleState state = saleRepository.state(propertyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND,
                        "Property " + propertyId + " not found"));

        BigDecimal totalInvested = saleRepository.totalInvested(propertyId);
        BigDecimal paid = payoutRepository.sumAmountByPropertyId(propertyId);
        BigDecimal totalPaidOut = paid == null ? BigDecimal.ZERO : paid;
        BigDecimal escrow = ports.escrowBalance(propertyId);
        long unitsSum = ports.holdersOfProperty(propertyId).stream().mapToLong(HolderView::units).sum();

        boolean sold = SaleSettlementExecutor.SOLD.equals(state.status());
        boolean unitsMatch = unitsSum == property.totalUnits();
        boolean escrowMatches = escrow.compareTo(totalInvested) == 0;
        boolean payoutMatches = sold
                ? state.salePrice() != null && totalPaidOut.compareTo(state.salePrice()) == 0
                : totalPaidOut.signum() == 0;

        return new ReconciliationResponse(
                propertyId,
                state.status(),
                totalInvested,
                state.salePrice(),
                totalPaidOut,
                escrow,
                unitsSum,
                property.totalUnits(),
                unitsMatch && escrowMatches && payoutMatches);
    }
}
