package com.example.ims.repository;

import com.example.ims.entity.ChannelNoteCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 유통채널별 포장 특이사항 카테고리({@link ChannelNoteCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChannelNoteCategory} (`channel_note_categories`)
 * [주요 조회 정책] 활성 카테고리 표시순서 오름차순 조회 및 카테고리 키 단건 조회
 */
public interface ChannelNoteCategoryRepository extends JpaRepository<ChannelNoteCategory, Long> {
    /**
     * 활성 상태(`isActive = true`)인 포장 특이사항 카테고리를 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @return 표시순서 오름차순의 활성 카테고리 목록
     */
    List<ChannelNoteCategory> findByIsActiveTrueOrderByDisplayOrderAsc();

    /**
     * 모든 포장 특이사항 카테고리를 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @return 표시순서 오름차순의 전체 카테고리 목록
     */
    List<ChannelNoteCategory> findAllByOrderByDisplayOrderAsc();

    /**
     * 카테고리 고유 키로 포장 특이사항 카테고리를 단건 조회합니다.
     *
     * @param categoryKey 카테고리 키
     * @return 조회된 카테고리(없으면 빈 Optional)
     */
    Optional<ChannelNoteCategory> findByCategoryKey(String categoryKey);
}
