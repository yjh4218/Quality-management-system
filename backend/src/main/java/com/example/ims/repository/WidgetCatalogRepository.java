package com.example.ims.repository;

import com.example.ims.entity.WidgetCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] 대시보드 위젯 카탈로그({@link WidgetCatalog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WidgetCatalog} (`widget_catalogs`)
 * [주요 조회 패턴] 위젯 유형(`widgetType`) 단건 조회
 */
@Repository
public interface WidgetCatalogRepository extends JpaRepository<WidgetCatalog, Long> {
    Optional<WidgetCatalog> findByWidgetType(String widgetType);
}
