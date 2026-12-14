package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 협력사 필수서류 제출/갱신 파일 업로드 이력 엔티티입니다.
 * [매핑 테이블명] `document_requirement_histories`
 * [주요 연관관계(FK)] `requirement_id` (`document_requirements.id` 논리 참조)
 * [감사/동시성 정책] 업로드 파일명/URL·제출자·변경사유·상태 불변 이력 보관
 */
@Entity
@Table(name = "document_requirement_histories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentRequirementHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requirement_id", nullable = false)
    private Long requirementId;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_url", length = 1000)
    private String fileUrl;

    @Column(name = "uploaded_by")
    private String uploadedBy;

    @Column(name = "uploaded_at")
    private LocalDateTime uploadedAt;

    @Column(name = "change_reason")
    private String changeReason;

    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private DocumentStatus status;
}
