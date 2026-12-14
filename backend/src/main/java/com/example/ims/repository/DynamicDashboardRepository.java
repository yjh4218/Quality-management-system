package com.example.ims.repository;

import com.example.ims.entity.DynamicDashboard;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 노코드 동적 대시보드({@link DynamicDashboard}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicDashboard} (`dynamic_dashboards`)
 * [주요 조회 패턴] 원본 동적 화면 ID별 대시보드 목록 및 최신 대시보드 단건 조회
 */
@Repository
public interface DynamicDashboardRepository extends JpaRepository<DynamicDashboard, Long> {
    List<DynamicDashboard> findBySourceScreenId(Long sourceScreenId);
    Optional<DynamicDashboard> findFirstBySourceScreenIdOrderByCreatedAtDesc(Long sourceScreenId);
}
