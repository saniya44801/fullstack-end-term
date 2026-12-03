package com.ps12.fractional.portfolio;

import com.ps12.fractional.payout.Payout;
import com.ps12.fractional.payout.PayoutRepository;
import com.ps12.fractional.portfolio.dto.PortfolioHolding;
import com.ps12.fractional.portfolio.dto.PortfolioResponse;
import com.ps12.fractional.portfolio.dto.PortfolioTotals;
import com.ps12.fractional.sale.HolderView;
import com.ps12.fractional.sale.PortAdapters;
import com.ps12.fractional.sale.PropertyView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PortfolioService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final PortAdapters ports;
    private final PayoutRepository payoutRepository;
    private final PortfolioRepository portfolioRepository;

    @Transactional(readOnly = true)
    public PortfolioResponse build(Long investorId) {
        BigDecimal walletBalance = portfolioRepository.walletBalance(investorId);

        Map<Long, BigDecimal> payoutByProperty = new HashMap<>();
        for (Payout payout : payoutRepository.findByInvestorIdOrderByPropertyIdAsc(investorId)) {
            payoutByProperty.merge(payout.getPropertyId(), payout.getAmount(), BigDecimal::add);
        }

        List<HolderView> held = new ArrayList<>(ports.holdingsOfInvestor(investorId));
        held.sort(Comparator.comparing(HolderView::propertyId));

        List<PortfolioHolding> holdings = new ArrayList<>();
        long totalUnits = 0;
        BigDecimal totalInvested = ZERO;
        BigDecimal totalCurrent = ZERO;
        BigDecimal totalPayout = ZERO;

        for (HolderView holder : held) {
            if (holder.units() <= 0) {
                continue;
            }
            Optional<PropertyView> found = ports.property(holder.propertyId());
            if (found.isEmpty()) {
                continue;
            }
            PropertyView property = found.get();
            BigDecimal units = BigDecimal.valueOf(holder.units());
            BigDecimal ownershipPct = property.totalUnits() > 0
                    ? units.multiply(HUNDRED).divide(BigDecimal.valueOf(property.totalUnits()), 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(4);
            BigDecimal invested = units.multiply(property.unitPrice()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal payoutReceived = payoutByProperty.getOrDefault(holder.propertyId(), ZERO).setScale(2, RoundingMode.HALF_UP);
            boolean sold = "SOLD".equals(property.status());
            BigDecimal currentValue = sold ? payoutReceived : invested;

            holdings.add(new PortfolioHolding(
                    holder.propertyId(),
                    property.title(),
                    property.city(),
                    property.status(),
                    holder.units(),
                    ownershipPct,
                    invested,
                    currentValue,
                    payoutReceived));

            totalUnits += holder.units();
            totalInvested = totalInvested.add(invested);
            totalCurrent = totalCurrent.add(currentValue);
            totalPayout = totalPayout.add(payoutReceived);
        }

        PortfolioTotals totals = new PortfolioTotals(
                holdings.size(),
                totalUnits,
                totalInvested,
                totalCurrent,
                totalPayout,
                totalCurrent.subtract(totalInvested));

        return new PortfolioResponse(walletBalance, holdings, totals);
    }
}
