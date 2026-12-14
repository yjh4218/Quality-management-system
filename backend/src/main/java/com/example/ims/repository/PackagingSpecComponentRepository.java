package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecComponent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 포장사양서 부자재 상세 구성요소({@link PackagingSpecComponent}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecComponent} (`packaging_spec_components`)
 * [주요 조회 패턴] 사양서 ID 단건/컬렉션 일괄 조회, BOM 코드 조회 및 사양서별 일괄 삭제
 */
public interface PackagingSpecComponentRepository extends JpaRepository<PackagingSpecComponent, Long> {
    List<PackagingSpecComponent> findBySpecId(Long specId);
    List<PackagingSpecComponent> findBySpecIdIn(java.util.Collection<Long> specIds);
    List<PackagingSpecComponent> findByBomCode(String bomCode);
    void deleteBySpecId(Long specId);
}
