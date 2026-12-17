package com.example.ims.repository;

import com.example.ims.entity.*;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 협력사 필수서류 요구조건({@link DocumentRequirement}) 다중 조건 동적 검색 Specification 빌더입니다.
 * [대상 엔티티/테이블] {@link DocumentRequirement} (`document_requirements`)
 * [주요 조회 정책] 제조사 ID 수평 격리, 품목/제조사 키워드 검색, 기한 범위 및 상태(`EXPIRING_SOON` 포함) 동적 조인 필터
 */
public class DocumentRequirementSpecification {

    /**
     * 다양한 검색 조건에 따라 {@link DocumentRequirement} 동적 JPA Specification을 생성합니다.
     *
     * @param search 통합 검색어 (품목명, 품목코드 부분 일치)
     * @param manufacturer 제조사명 검색어 (관리자용)
     * @param status 서류 상태 (EXPIRING_SOON 포함)
     * @param scope 적용 범위 필터 (PRODUCT, MANUFACTURER)
     * @param startDate 기한 검색 시작일 (yyyy-MM-dd)
     * @param endDate 기한 검색 종료일 (yyyy-MM-dd)
     * @param itemCode 품목코드 정밀 검색어
     * @param productName 품목명 정밀 검색어
     * @param manufacturerId 소속 제조사 ID (제조사 계정 데이터 격리용)
     * @return 조합된 동적 검색 {@link Specification}
     */
    public static Specification<DocumentRequirement> filterBy(
            String search,
            String manufacturer,
            String status,
            String scope,
            String startDate,
            String endDate,
            String itemCode,
            String productName,
            Long manufacturerId
    ) {
        return (Root<DocumentRequirement> root, CriteriaQuery<?> query, CriteriaBuilder cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. 제조사 소속 FK 정밀 데이터 격리 (ROLE_MANUFACTURER 적용 시)
            if (manufacturerId != null) {
                Join<DocumentRequirement, Product> productJoin = root.join("product", JoinType.LEFT);
                Join<Product, Manufacturer> prodMfgJoin = productJoin.join("manufacturerInfo", JoinType.LEFT);
                Join<DocumentRequirement, Manufacturer> mfgJoin = root.join("manufacturer", JoinType.LEFT);

                predicates.add(cb.or(
                        cb.equal(prodMfgJoin.get("id"), manufacturerId),
                        cb.equal(mfgJoin.get("id"), manufacturerId)
                ));
            }

            // 2. search 필터 (품목명, 품목코드 검색)
            if (search != null && !search.trim().isEmpty()) {
                Join<DocumentRequirement, Product> productJoin = root.join("product", JoinType.LEFT);
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(productJoin.get("productName")), pattern),
                        cb.like(cb.lower(productJoin.get("itemCode")), pattern)
                ));
            }

            // 3. 품목코드(itemCode) 정밀 필터
            if (itemCode != null && !itemCode.trim().isEmpty()) {
                Join<DocumentRequirement, Product> productJoin = root.join("product", JoinType.LEFT);
                predicates.add(cb.like(cb.lower(productJoin.get("itemCode")), "%" + itemCode.trim().toLowerCase() + "%"));
            }

            // 4. 품목명(productName) 정밀 필터
            if (productName != null && !productName.trim().isEmpty()) {
                Join<DocumentRequirement, Product> productJoin = root.join("product", JoinType.LEFT);
                predicates.add(cb.like(cb.lower(productJoin.get("productName")), "%" + productName.trim().toLowerCase() + "%"));
            }

            // 5. 제조사명 텍스트 검색 필터 (관리자용)
            if (manufacturer != null && !manufacturer.trim().isEmpty()) {
                Join<DocumentRequirement, Product> productJoin = root.join("product", JoinType.LEFT);
                Join<Product, Manufacturer> prodMfgJoin = productJoin.join("manufacturerInfo", JoinType.LEFT);
                Join<DocumentRequirement, Manufacturer> mfgJoin = root.join("manufacturer", JoinType.LEFT);
                
                String mfgPattern = "%" + manufacturer.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(prodMfgJoin.get("name")), mfgPattern),
                        cb.like(cb.lower(mfgJoin.get("name")), mfgPattern)
                ));
            }

            // 6. 날짜 범위 필터 (nextDueDate 또는 createdAt 기준)
            if (startDate != null && !startDate.trim().isEmpty() && endDate != null && !endDate.trim().isEmpty()) {
                try {
                    LocalDate start = LocalDate.parse(startDate.trim());
                    LocalDate end = LocalDate.parse(endDate.trim());
                    predicates.add(cb.or(
                            cb.isNull(root.get("nextDueDate")),
                            cb.between(root.get("nextDueDate"), start, end)
                    ));
                } catch (Exception e) {
                    // ignore invalid date parse
                }
            }

            // 7. 상태 필터 (PENDING, REQUESTED, FULFILLED, EXPIRING_SOON, OVERDUE)
            if (status != null && !status.trim().isEmpty()) {
                String normalizedStatus = status.trim().toUpperCase();
                if ("EXPIRING_SOON".equals(normalizedStatus)) {
                    LocalDate today = LocalDate.now();
                    LocalDate soon = today.plusDays(30);
                    predicates.add(cb.isNotNull(root.get("nextDueDate")));
                    predicates.add(cb.between(root.get("nextDueDate"), today, soon));
                    predicates.add(cb.notEqual(root.get("status"), DocumentStatus.OVERDUE));
                } else {
                    try {
                        DocumentStatus statusEnum = DocumentStatus.valueOf(normalizedStatus);
                        predicates.add(cb.equal(root.get("status"), statusEnum));
                    } catch (IllegalArgumentException e) {
                        // Invalid enum value
                    }
                }
            }

            // 8. 적용 단위 Scope 필터 (PRODUCT, MANUFACTURER)
            if (scope != null && !scope.trim().isEmpty()) {
                if ("PRODUCT".equalsIgnoreCase(scope)) {
                    predicates.add(cb.isNotNull(root.get("productId")));
                } else if ("MANUFACTURER".equalsIgnoreCase(scope)) {
                    predicates.add(cb.isNotNull(root.get("manufacturerId")));
                }
            }

            // [성능 최적화] 페이징 카운트 쿼리 시 fetch join 방지
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("product", JoinType.LEFT);
                root.fetch("manufacturer", JoinType.LEFT);
                root.fetch("customDocumentType", JoinType.LEFT);
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
