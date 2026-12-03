package com.ps12.fractional.property;

import com.ps12.fractional.property.dto.PropertyDecisionRequest;
import com.ps12.fractional.property.dto.PropertyResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/properties")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPropertyController {
    private final PropertyService service;

    public AdminPropertyController(PropertyService service) {
        this.service = service;
    }

    @GetMapping("/pending")
    public List<PropertyResponse> pending() {
        return service.pending();
    }

    @PostMapping("/{id}/approve")
    public PropertyResponse approve(@PathVariable Long id) {
        return service.approve(id);
    }

    @PostMapping("/{id}/reject")
    public PropertyResponse reject(@PathVariable Long id, @Valid @RequestBody PropertyDecisionRequest request) {
        return service.reject(id, request.reason());
    }
}
