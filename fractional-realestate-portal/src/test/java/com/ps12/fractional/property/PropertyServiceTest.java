package com.ps12.fractional.property;

import com.ps12.fractional.common.security.JwtService;
import com.ps12.fractional.property.dto.PropertyRequest;
import com.ps12.fractional.property.dto.PropertyResponse;
import com.ps12.fractional.user.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PropertyServiceTest {
    private final PropertyRepository repository = mock(PropertyRepository.class);
    private final PropertyService service = new PropertyService(repository, new PropertyStateMachine());

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void brokerCreatesDraftOwnedByAuthenticatedUser() {
        authenticate(41L, Role.BROKER);
        when(repository.save(any(Property.class))).thenAnswer(invocation -> {
            Property property = invocation.getArgument(0);
            property.setId(9L);
            property.setCreatedAt(java.time.Instant.now());
            property.setUpdatedAt(property.getCreatedAt());
            return property;
        });
        PropertyResponse response = service.create(request());
        assertEquals(9L, response.id());
        assertEquals(41L, response.brokerId());
        assertEquals(PropertyStatus.DRAFT, response.status());
        assertEquals(12, response.unitsAvailable());
    }

    @Test
    void createRejectsInconsistentPropertyValuation() {
        authenticate(41L, Role.BROKER);
        PropertyRequest invalid = new PropertyRequest("Homes", "Description", "Pune", "Residential",
                new BigDecimal("100000.00"), 10, new BigDecimal("9000.00"));
        assertThrows(RuntimeException.class, () -> service.create(invalid));
        verify(repository, never()).save(any());
    }

    @Test
    void brokerCanSubmitOwnedDraft() {
        authenticate(41L, Role.BROKER);
        Property property = Property.builder().id(9L).brokerId(41L).status(PropertyStatus.DRAFT)
                .totalUnits(12).unitsSold(0).build();
        when(repository.findById(9L)).thenReturn(Optional.of(property));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        PropertyResponse response = service.submit(9L);
        assertEquals(PropertyStatus.PENDING_APPROVAL, response.status());
    }

    @Test
    void adminCanApprovePendingProperty() {
        Property property = Property.builder().id(9L).brokerId(41L).status(PropertyStatus.PENDING_APPROVAL)
                .totalUnits(12).unitsSold(0).build();
        when(repository.findById(9L)).thenReturn(Optional.of(property));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        PropertyResponse response = service.approve(9L);
        assertEquals(PropertyStatus.LISTED, response.status());
    }

    private void authenticate(Long userId, Role role) {
        JwtService.TokenPayload principal = new JwtService.TokenPayload(userId, "test@example.com", role);
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private PropertyRequest request() {
        return new PropertyRequest("Homes", "Description", "Pune", "Residential",
                new BigDecimal("120000.00"), 12, new BigDecimal("10000.00"));
    }
}
