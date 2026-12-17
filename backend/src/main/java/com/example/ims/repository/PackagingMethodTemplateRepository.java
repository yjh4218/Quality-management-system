package com.example.ims.repository;

import com.example.ims.entity.PackagingMethodTemplate;
import com.example.ims.entity.ProductType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 제품 유형별 포장공정 마스터 템플릿({@link PackagingMethodTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingMethodTemplate} (`packaging_method_templates`)
 * [주요 조회 정책] 제품 유형(`ProductType`)별 표준 포장공정 템플릿 단건 조회
 */
public interface PackagingMethodTemplateRepository extends JpaRepository<PackagingMethodTemplate, Long> {
    /**
     * 제품 유형에 해당하는 표준 포장공정 마스터 템플릿을 조회합니다.
     *
     * @param productType 조회할 제품 유형 enum
     * @return 해당 제품 유형의 포장공정 템플릿 Optional
     */
    Optional<PackagingMethodTemplate> findByProductType(ProductType productType);
}
