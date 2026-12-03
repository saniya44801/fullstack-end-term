package com.ps12.fractional.property;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Component
public class PropertyStateMachine {
    private static final Map<PropertyStatus, Set<PropertyStatus>> TRANSITIONS = new EnumMap<>(PropertyStatus.class);

    static {
        TRANSITIONS.put(PropertyStatus.DRAFT, EnumSet.of(PropertyStatus.PENDING_APPROVAL));
        TRANSITIONS.put(PropertyStatus.PENDING_APPROVAL, EnumSet.of(PropertyStatus.LISTED, PropertyStatus.REJECTED));
        TRANSITIONS.put(PropertyStatus.REJECTED, EnumSet.of(PropertyStatus.DRAFT, PropertyStatus.PENDING_APPROVAL));
        TRANSITIONS.put(PropertyStatus.LISTED, EnumSet.of(PropertyStatus.FUNDED));
        TRANSITIONS.put(PropertyStatus.FUNDED, EnumSet.of(PropertyStatus.SOLD));
        TRANSITIONS.put(PropertyStatus.SOLD, EnumSet.noneOf(PropertyStatus.class));
    }

    public void requireTransition(PropertyStatus from, PropertyStatus to) {
        if (from == null || to == null || !TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT,
                    "Property cannot transition from " + from + " to " + to);
        }
    }

    public void transition(Property property, PropertyStatus target) {
        requireTransition(property.getStatus(), target);
        property.setStatus(target);
        if (target != PropertyStatus.REJECTED) {
            property.setRejectionReason(null);
        }
    }
}
