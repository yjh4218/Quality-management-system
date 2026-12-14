package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

/**
 * [기능 정의] 유통채널별 아웃박스 예시 스티커 이미지 엔티티입니다.
 * [매핑 테이블명] `channel_sticker_images`
 * [주요 연관관계(FK)] `channel_id` -> `sales_channels.id` (`@ManyToOne`)
 * [감사/동시성 정책] 업로드 작업자(`uploadedBy`) 및 업로드 일시(`uploadedAt`) 기록
 */
@Entity
@Table(name = "channel_sticker_images")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ChannelStickerImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "channel_id", nullable = false)
    private SalesChannel channel;

    private String imagePath; // 서버에 저장된 이미지 경로

    private String uploadedBy;

    @CreationTimestamp
    private LocalDateTime uploadedAt;
}
