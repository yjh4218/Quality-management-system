package com.example.ims.repository;

import com.example.ims.entity.ChannelSpecialNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 유통채널별 포장 특이사항 본문({@link ChannelSpecialNote}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChannelSpecialNote} (`channel_special_notes`)
 * [주요 조회 정책] 채널 ID별 특이사항 목록 조회, 채널+카테고리 단건 조회 및 채널별 일괄 삭제
 */
public interface ChannelSpecialNoteRepository extends JpaRepository<ChannelSpecialNote, Long> {
    /**
     * 유통채널 ID에 등록된 모든 포장 특이사항 목록을 조회합니다.
     *
     * @param channelId 유통채널 식별자
     * @return 채널별 포장 특이사항 목록
     */
    List<ChannelSpecialNote> findByChannelId(Long channelId);

    /**
     * 유통채널 ID와 카테고리 ID 조합으로 포장 특이사항을 단건 조회합니다.
     *
     * @param channelId  유통채널 식별자
     * @param categoryId 카테고리 식별자
     * @return 조회된 포장 특이사항(없으면 빈 Optional)
     */
    Optional<ChannelSpecialNote> findByChannelIdAndCategoryId(Long channelId, Long categoryId);

    /**
     * 특정 유통채널 ID에 속한 포장 특이사항을 일괄 삭제합니다.
     *
     * @param channelId 유통채널 식별자
     */
    void deleteByChannelId(Long channelId);

    boolean existsByFileUrl(String fileUrl);
}
