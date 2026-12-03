package com.ps12.fractional.sale;

import com.ps12.fractional.common.port.HoldingQueryPort;
import com.ps12.fractional.common.port.PropertyQueryPort;
import com.ps12.fractional.common.port.WalletLedgerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class PortAdapters {

    private final PropertyQueryPort propertyQueryPort;
    private final HoldingQueryPort holdingQueryPort;
    private final WalletLedgerPort walletLedgerPort;

    public Optional<PropertyView> property(Long propertyId) {
        Object raw = propertyQueryPort.findSummary(propertyId);
        if (raw instanceof Optional<?> optional) {
            raw = optional.orElse(null);
        }
        if (raw == null) {
            return Optional.empty();
        }
        return Optional.of(new PropertyView(
                toLong(read(raw, "id")),
                toLong(read(raw, "brokerId")),
                toText(read(raw, "title")),
                toText(read(raw, "city")),
                toText(read(raw, "status")),
                toInt(read(raw, "totalUnits")),
                toInt(read(raw, "unitsSold")),
                toDecimal(read(raw, "unitPrice")),
                toDecimal(read(raw, "salePrice"))));
    }

    public List<HolderView> holdersOfProperty(Long propertyId) {
        Collection<?> raw = holdingQueryPort.holdingsForProperty(propertyId);
        List<HolderView> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        for (Object item : raw) {
            result.add(new HolderView(toLong(read(item, "investorId")), propertyId, toInt(read(item, "units"))));
        }
        return result;
    }

    public List<HolderView> holdingsOfInvestor(Long investorId) {
        Collection<?> raw = holdingQueryPort.holdingsForInvestor(investorId);
        List<HolderView> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        for (Object item : raw) {
            result.add(new HolderView(investorId, toLong(read(item, "propertyId")), toInt(read(item, "units"))));
        }
        return result;
    }

    public BigDecimal escrowBalance(Long propertyId) {
        BigDecimal balance = toDecimal(walletLedgerPort.escrowBalance(propertyId));
        return balance == null ? BigDecimal.ZERO : balance;
    }

    public void creditInvestorFromEscrow(Long investorId, Long propertyId, BigDecimal amount, String idempotencyKey, Long refId) {
        walletLedgerPort.creditInvestorFromEscrow(investorId, propertyId, amount, idempotencyKey, refId);
    }

    private static Object read(Object target, String name) {
        Class<?> type = target.getClass();
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String candidate : new String[] {name, "get" + capitalized, "is" + capitalized}) {
            try {
                Method method = type.getMethod(candidate);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
                continue;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read " + name + " from " + type.getSimpleName(), e);
            }
        }
        throw new IllegalStateException("Port result " + type.getSimpleName() + " has no accessor for " + name);
    }

    private static Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static int toInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static String toText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        return String.valueOf(value);
    }

    private static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return new BigDecimal(String.valueOf(value));
    }
}
