package com.example.ims.repository;

import com.example.ims.entity.AnnouncementCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 전체공지사항 카테고리({@link AnnouncementCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AnnouncementCategory} (`announcement_categories`)
 * [주요 조회 패턴] 논리 삭제(`isDeleted = false`) 제외 및 정렬 순서(`sortOrder`) 오름차순 목록 조회
 */
public interface AnnouncementCategoryRepository extends JpaRepository<AnnouncementCategory, Long> {
    List<AnnouncementCategory> findByIsDeletedFalseOrderBySortOrderAsc();
}
