package com.ps12.fractional.wallet;

import java.math.BigDecimal;
import java.util.Map;
import com.ps12.fractional.common.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallet")
@PreAuthorize("hasRole('INVESTOR')")
public class WalletController {
    private final WalletService service;
    public WalletController(WalletService service){this.service=service;}
    @GetMapping public Map<String,BigDecimal> balance(){return Map.of("balance",service.balance(SecurityUtils.currentUserId()));}
    @PostMapping("/deposit") @ResponseStatus(HttpStatus.OK)
    public Map<String,Object> deposit(@RequestHeader(value="Idempotency-Key",required=false) String key,@Valid @RequestBody DepositRequest body){
        return service.deposit(SecurityUtils.currentUserId(),body.amount(),key);
    }
    @GetMapping("/ledger")
    public Map<String,Object> ledger(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return service.ledgerPage(SecurityUtils.currentUserId(),page,size);
    }
    public record DepositRequest(@DecimalMin("0.01") @DecimalMax("10000000.00") @Digits(integer=8,fraction=2) BigDecimal amount){}
}
