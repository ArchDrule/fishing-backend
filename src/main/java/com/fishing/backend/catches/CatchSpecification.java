package com.fishing.backend.catches;

import com.fishing.backend.catches.dto.CatchFilterRequest;
import com.fishing.backend.common.FieldValidationException;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.time.*;
import java.util.*;

final class CatchSpecification {
    private static final ZoneId ZONE = ZoneId.of("Asia/Yekaterinburg");
    private CatchSpecification() {}

    static Specification<CatchEntity> filter(UUID userId, CatchFilterRequest filter) {
        if ((filter.aroundDate()==null) != (filter.windowDays()==null))
            throw new FieldValidationException("aroundDate", "Укажите aroundDate и windowDays вместе.");
        if (filter.aroundDate()!=null && (filter.aroundDate().getYear()<1900 || filter.aroundDate().getYear()>2100))
            throw new FieldValidationException("aroundDate", "Дата должна быть в диапазоне 1900–2100.");
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(root.get("userId"), userId));
            conditions.add(cb.isNull(root.get("deletedAt")));
            if (filter.waterBodyId()!=null) conditions.add(cb.equal(root.get("waterBodyId"), filter.waterBodyId()));
            if (filter.speciesId()!=null) conditions.add(cb.equal(root.get("speciesId"), filter.speciesId()));
            if (filter.bait()!=null && !filter.bait().isBlank()) {
                // strpos literal substring: % and _ do not become wildcards.
                conditions.add(cb.gt(cb.function("strpos", Integer.class, cb.lower(root.get("bait")),
                        cb.literal(filter.bait().strip().toLowerCase(Locale.ROOT))), 0));
            }
            if (filter.season()!=null) {
                List<Double> months = switch (filter.season().toLowerCase(Locale.ROOT)) {
                    case "winter" -> List.of(12d, 1d, 2d);
                    case "spring" -> List.of(3d, 4d, 5d);
                    case "summer" -> List.of(6d, 7d, 8d);
                    case "autumn" -> List.of(9d, 10d, 11d);
                    default -> throw new FieldValidationException("season", "Неизвестный сезон.");
                };
                var local = cb.function("timezone", LocalDateTime.class, cb.literal(ZONE.getId()), root.get("caughtAt"));
                conditions.add(cb.function("date_part", Double.class, cb.literal("month"), local).in(months));
            }
            if (filter.aroundDate()!=null) {
                LocalDate lastYear = filter.aroundDate().minusYears(1);
                Instant start = lastYear.minusDays(filter.windowDays()).atStartOfDay(ZONE).toInstant();
                Instant end = lastYear.plusDays(filter.windowDays()).plusDays(1).atStartOfDay(ZONE).toInstant();
                conditions.add(cb.greaterThanOrEqualTo(root.<Instant>get("caughtAt"), start));
                conditions.add(cb.lessThan(root.<Instant>get("caughtAt"), end));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
