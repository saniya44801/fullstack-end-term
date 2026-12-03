package com.ps12.fractional.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.ledger.LedgerService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {
    private static final BigDecimal MIN = new BigDecimal("0.01");
    private static final BigDecimal MAX = new BigDecimal("10000000.00");
    private final WalletRepository wallets;
    private final LedgerService ledger;
    private final JdbcTemplate jdbc;

    public WalletService(WalletRepository wallets, LedgerService ledger, JdbcTemplate jdbc) {
        this.wallets=wallets; this.ledger=ledger; this.jdbc=jdbc;
    }
    public BigDecimal balance(Long investorId) {
        BigDecimal b=wallets.balance(investorId);
        if (b==null) throw error(ErrorCode.NOT_FOUND,HttpStatus.NOT_FOUND,"Wallet not found");
        return b;
    }
    @Transactional
    public Map<String,Object> deposit(Long investorId, BigDecimal amount, String key) {
        requireKey(key);
        if (amount==null || amount.compareTo(MIN)<0 || amount.compareTo(MAX)>0)
            throw error(ErrorCode.VALIDATION_ERROR,HttpStatus.BAD_REQUEST,"Deposit must be between 0.01 and 10000000.00");
        amount=amount.setScale(2,RoundingMode.UNNECESSARY);
        List<Map<String,Object>> old=jdbc.queryForList("""
            SELECT amount FROM ledger_entries WHERE account=? AND type='DEPOSIT' AND direction='CREDIT' AND idempotency_key=?
            ""","WALLET:"+investorId,key);
        if (!old.isEmpty()) {
            if (((BigDecimal)old.get(0).get("amount")).compareTo(amount)!=0)
                throw error(ErrorCode.IDEMPOTENCY_CONFLICT,HttpStatus.UNPROCESSABLE_ENTITY,"Idempotency key used with another amount");
            return Map.of("balance",balance(investorId),"replayed",true);
        }
        if (wallets.credit(investorId,amount)!=1)
            throw error(ErrorCode.NOT_FOUND,HttpStatus.NOT_FOUND,"Wallet not found");
        ledger.writeBalanced("EXTERNAL:DEMO_FUNDS","WALLET:"+investorId,amount,amount,
            "DEPOSIT","WALLET",investorId,key+":external",key);
        return Map.of("balance",balance(investorId),"replayed",false);
    }
    public Map<String,Object> ledgerPage(Long investorId,int page,int size) {
        int p=Math.max(0,page), s=Math.min(100,Math.max(1,size)), offset=p*s;
        String account="WALLET:"+investorId;
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT id,txn_id,account,direction,amount,type,ref_type,ref_id,created_at
            FROM ledger_entries WHERE account=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
            """,account,s,offset);
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries WHERE account=?",Long.class,account);
        return Map.of("content",rows,"page",p,"size",s,"totalElements",total==null?0L:total);
    }
    private void requireKey(String k) {
        if(k==null||k.isBlank()) throw error(ErrorCode.IDEMPOTENCY_KEY_REQUIRED,HttpStatus.BAD_REQUEST,"Idempotency-Key is required");
        if(k.length()>64) throw error(ErrorCode.VALIDATION_ERROR,HttpStatus.BAD_REQUEST,"Idempotency-Key max length is 64");
    }
    private BusinessException error(ErrorCode c,HttpStatus s,String m){return new BusinessException(c,s,m);}
}
