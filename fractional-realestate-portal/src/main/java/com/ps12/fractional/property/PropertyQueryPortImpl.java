package com.ps12.fractional.property;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.common.port.PropertyQueryPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PropertyQueryPortImpl implements PropertyQueryPort {
    private final PropertyRepository repository;

    public PropertyQueryPortImpl(PropertyRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public PropertySummary findSummary(Long id) {
        Property property = repository.findById(id).orElseThrow(() ->
                new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, "Property not found"));
        return new PropertySummary(
                property.getId(),
                property.getBrokerId(),
                property.getTitle(),
                property.getCity(),
                property.getStatus(),
                property.getTotalUnits(),
                property.getUnitsSold(),
                property.getUnitPrice(),
                property.getSalePrice()
        );
    }
}
