package com.example.ims.repository;

import com.example.ims.entity.DashboardWidget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 동적 대시보드 위젯({@link DashboardWidget}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DashboardWidget} (`dashboard_widgets`)
 * [주요 조회 패턴] 대시보드 ID별 위젯 목록 조회 및 대시보드 재생성 시 기존 위젯 일괄 삭제
 */
@Repository
public interface DashboardWidgetRepository extends JpaRepository<DashboardWidget, Long> {
    List<DashboardWidget> findByDashboardId(Long dashboardId);
    void deleteByDashboardId(Long dashboardId);
}
