package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 유통채널과 특이사항 카테고리별 상세 안내 내용 및 첨부파일 엔티티입니다.
 * [매핑 테이블명] `channel_special_notes`
 * [주요 연관관계(FK)] `channel_id` -> `sales_channels.id`, `category_id` -> `channel_note_categories.id`
 * [감사/동시성 정책] `(channel_id, category_id)` 복합 유니크 제약 및 사용기한 표기 옵션 관리
 */
@Entity
@Table(name = "channel_special_notes", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"channel_id", "category_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChannelSpecialNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "channel_id", nullable = false)
    private SalesChannel channel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private ChannelNoteCategory category;

    @Column(name = "note_content", columnDefinition = "TEXT")
    private String noteContent;

    @Column(name = "file_url", length = 500)
    private String fileUrl;

    @Column(name = "file_type", length = 50)
    private String fileType;

    @Column(name = "expiry_option", length = 100)
    private String expiryOption;

    @Column(name = "custom_expiry_format", length = 200)
    private String customExpiryFormat;

    @Column(name = "updated_by")
    private String updatedBy;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
