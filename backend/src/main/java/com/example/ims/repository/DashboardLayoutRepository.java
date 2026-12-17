package com.example.ims.repository;

import com.example.ims.entity.DashboardLayout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 사용자/역할별 대시보드 레이아웃({@link DashboardLayout}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DashboardLayout} (`dashboard_layouts`)
 * [주요 조회 정책] 레이아웃명 단건 조회
 */
public interface DashboardLayoutRepository extends JpaRepository<DashboardLayout, Long> {
    /**
     * 레이아웃 이름으로 대시보드 레이아웃 설정을 단건 조회합니다.
     *
     * @param name 레이아웃 이름
     * @return 조회된 대시보드 레이아웃(없으면 빈 Optional)
     */
    Optional<DashboardLayout> findByName(String name);
}
