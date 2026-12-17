package com.example.ims.repository;

import com.example.ims.entity.DynamicDashboard;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 노코드 동적 대시보드({@link DynamicDashboard}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicDashboard} (`dynamic_dashboards`)
 * [주요 조회 정책] 원본 동적 화면 ID별 대시보드 목록 및 최신 대시보드 단건 조회
 */
@Repository
public interface DynamicDashboardRepository extends JpaRepository<DynamicDashboard, Long> {
    /**
     * 특정 원본 동적 화면 ID와 연동된 모든 동적 대시보드 목록을 조회합니다.
     *
     * @param sourceScreenId 원본 동적 화면 ID
     * @return 연동된 동적 대시보드 목록
     */
    List<DynamicDashboard> findBySourceScreenId(Long sourceScreenId);

    /**
     * 특정 원본 동적 화면 ID와 연동된 가장 최근 생성 대시보드를 단건 조회합니다.
     *
     * @param sourceScreenId 원본 동적 화면 ID
     * @return 최신 동적 대시보드 (Optional)
     */
    Optional<DynamicDashboard> findFirstBySourceScreenIdOrderByCreatedAtDesc(Long sourceScreenId);
}
