package com.ps12.fractional.property;

import com.ps12.fractional.common.error.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PropertyStateMachineTest {
    private final PropertyStateMachine machine = new PropertyStateMachine();

    @Test
    void draftCanBeSubmittedForApproval() {
        assertDoesNotThrow(() -> machine.requireTransition(PropertyStatus.DRAFT, PropertyStatus.PENDING_APPROVAL));
    }

    @Test
    void pendingApprovalCanBeApprovedOrRejected() {
        assertDoesNotThrow(() -> machine.requireTransition(PropertyStatus.PENDING_APPROVAL, PropertyStatus.LISTED));
        assertDoesNotThrow(() -> machine.requireTransition(PropertyStatus.PENDING_APPROVAL, PropertyStatus.REJECTED));
    }

    @Test
    void rejectedPropertyCanBeResubmitted() {
        assertDoesNotThrow(() -> machine.requireTransition(PropertyStatus.REJECTED, PropertyStatus.PENDING_APPROVAL));
    }

    @Test
    void listedPropertyCannotReturnToDraft() {
        assertThrows(BusinessException.class, () -> machine.requireTransition(PropertyStatus.LISTED, PropertyStatus.DRAFT));
    }

    @Test
    void soldPropertyIsTerminal() {
        assertThrows(BusinessException.class, () -> machine.requireTransition(PropertyStatus.SOLD, PropertyStatus.LISTED));
    }

    @Test
    void transitionUpdatesStatusAndClearsOldRejectionReason() {
        Property property = Property.builder().status(PropertyStatus.REJECTED).rejectionReason("Incomplete documents").build();
        machine.transition(property, PropertyStatus.PENDING_APPROVAL);
        assertEquals(PropertyStatus.PENDING_APPROVAL, property.getStatus());
        assertNull(property.getRejectionReason());
    }
}
