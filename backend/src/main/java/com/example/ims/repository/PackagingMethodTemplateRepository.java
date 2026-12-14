package com.example.ims.repository;

import com.example.ims.entity.PackagingMethodTemplate;
import com.example.ims.entity.ProductType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 제품 유형별 포장공정 마스터 템플릿({@link PackagingMethodTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingMethodTemplate} (`packaging_method_templates`)
 * [주요 조회 패턴] 제품 유형(`ProductType`)별 표준 포장공정 템플릿 단건 조회
 */
public interface PackagingMethodTemplateRepository extends JpaRepository<PackagingMethodTemplate, Long> {
    Optional<PackagingMethodTemplate> findByProductType(ProductType productType);
}
