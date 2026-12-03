package com.ps12.fractional.sale;

import com.ps12.fractional.sale.dto.ReconciliationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminReconciliationController {

    private final ReconciliationService reconciliationService;

    @GetMapping("/api/admin/properties/{id}/reconciliation")
    @PreAuthorize("hasRole('ADMIN')")
    public ReconciliationResponse reconcile(@PathVariable("id") Long id) {
        return reconciliationService.reconcile(id);
    }
}
