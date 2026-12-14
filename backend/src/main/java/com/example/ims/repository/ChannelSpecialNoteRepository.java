package com.example.ims.repository;

import com.example.ims.entity.ChannelSpecialNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 유통채널별 포장 특이사항 본문({@link ChannelSpecialNote}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChannelSpecialNote} (`channel_special_notes`)
 * [주요 조회 패턴] 채널 ID별 특이사항 목록 조회, 채널+카테고리 단건 조회 및 채널별 일괄 삭제
 */
public interface ChannelSpecialNoteRepository extends JpaRepository<ChannelSpecialNote, Long> {
    List<ChannelSpecialNote> findByChannelId(Long channelId);
    Optional<ChannelSpecialNote> findByChannelIdAndCategoryId(Long channelId, Long categoryId);
    void deleteByChannelId(Long channelId);
}
