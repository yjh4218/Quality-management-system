package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecComponent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 포장사양서 부자재 상세 구성요소({@link PackagingSpecComponent}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecComponent} (`packaging_spec_components`)
 * [주요 조회 정책] 사양서 ID 단건/컬렉션 일괄 조회, BOM 코드 조회 및 사양서별 일괄 삭제
 */
public interface PackagingSpecComponentRepository extends JpaRepository<PackagingSpecComponent, Long> {
    /**
     * 특정 포장사양서 ID에 연결된 부자재 상세 구성요소 목록을 조회합니다.
     *
     * @param specId 포장사양서 ID
     * @return 해당 사양서의 구성요소 목록
     */
    List<PackagingSpecComponent> findBySpecId(Long specId);

    /**
     * 여러 포장사양서 ID 컬렉션에 해당하는 부자재 상세 구성요소를 일괄 조회합니다.
     *
     * @param specIds 포장사양서 ID 컬렉션
     * @return 조회된 구성요소 목록
     */
    List<PackagingSpecComponent> findBySpecIdIn(java.util.Collection<Long> specIds);

    /**
     * BOM 코드로 포장사양서 부자재 상세 구성요소를 조회합니다.
     *
     * @param bomCode 자재 BOM 코드
     * @return 해당 BOM 코드를 사용하는 구성요소 목록
     */
    List<PackagingSpecComponent> findByBomCode(String bomCode);

    /**
     * 특정 포장사양서 ID에 속한 모든 부자재 상세 구성요소를 삭제합니다.
     *
     * @param specId 삭제할 대상 포장사양서 ID
     */
    void deleteBySpecId(Long specId);
}
