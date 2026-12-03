package com.ps12.fractional.payout;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PayoutRepository extends JpaRepository<Payout, Long> {

    List<Payout> findByPropertyIdOrderByInvestorIdAsc(Long propertyId);

    List<Payout> findByInvestorIdOrderByPropertyIdAsc(Long investorId);

    @Query("select sum(p.amount) from Payout p where p.propertyId = :propertyId")
    BigDecimal sumAmountByPropertyId(@Param("propertyId") Long propertyId);
}
