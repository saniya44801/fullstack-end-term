package com.ps12.fractional.investment;

import java.util.List;
import java.util.Map;
import com.ps12.fractional.common.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@PreAuthorize("hasRole('INVESTOR')")
public class InvestmentController {
    private final InvestmentService service; private final InvestmentRepository repo;
    public InvestmentController(InvestmentService service,InvestmentRepository repo){this.service=service;this.repo=repo;}
    @PostMapping("/api/properties/{id}/investments") @ResponseStatus(HttpStatus.OK)
    public Map<String,Object> invest(@PathVariable Long id,
        @RequestHeader(value="Idempotency-Key",required=false) String key,@Valid @RequestBody InvestRequest body){
        return service.invest(SecurityUtils.currentUserId(),id,body.units(),key);
    }
    @GetMapping("/api/investments/mine") public List<Map<String,Object>> mine(){return repo.mine(SecurityUtils.currentUserId());}
    public record InvestRequest(@Min(1) int units){}
}
