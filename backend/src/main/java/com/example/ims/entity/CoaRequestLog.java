package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 입고 품질관리 시험성적서(COA) 요청 발송 및 회신 리드타임 추적 엔티티입니다.
 * [매핑 테이블명] `coa_request_logs`
 * [주요 연관관계(FK)] `inboundId` (`wms_inbound.id` 논리 참조)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, JDBC 배치 저장 대상
 */
@Entity
@Table(name = "coa_request_logs", indexes = {
    @Index(name = "idx_coa_req_inbound_id", columnList = "inboundId"),
    @Index(name = "idx_coa_req_status", columnList = "status"),
    @Index(name = "idx_coa_req_manufacturer", columnList = "manufacturer"),
    @Index(name = "idx_coa_req_requested_at", columnList = "requestedAt")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
public class CoaRequestLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long inboundId;
    private String grnNumber;
    private String itemCode;
    private String productName;
    private String lotNumber;
    private String manufacturer;
    private String recipientEmail;

    @Column(nullable = false)
    private LocalDateTime requestedAt;

    private String requestedBy;

    @Builder.Default
    @Column(nullable = false)
    private String status = "REQUESTED"; // REQUESTED, REMINDED, FULFILLED

    @Builder.Default
    private Integer reminderCount = 0;

    private LocalDateTime lastRemindedAt;
    private LocalDateTime fulfilledAt;
    private Double leadTimeHours;

    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean isDeleted = false;

    public boolean isDeleted() {
        return isDeleted != null && isDeleted;
    }
}
