package com.ps12.fractional.investment;

import java.math.BigDecimal;
import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.common.port.WalletLedgerPort;
import com.ps12.fractional.ledger.LedgerService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class WalletLedgerAdapter implements WalletLedgerPort {
    private final JdbcTemplate jdbc; private final LedgerService ledger;
    public WalletLedgerAdapter(JdbcTemplate jdbc,LedgerService ledger){this.jdbc=jdbc;this.ledger=ledger;}

    @Override @Transactional(propagation=Propagation.MANDATORY)
    public void debitInvestorToEscrow(Long investorId,Long propertyId,BigDecimal amount,String idemKey,Long refId){
        if(posted("WALLET:"+investorId,"INVESTMENT",idemKey))return;
        int n=jdbc.update("UPDATE wallets SET balance=balance-? WHERE user_id=? AND balance>=?",amount,investorId,amount);
        if(n==0)throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,HttpStatus.CONFLICT,"Insufficient wallet funds");
        ledger.writeBalanced("WALLET:"+investorId,"ESCROW:"+propertyId,amount,amount,"INVESTMENT","INVESTMENT",refId,idemKey+":d",idemKey+":c");
    }
    @Override @Transactional(propagation=Propagation.MANDATORY)
    public void creditInvestorFromEscrow(Long investorId,Long propertyId,BigDecimal amount,String idemKey,Long refId){
        if(posted("WALLET:"+investorId,"PAYOUT",idemKey))return;
        if(escrowBalance(propertyId).compareTo(amount)<0)
            throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,HttpStatus.CONFLICT,"Escrow balance is insufficient");
        int n=jdbc.update("UPDATE wallets SET balance=balance+? WHERE user_id=?",amount,investorId);
        if(n==0)throw new BusinessException(ErrorCode.NOT_FOUND,HttpStatus.NOT_FOUND,"Wallet not found");
        ledger.writeBalanced("ESCROW:"+propertyId,"WALLET:"+investorId,amount,amount,"PAYOUT","PAYOUT",refId,idemKey+":d",idemKey+":c");
    }
    @Override @Transactional(propagation=Propagation.MANDATORY)
    public void postSaleProceedsToEscrow(Long propertyId, BigDecimal amount, String idemKey, Long refId) {
        if (idemKey == null || idemKey.isBlank())
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED, HttpStatus.BAD_REQUEST,
                "Idempotency key is required");
        if (posted("ESCROW:" + propertyId, "SALE_PROCEEDS", idemKey)) return;
        ledger.writeBalanced("EXTERNAL:SALE_PROCEEDS", "ESCROW:" + propertyId,
            amount, amount, "SALE_PROCEEDS", "SALE", refId, idemKey + ":d", idemKey + ":c");
    }

    @Override @Transactional(propagation=Propagation.MANDATORY,readOnly=true)
    public BigDecimal escrowBalance(Long propertyId){
        BigDecimal b=jdbc.queryForObject("""
            SELECT COALESCE(SUM(CASE WHEN direction='CREDIT' THEN amount ELSE -amount END),0)
            FROM ledger_entries WHERE account=?
            """,BigDecimal.class,"ESCROW:"+propertyId);
        return b==null?BigDecimal.ZERO.setScale(2):b;
    }
    private boolean posted(String account,String type,String key){
        Integer n=jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries WHERE account=? AND type=? AND idempotency_key=?",Integer.class,account,type,key+":c");
        return n!=null&&n>0;
    }
}
