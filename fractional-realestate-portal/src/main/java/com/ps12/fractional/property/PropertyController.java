package com.ps12.fractional.property;

import com.ps12.fractional.property.dto.PropertyRequest;
import com.ps12.fractional.property.dto.PropertyResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/properties")
public class PropertyController {
    private final PropertyService service;

    public PropertyController(PropertyService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','BROKER','INVESTOR')")
    public Page<PropertyResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return service.search(q, city, type, minPrice, maxPrice, page, size);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('BROKER')")
    public List<PropertyResponse> mine() {
        return service.mine();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','BROKER','INVESTOR')")
    public PropertyResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('BROKER')")
    public PropertyResponse create(@Valid @RequestBody PropertyRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('BROKER')")
    public PropertyResponse update(@PathVariable Long id, @Valid @RequestBody PropertyRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('BROKER')")
    public PropertyResponse submit(@PathVariable Long id) {
        return service.submit(id);
    }
}
