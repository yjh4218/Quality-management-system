package com.example.ims.repository;

import com.example.ims.entity.ChannelNoteCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 유통채널별 포장 특이사항 카테고리({@link ChannelNoteCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChannelNoteCategory} (`channel_note_categories`)
 * [주요 조회 패턴] 활성 카테고리 표시순서 오름차순 조회 및 카테고리 키 단건 조회
 */
public interface ChannelNoteCategoryRepository extends JpaRepository<ChannelNoteCategory, Long> {
    List<ChannelNoteCategory> findByIsActiveTrueOrderByDisplayOrderAsc();
    List<ChannelNoteCategory> findAllByOrderByDisplayOrderAsc();
    Optional<ChannelNoteCategory> findByCategoryKey(String categoryKey);
}
