package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 업로드 파일·이미지 바이너리 DB 영구 보존 및 로컬 캐시 복구용 엔티티
 * [매핑 테이블명] stored_files
 * [주요 연관관계(FK)] 독립 파일 저장소 (file_path PK)
 * [감사/동시성 정책] BYTEA 바이너리 저장 및 @CreationTimestamp/@UpdateTimestamp 관리
 */
@Entity
@Table(name = "stored_files")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class StoredFile {

    @Id
    @Column(name = "file_path", length = 500, nullable = false)
    private String filePath;

    @Column(name = "file_name", length = 255, nullable = false)
    private String fileName;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "file_size")
    private Long fileSize;

    @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.VARBINARY)
    @Column(name = "file_data", nullable = false, columnDefinition = "BYTEA")
    private byte[] fileData;

    // P1-11: 파일 소유 제조사 ID (null 또는 미매핑 시 제조사 계정은 Fail-Closed 차단)
    @Column(name = "manufacturer_id")
    private Long manufacturerId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
