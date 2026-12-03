package com.ps12.fractional.property;

import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.Locale;

public final class PropertySpecifications {
    private PropertySpecifications() {
    }

    public static Specification<Property> status(PropertyStatus status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<Property> city(String city) {
        return (root, query, cb) -> city == null || city.isBlank()
                ? cb.conjunction() : cb.like(cb.lower(root.get("city")), "%" + city.trim().toLowerCase(Locale.ROOT) + "%");
    }

    public static Specification<Property> propertyType(String type) {
        return (root, query, cb) -> type == null || type.isBlank()
                ? cb.conjunction() : cb.equal(cb.lower(root.get("propertyType")), type.trim().toLowerCase(Locale.ROOT));
    }

    public static Specification<Property> keyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) return cb.conjunction();
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            return cb.or(cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("description")), pattern),
                    cb.like(cb.lower(root.get("city")), pattern));
        };
    }

    public static Specification<Property> priceAtLeast(BigDecimal minimum) {
        return (root, query, cb) -> minimum == null ? cb.conjunction() : cb.greaterThanOrEqualTo(root.get("unitPrice"), minimum);
    }

    public static Specification<Property> priceAtMost(BigDecimal maximum) {
        return (root, query, cb) -> maximum == null ? cb.conjunction() : cb.lessThanOrEqualTo(root.get("unitPrice"), maximum);
    }

    public static Specification<Property> broker(Long brokerId) {
        return (root, query, cb) -> brokerId == null ? cb.conjunction() : cb.equal(root.get("brokerId"), brokerId);
    }

    public static Specification<Property> available() {
        return (root, query, cb) -> cb.greaterThan(root.get("totalUnits"), root.get("unitsSold"));
    }
}
