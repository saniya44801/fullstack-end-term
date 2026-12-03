package com.ps12.fractional.sale;

import com.ps12.fractional.common.security.SecurityUtils;
import com.ps12.fractional.payout.dto.PayoutResponse;
import com.ps12.fractional.sale.dto.SaleRequest;
import com.ps12.fractional.sale.dto.SaleResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class SaleController {

    private final SaleService saleService;

    @PostMapping("/api/properties/{id}/sale")
    @PreAuthorize("hasAnyRole('BROKER','ADMIN')")
    public SaleResponse settle(@PathVariable("id") Long id,
                               @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                               @Valid @RequestBody SaleRequest request,
                               Authentication authentication) {
        SettleCommand command = new SettleCommand(
                id,
                request.salePrice(),
                idempotencyKey,
                SecurityUtils.currentUserId(),
                isAdmin(authentication));
        return saleService.settle(command);
    }

    @GetMapping("/api/properties/{id}/payouts")
    @PreAuthorize("hasAnyRole('BROKER','ADMIN')")
    public List<PayoutResponse> payouts(@PathVariable("id") Long id, Authentication authentication) {
        return saleService.payoutsFor(id, SecurityUtils.currentUserId(), isAdmin(authentication));
    }

    static boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
