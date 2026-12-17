package com.example.ims.repository;

import com.example.ims.entity.DashboardWidget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 동적 대시보드 위젯({@link DashboardWidget}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DashboardWidget} (`dashboard_widgets`)
 * [주요 조회 정책] 대시보드 ID별 위젯 목록 조회 및 대시보드 재생성 시 기존 위젯 일괄 삭제
 */
@Repository
public interface DashboardWidgetRepository extends JpaRepository<DashboardWidget, Long> {
    /**
     * 대시보드 ID에 배치된 모든 위젯 목록을 조회합니다.
     *
     * @param dashboardId 대시보드 식별자
     * @return 해당 대시보드의 위젯 목록
     */
    List<DashboardWidget> findByDashboardId(Long dashboardId);

    /**
     * 특정 대시보드 ID에 속한 기존 위젯을 일괄 삭제합니다(레이아웃 재저장 시 사용).
     *
     * @param dashboardId 대시보드 식별자
     */
    void deleteByDashboardId(Long dashboardId);
}
