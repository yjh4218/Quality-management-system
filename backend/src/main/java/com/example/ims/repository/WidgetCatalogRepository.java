package com.example.ims.repository;

import com.example.ims.entity.WidgetCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] 대시보드 위젯 카탈로그({@link WidgetCatalog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link WidgetCatalog} (`widget_catalogs`)
 * [주요 조회 정책] 위젯 유형(`widgetType`) 기준 단건 조회
 */
@Repository
public interface WidgetCatalogRepository extends JpaRepository<WidgetCatalog, Long> {

    /**
     * 위젯 유형 코드(`widgetType`)로 위젯 카탈로그 정보를 단건 조회합니다.
     *
     * @param widgetType 위젯 유형 식별자
     * @return 위젯 카탈로그 엔티티(Optional)
     */
    Optional<WidgetCatalog> findByWidgetType(String widgetType);
}
