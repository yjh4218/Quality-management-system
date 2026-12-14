package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 노코드 동적 화면의 레코드별 첨부파일 메타데이터 엔티티입니다.
 * [매핑 테이블명] `dynamic_attachment`
 * [주요 연관관계(FK)] `screen_id` -> `dynamic_screen.id` (`@ManyToOne`)
 * [감사/동시성 정책] `(screen_id, record_id)` 복합 인덱스 및 업로드 사용자/일시 기록
 */
@Entity
@Table(name = "dynamic_attachment", indexes = {
    @Index(name = "idx_dynamic_attachment_record", columnList = "screen_id, record_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "screen_id", nullable = false)
    private DynamicScreen screen;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    @Column(name = "field_key", nullable = false, length = 50)
    private String fieldKey;

    @Column(name = "stored_file_path", nullable = false, length = 500)
    private String storedFilePath;

    @Builder.Default
    @Column(name = "file_type", length = 20)
    private String fileType = "FILE";

    @Column(name = "uploaded_by")
    private Long uploadedBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
