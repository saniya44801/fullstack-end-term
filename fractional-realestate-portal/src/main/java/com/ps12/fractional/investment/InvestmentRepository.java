package com.ps12.fractional.investment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InvestmentRepository {
    private final JdbcTemplate jdbc;
    public InvestmentRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public Map<String,Object> find(Long investorId,String key){
        List<Map<String,Object>> r=jdbc.queryForList("SELECT id,property_id,units,amount,request_hash FROM investments WHERE investor_id=? AND idempotency_key=?",investorId,key);
        return r.isEmpty()?null:r.get(0);
    }
    public int reserve(Long propertyId,int n){
        return jdbc.update("""
            UPDATE properties SET units_sold=units_sold+?
            WHERE id=? AND status='LISTED' AND units_sold+?<=total_units
            """,n,propertyId,n);
    }
    public int debit(Long investorId,BigDecimal amount){
        return jdbc.update("UPDATE wallets SET balance=balance-? WHERE user_id=? AND balance>=?",amount,investorId,amount);
    }
    public Long insert(Long propertyId,Long investorId,int units,BigDecimal amount,String key,String hash){
        jdbc.update("""
            INSERT INTO investments(property_id,investor_id,units,amount,idempotency_key,request_hash,created_at)
            VALUES(?,?,?,?,?,?,now())
            """,propertyId,investorId,units,amount,key,hash);
        return jdbc.queryForObject("SELECT id FROM investments WHERE investor_id=? AND idempotency_key=?",Long.class,investorId,key);
    }
    public void upsertHolding(Long propertyId,Long investorId,int units){
        jdbc.update("""
            INSERT INTO holdings(property_id,investor_id,units,updated_at) VALUES(?,?,?,now())
            ON CONFLICT(property_id,investor_id) DO UPDATE SET units=holdings.units+EXCLUDED.units,updated_at=now()
            """,propertyId,investorId,units);
    }
    public void markFunded(Long propertyId){
        jdbc.update("UPDATE properties SET status='FUNDED' WHERE id=? AND status='LISTED' AND units_sold=total_units",propertyId);
    }
    public Map<String,Object> property(Long id){
        List<Map<String,Object>> r=jdbc.queryForList("SELECT id,status,total_units,units_sold,unit_price FROM properties WHERE id=?",id);
        return r.isEmpty()?null:r.get(0);
    }
    public BigDecimal walletBalance(Long userId){return jdbc.queryForObject("SELECT balance FROM wallets WHERE user_id=?",BigDecimal.class,userId);}
    public List<Map<String,Object>> mine(Long investorId){
        return jdbc.queryForList("""
            SELECT i.id investment_id,i.property_id,i.units,i.amount,i.created_at,p.title,p.city,p.status
            FROM investments i JOIN properties p ON p.id=i.property_id
            WHERE i.investor_id=? ORDER BY i.created_at DESC,i.id DESC
            """,investorId);
    }
}
