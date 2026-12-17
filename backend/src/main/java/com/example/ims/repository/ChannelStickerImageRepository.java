package com.example.ims.repository;

import com.example.ims.entity.ChannelStickerImage;
import com.example.ims.entity.SalesChannel;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 유통채널 아웃박스 예시 스티커 이미지({@link ChannelStickerImage}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChannelStickerImage} (`channel_sticker_images`)
 * [주요 조회 정책] 유통채널 엔티티 기준 예시 이미지 단건 조회
 */
public interface ChannelStickerImageRepository extends JpaRepository<ChannelStickerImage, Long> {
    /**
     * 유통채널 엔티티에 매핑된 아웃박스 예시 스티커 이미지를 단건 조회합니다.
     *
     * @param channel 유통채널 엔티티
     * @return 채널 예시 스티커 이미지(없으면 빈 Optional)
     */
    Optional<ChannelStickerImage> findByChannel(SalesChannel channel);
}
