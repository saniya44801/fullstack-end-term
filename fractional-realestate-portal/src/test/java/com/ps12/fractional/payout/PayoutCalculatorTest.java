package com.ps12.fractional.payout;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayoutCalculatorTest {

    private static PayoutCalculator.Holder holder(long id, int units) {
        return new PayoutCalculator.Holder(id, units);
    }

    private static BigDecimal sum(List<PayoutCalculator.Share> shares) {
        return shares.stream().map(PayoutCalculator.Share::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<BigDecimal> amounts(List<PayoutCalculator.Share> shares) {
        return shares.stream().map(PayoutCalculator.Share::amount).toList();
    }

    @Test
    void awkwardPriceOverThirtyThreeThirtyThreeThirtyFour() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("100000.01"), 100, List.of(holder(1, 33), holder(2, 33), holder(3, 34)));

        assertThat(amounts(shares)).containsExactly(
                new BigDecimal("33000.00"), new BigDecimal("33000.00"), new BigDecimal("34000.01"));
        assertThat(sum(shares)).isEqualByComparingTo("100000.01");
        assertThat(shares.get(0).ownershipPct()).isEqualByComparingTo("33.0000");
        assertThat(shares.get(2).ownershipPct()).isEqualByComparingTo("34.0000");
    }

    @Test
    void singleUnitHolderReceivesEverything() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("12345.67"), 1, List.of(holder(42, 1)));

        assertThat(shares).hasSize(1);
        assertThat(shares.get(0).amount()).isEqualByComparingTo("12345.67");
        assertThat(shares.get(0).ownershipPct()).isEqualByComparingTo("100.0000");
    }

    @Test
    void oneUnitHoldersAcrossManyInvestors() {
        List<PayoutCalculator.Holder> holders = new ArrayList<>();
        for (long id = 1; id <= 10; id++) {
            holders.add(holder(id, 1));
        }
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(new BigDecimal("100.05"), 10, holders);

        assertThat(sum(shares)).isEqualByComparingTo("100.05");
        assertThat(amounts(shares)).containsExactly(
                new BigDecimal("10.01"), new BigDecimal("10.01"), new BigDecimal("10.01"),
                new BigDecimal("10.01"), new BigDecimal("10.01"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"));
    }

    @Test
    void threeEqualHoldersOfTenSplitDeterministically() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("10.00"), 3, List.of(holder(7, 1), holder(3, 1), holder(5, 1)));

        assertThat(shares).extracting(PayoutCalculator.Share::investorId).containsExactly(3L, 5L, 7L);
        assertThat(amounts(shares)).containsExactly(
                new BigDecimal("3.34"), new BigDecimal("3.33"), new BigDecimal("3.33"));
        assertThat(sum(shares)).isEqualByComparingTo("10.00");
    }

    @Test
    void primeTotalUnitsDistributeByLargestRemainder() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("1000.00"), 7, List.of(holder(1, 1), holder(2, 2), holder(3, 4)));

        assertThat(amounts(shares)).containsExactly(
                new BigDecimal("142.86"), new BigDecimal("285.71"), new BigDecimal("571.43"));
        assertThat(sum(shares)).isEqualByComparingTo("1000.00");
    }

    @Test
    void tiesAreBrokenByLowerInvestorId() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("0.01"), 2, List.of(holder(9, 1), holder(4, 1)));

        assertThat(shares).extracting(PayoutCalculator.Share::investorId).containsExactly(4L, 9L);
        assertThat(amounts(shares)).containsExactly(new BigDecimal("0.01"), new BigDecimal("0.00"));
    }

    @Test
    void ownershipPercentageUsesHalfUpAtScaleFour() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("700.00"), 7, List.of(holder(1, 1), holder(2, 2), holder(3, 4)));

        assertThat(shares.get(0).ownershipPct()).isEqualByComparingTo("14.2857");
        assertThat(shares.get(1).ownershipPct()).isEqualByComparingTo("28.5714");
        assertThat(shares.get(2).ownershipPct()).isEqualByComparingTo("57.1429");
    }

    @Test
    void sameInputProducesSameOutputOneThousandTimes() {
        List<PayoutCalculator.Holder> holders = new ArrayList<>(
                List.of(holder(11, 17), holder(4, 29), holder(8, 3), holder(2, 51)));
        List<PayoutCalculator.Share> expected = PayoutCalculator.calculate(new BigDecimal("98765.43"), 100, holders);

        Random random = new Random(7);
        for (int i = 0; i < 1000; i++) {
            List<PayoutCalculator.Holder> shuffled = new ArrayList<>(holders);
            Collections.shuffle(shuffled, random);
            assertThat(PayoutCalculator.calculate(new BigDecimal("98765.43"), 100, shuffled)).isEqualTo(expected);
        }
    }

    @Test
    void randomisedInputsAlwaysSumExactlyAndStayWithinOneCentOfExact() {
        Random random = new Random(20260603);
        for (int trial = 0; trial < 3000; trial++) {
            int holderCount = 1 + random.nextInt(12);
            int total = 0;
            List<PayoutCalculator.Holder> holders = new ArrayList<>();
            for (int i = 0; i < holderCount; i++) {
                int units = 1 + random.nextInt(60);
                total += units;
                holders.add(holder(1000 - i * 7L, units));
            }
            BigDecimal price = BigDecimal.valueOf(1 + Math.abs(random.nextLong() % 5_000_000_000_000L), 2);

            List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(price, total, holders);

            assertThat(sum(shares)).isEqualByComparingTo(price);
            for (PayoutCalculator.Share share : shares) {
                BigDecimal exact = price.multiply(BigDecimal.valueOf(share.units()))
                        .divide(BigDecimal.valueOf(total), 10, java.math.RoundingMode.DOWN);
                BigDecimal diff = share.amount().subtract(exact);
                assertThat(diff).isGreaterThan(new BigDecimal("-0.01")).isLessThan(new BigDecimal("0.01"));
            }
        }
    }

    @Test
    void resultIsOrderedByInvestorIdRegardlessOfInputOrder() {
        List<PayoutCalculator.Share> shares = PayoutCalculator.calculate(
                new BigDecimal("500.00"), 6, List.of(holder(30, 1), holder(10, 2), holder(20, 3)));

        assertThat(shares).extracting(PayoutCalculator.Share::investorId).containsExactly(10L, 20L, 30L);
    }

    @Test
    void rejectsNonPositiveSalePrice() {
        assertThatThrownBy(() -> PayoutCalculator.calculate(BigDecimal.ZERO, 1, List.of(holder(1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PayoutCalculator.calculate(new BigDecimal("-5.00"), 1, List.of(holder(1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PayoutCalculator.calculate(null, 1, List.of(holder(1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMoreThanTwoDecimalPlaces() {
        assertThatThrownBy(() -> PayoutCalculator.calculate(new BigDecimal("10.001"), 1, List.of(holder(1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEmptyHolders() {
        assertThatThrownBy(() -> PayoutCalculator.calculate(new BigDecimal("10.00"), 5, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PayoutCalculator.calculate(new BigDecimal("10.00"), 5, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnitsThatDoNotAddUpToTotal() {
        assertThatThrownBy(() -> PayoutCalculator.calculate(
                new BigDecimal("10.00"), 10, List.of(holder(1, 4), holder(2, 5))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsDuplicateInvestorsAndNonPositiveUnits() {
        assertThatThrownBy(() -> PayoutCalculator.calculate(
                new BigDecimal("10.00"), 4, List.of(holder(1, 2), holder(1, 2))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PayoutCalculator.calculate(
                new BigDecimal("10.00"), 4, List.of(holder(1, 4), holder(2, 0))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
