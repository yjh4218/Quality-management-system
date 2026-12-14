package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 고객 클레임 필드별 변경 감사 이력 엔티티입니다.
 * [매핑 테이블명] `claim_history`
 * [주요 연관관계(FK)] `claimId` (`claims.id` 논리 참조)
 * [감사/동시성 정책] 변경 전(`oldValue`)·후(`newValue`) 및 수정자 회사/계정 정보 불변 기록
 */
@Entity
@Table(name = "claim_history")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClaimHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long claimId;

    @Column(nullable = false)
    private String modifier; // Username or actual name

    private Long modifierId;
    private String modifierUsername;
    private String modifierName;
    private String modifierCompany;

    @CreationTimestamp
    private LocalDateTime modifiedAt;

    private String fieldName;

    @Column(columnDefinition = "TEXT")
    private String oldValue;

    @Column(columnDefinition = "TEXT")
    private String newValue;
}
