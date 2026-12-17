package com.example.ims.repository;

import com.example.ims.entity.Brand;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 자사/취급 브랜드 마스터({@link Brand}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Brand} (`brands`)
 * [주요 조회 정책] 브랜드명 단건 조회
 */
public interface BrandRepository extends JpaRepository<Brand, Long> {
    /**
     * 브랜드명(`name`)으로 브랜드 단건을 조회합니다.
     *
     * @param name 브랜드명
     * @return 조회된 {@link Brand} Optional
     */
    Optional<Brand> findByName(String name);
}
