package com.example.ims.repository;

import com.example.ims.entity.AnnouncementCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 전체공지사항 카테고리({@link AnnouncementCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AnnouncementCategory} (`announcement_categories`)
 * [주요 조회 정책] 논리 삭제(`isDeleted = false`) 제외 및 정렬 순서(`sortOrder`) 오름차순 목록 조회
 */
public interface AnnouncementCategoryRepository extends JpaRepository<AnnouncementCategory, Long> {
    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 공지 카테고리를 정렬 순서(`sortOrder`) 오름차순으로 조회합니다.
     *
     * @return 활성 공지 카테고리 목록 (`sortOrder` 오름차순)
     */
    List<AnnouncementCategory> findByIsDeletedFalseOrderBySortOrderAsc();
}
