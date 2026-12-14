package com.example.ims.repository;

import com.example.ims.entity.SearchFieldCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] 동적 화면 빌더용 표준 검색 필드 카탈로그({@link SearchFieldCatalog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SearchFieldCatalog} (`search_field_catalogs`)
 * [주요 조회 패턴] 카탈로그 키(`catalogKey`) 단건 조회
 */
@Repository
public interface SearchFieldCatalogRepository extends JpaRepository<SearchFieldCatalog, Long> {
    Optional<SearchFieldCatalog> findByCatalogKey(String catalogKey);
}
