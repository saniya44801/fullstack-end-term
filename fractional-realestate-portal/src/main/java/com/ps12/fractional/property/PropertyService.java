package com.ps12.fractional.property;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.common.security.SecurityUtils;
import com.ps12.fractional.property.dto.PropertyRequest;
import com.ps12.fractional.property.dto.PropertyResponse;
import com.ps12.fractional.user.Role;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class PropertyService {
    private final PropertyRepository repository;
    private final PropertyStateMachine stateMachine;

    public PropertyService(PropertyRepository repository, PropertyStateMachine stateMachine) {
        this.repository = repository;
        this.stateMachine = stateMachine;
    }

    public PropertyResponse create(PropertyRequest request) {
        validateAmounts(request);
        Property property = Property.builder()
                .brokerId(SecurityUtils.currentUserId())
                .title(request.title().trim())
                .description(clean(request.description()))
                .city(request.city().trim())
                .propertyType(request.propertyType().trim())
                .totalValue(request.totalValue())
                .totalUnits(request.totalUnits())
                .unitPrice(request.unitPrice())
                .unitsSold(0)
                .status(PropertyStatus.DRAFT)
                .build();
        return PropertyResponse.from(repository.save(property));
    }

    public PropertyResponse update(Long id, PropertyRequest request) {
        validateAmounts(request);
        Property property = ownedDraft(id);
        property.setTitle(request.title().trim());
        property.setDescription(clean(request.description()));
        property.setCity(request.city().trim());
        property.setPropertyType(request.propertyType().trim());
        property.setTotalValue(request.totalValue());
        property.setTotalUnits(request.totalUnits());
        property.setUnitPrice(request.unitPrice());
        return PropertyResponse.from(repository.save(property));
    }

    public PropertyResponse submit(Long id) {
        Property property = owned(id);
        if (property.getStatus() != PropertyStatus.DRAFT && property.getStatus() != PropertyStatus.REJECTED) {
            throw invalidState("Only draft or rejected properties can be submitted");
        }
        stateMachine.transition(property, PropertyStatus.PENDING_APPROVAL);
        return PropertyResponse.from(repository.save(property));
    }

    @Transactional(readOnly = true)
    public PropertyResponse get(Long id) {
        Property property = find(id);
        if (SecurityUtils.currentRole() == Role.BROKER && !property.getBrokerId().equals(SecurityUtils.currentUserId())) {
            if (property.getStatus() != PropertyStatus.LISTED && property.getStatus() != PropertyStatus.FUNDED
                    && property.getStatus() != PropertyStatus.SOLD) {
                throw forbidden();
            }
        }
        if (SecurityUtils.currentRole() == Role.INVESTOR
                && property.getStatus() != PropertyStatus.LISTED
                && property.getStatus() != PropertyStatus.FUNDED
                && property.getStatus() != PropertyStatus.SOLD) {
            throw notFound();
        }
        return PropertyResponse.from(property);
    }

    @Transactional(readOnly = true)
    public Page<PropertyResponse> search(String keyword, String city, String type, BigDecimal minPrice,
                                         BigDecimal maxPrice, int page, int size) {
        validatePage(page, size);
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Minimum price cannot exceed maximum price");
        }
        Specification<Property> spec = Specification.where(PropertySpecifications.keyword(keyword))
                .and(PropertySpecifications.city(city))
                .and(PropertySpecifications.propertyType(type))
                .and(PropertySpecifications.priceAtLeast(minPrice))
                .and(PropertySpecifications.priceAtMost(maxPrice));
        Role role = SecurityUtils.currentRole();
        if (role == Role.INVESTOR) {
            spec = spec.and((root, query, cb) -> root.get("status").in(PropertyStatus.LISTED, PropertyStatus.FUNDED));
            spec = spec.and(PropertySpecifications.available());
        } else if (role == Role.BROKER) {
            spec = spec.and(PropertySpecifications.broker(SecurityUtils.currentUserId()));
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repository.findAll(spec, pageable).map(PropertyResponse::from);
    }

    @Transactional(readOnly = true)
    public List<PropertyResponse> mine() {
        return repository.findAllByBrokerIdOrderByCreatedAtDesc(SecurityUtils.currentUserId())
                .stream().map(PropertyResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<PropertyResponse> pending() {
        return repository.findAllByStatusOrderByCreatedAtAsc(PropertyStatus.PENDING_APPROVAL)
                .stream().map(PropertyResponse::from).toList();
    }

    public PropertyResponse approve(Long id) {
        Property property = find(id);
        stateMachine.transition(property, PropertyStatus.LISTED);
        return PropertyResponse.from(repository.save(property));
    }

    public PropertyResponse reject(Long id, String reason) {
        Property property = find(id);
        stateMachine.transition(property, PropertyStatus.REJECTED);
        property.setRejectionReason(reason.trim());
        return PropertyResponse.from(repository.save(property));
    }

    private Property ownedDraft(Long id) {
        Property property = owned(id);
        if (property.getStatus() != PropertyStatus.DRAFT && property.getStatus() != PropertyStatus.REJECTED) {
            throw invalidState("Only draft or rejected properties can be edited");
        }
        return property;
    }

    private Property owned(Long id) {
        Property property = find(id);
        if (!property.getBrokerId().equals(SecurityUtils.currentUserId())) throw forbidden();
        return property;
    }

    private Property find(Long id) {
        return repository.findById(id).orElseThrow(this::notFound);
    }

    private void validateAmounts(PropertyRequest request) {
        BigDecimal calculated = request.unitPrice().multiply(BigDecimal.valueOf(request.totalUnits()));
        if (request.totalValue().compareTo(calculated) != 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST,
                    "totalValue must equal unitPrice multiplied by totalUnits");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Page must be non-negative and size must be between 1 and 100");
        }
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, "Property not found");
    }

    private BusinessException forbidden() {
        return new BusinessException(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN, "You do not own this property");
    }

    private BusinessException invalidState(String message) {
        return new BusinessException(ErrorCode.INVALID_STATE, HttpStatus.CONFLICT, message);
    }
}
