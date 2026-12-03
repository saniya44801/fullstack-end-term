package com.ps12.fractional.investment;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.common.port.PropertyQueryPort;
import com.ps12.fractional.ledger.LedgerService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvestmentService {
    private final InvestmentRepository repo;
    private final LedgerService ledger;
    private final PropertyQueryPort propertyPort;
    public InvestmentService(InvestmentRepository repo,LedgerService ledger,PropertyQueryPort propertyPort){
        this.repo=repo;this.ledger=ledger;this.propertyPort=propertyPort;
    }

    @Transactional
    public Map<String,Object> invest(Long investorId,Long propertyId,int units,String key){
        requireKey(key);
        if(units<1) throw error(ErrorCode.VALIDATION_ERROR,HttpStatus.BAD_REQUEST,"Units must be at least 1");
        String hash=propertyId+":"+units;
        Map<String,Object> prior=repo.find(investorId,key);
        if(prior!=null)return replay(prior,hash,investorId);

        Object summary=propertyPort.findSummary(propertyId);
        if(summary==null)throw error(ErrorCode.NOT_FOUND,HttpStatus.NOT_FOUND,"Property not found");
        BigDecimal price=new BigDecimal(String.valueOf(access(summary,"unitPrice")));
        BigDecimal amount=price.multiply(BigDecimal.valueOf(units)).setScale(2,RoundingMode.UNNECESSARY);

        if(repo.reserve(propertyId,units)==0){
            Object latest=propertyPort.findSummary(propertyId);
            if(latest==null)throw error(ErrorCode.NOT_FOUND,HttpStatus.NOT_FOUND,"Property not found");
            if(!"LISTED".equals(String.valueOf(access(latest,"status"))))
                throw error(ErrorCode.INVALID_STATE,HttpStatus.CONFLICT,"Property is not LISTED");
            throw error(ErrorCode.INSUFFICIENT_UNITS,HttpStatus.CONFLICT,"Not enough units available");
        }
        if(repo.debit(investorId,amount)==0)
            throw error(ErrorCode.INSUFFICIENT_FUNDS,HttpStatus.CONFLICT,"Insufficient wallet funds");
        try{
            ledger.writeBalanced("WALLET:"+investorId,"ESCROW:"+propertyId,amount,amount,
                "INVESTMENT","PROPERTY",propertyId,"investment:"+key+":debit","investment:"+key+":credit");
            Long id=repo.insert(propertyId,investorId,units,amount,key,hash);
            repo.upsertHolding(propertyId,investorId,units);
            repo.markFunded(propertyId);
            Map<String,Object> p=repo.property(propertyId);
            return response(id,propertyId,units,amount,investorId,p);
        }catch(DataIntegrityViolationException duplicate){
            // The unique (investor_id,idempotency_key) constraint is the final concurrency guard.
            // The surrounding transaction rolls back; the client can retry the same key to read the winner.
            throw duplicate;
        }
    }
    private Map<String,Object> replay(Map<String,Object> r,String hash,Long investorId){
        if(!hash.equals(String.valueOf(r.get("request_hash"))))
            throw error(ErrorCode.IDEMPOTENCY_CONFLICT,HttpStatus.UNPROCESSABLE_ENTITY,"Idempotency key used with another request");
        Long propertyId=((Number)r.get("property_id")).longValue();
        return response(((Number)r.get("id")).longValue(),propertyId,((Number)r.get("units")).intValue(),
            (BigDecimal)r.get("amount"),investorId,repo.property(propertyId));
    }
    private Map<String,Object> response(Long id,Long propertyId,int units,BigDecimal amount,Long investorId,Map<String,Object> p){
        int available=((Number)p.get("total_units")).intValue()-((Number)p.get("units_sold")).intValue();
        return Map.of("investmentId",id,"propertyId",propertyId,"units",units,"amount",amount,
            "walletBalance",repo.walletBalance(investorId),"propertyStatus",p.get("status"),"unitsAvailable",available);
    }
    private Object access(Object record,String name){
        try{Method m=record.getClass().getMethod(name);return m.invoke(record);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Property summary missing accessor "+name,e);}
    }
    private void requireKey(String k){
        if(k==null||k.isBlank())throw error(ErrorCode.IDEMPOTENCY_KEY_REQUIRED,HttpStatus.BAD_REQUEST,"Idempotency-Key is required");
        if(k.length()>64)throw error(ErrorCode.VALIDATION_ERROR,HttpStatus.BAD_REQUEST,"Idempotency-Key max length is 64");
    }
    private BusinessException error(ErrorCode c,HttpStatus s,String m){return new BusinessException(c,s,m);}
}
