package com.ps12.fractional.payout;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PayoutCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PayoutCalculator() {
    }

    public record Holder(long investorId, int units) {
    }

    public record Share(long investorId, int units, BigDecimal ownershipPct, BigDecimal amount) {
    }

    public static List<Share> calculate(BigDecimal salePrice, int totalUnits, List<Holder> holders) {
        if (salePrice == null || salePrice.signum() <= 0) {
            throw new IllegalArgumentException("Sale price must be positive");
        }
        if (salePrice.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Sale price must have at most 2 decimal places");
        }
        if (totalUnits <= 0) {
            throw new IllegalArgumentException("Total units must be positive");
        }
        if (holders == null || holders.isEmpty()) {
            throw new IllegalArgumentException("Holders must not be empty");
        }

        List<Holder> ordered = new ArrayList<>(holders);
        ordered.sort(Comparator.comparingLong(Holder::investorId));

        Set<Long> seen = new HashSet<>();
        long unitsSum = 0;
        for (Holder holder : ordered) {
            if (holder.units() <= 0) {
                throw new IllegalArgumentException("Holder units must be positive");
            }
            if (!seen.add(holder.investorId())) {
                throw new IllegalArgumentException("Duplicate investor " + holder.investorId());
            }
            unitsSum += holder.units();
        }
        if (unitsSum != totalUnits) {
            throw new IllegalArgumentException("Holder units " + unitsSum + " do not match total units " + totalUnits);
        }

        long totalCents = salePrice.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
        BigInteger totalCentsBig = BigInteger.valueOf(totalCents);
        BigInteger totalUnitsBig = BigInteger.valueOf(totalUnits);

        int size = ordered.size();
        long[] floors = new long[size];
        long[] remainders = new long[size];
        long floorSum = 0;
        for (int i = 0; i < size; i++) {
            BigInteger product = totalCentsBig.multiply(BigInteger.valueOf(ordered.get(i).units()));
            BigInteger[] qr = product.divideAndRemainder(totalUnitsBig);
            floors[i] = qr[0].longValueExact();
            remainders[i] = qr[1].longValueExact();
            floorSum += floors[i];
        }

        long leftover = totalCents - floorSum;

        List<Integer> ranking = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ranking.add(i);
        }
        ranking.sort((a, b) -> {
            int byRemainder = Long.compare(remainders[b], remainders[a]);
            if (byRemainder != 0) {
                return byRemainder;
            }
            return Long.compare(ordered.get(a).investorId(), ordered.get(b).investorId());
        });

        long[] cents = floors.clone();
        for (int k = 0; k < leftover; k++) {
            cents[ranking.get(k)] += 1;
        }

        BigDecimal totalUnitsDecimal = BigDecimal.valueOf(totalUnits);
        List<Share> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Holder holder = ordered.get(i);
            BigDecimal pct = BigDecimal.valueOf(holder.units())
                    .multiply(HUNDRED)
                    .divide(totalUnitsDecimal, 4, RoundingMode.HALF_UP);
            BigDecimal amount = BigDecimal.valueOf(cents[i], 2);
            result.add(new Share(holder.investorId(), holder.units(), pct, amount));
        }
        return List.copyOf(result);
    }
}
