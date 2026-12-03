package com.ps12.fractional.common.port;

import java.math.BigDecimal;

public interface WalletLedgerPort {

    void debitInvestorToEscrow(Long investorId, Long propertyId, BigDecimal amount, String idemKey, Long refId);

    void creditInvestorFromEscrow(Long investorId, Long propertyId, BigDecimal amount, String idemKey, Long refId);

    BigDecimal escrowBalance(Long propertyId);

    default void postSaleProceedsToEscrow(Long propertyId, BigDecimal amount, String idemKey, Long refId) {
        throw new UnsupportedOperationException("postSaleProceedsToEscrow is not implemented by this WalletLedgerPort");
    }
}
