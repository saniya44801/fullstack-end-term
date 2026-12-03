package com.ps12.fractional.portfolio;

import com.ps12.fractional.common.security.SecurityUtils;
import com.ps12.fractional.portfolio.dto.PortfolioResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PortfolioController {

    private final PortfolioService portfolioService;

    @GetMapping("/api/portfolio")
    @PreAuthorize("hasRole('INVESTOR')")
    public PortfolioResponse portfolio() {
        return portfolioService.build(SecurityUtils.currentUserId());
    }
}
