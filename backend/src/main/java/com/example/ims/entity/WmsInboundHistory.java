package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] WMS 입고 및 품질검사 항목 변경 이력 엔티티
 * [매핑 테이블명] wms_inbound_history
 * [주요 연관관계(FK)] WmsInbound(wms_inbound_id)
 * [감사/동시성 정책] @CreationTimestamp 기반 필드별 변경 전/후 값 불변 감사 로그
 */
@Entity
@Table(name = "wms_inbound_history")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WmsInboundHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long wmsInboundId;

    @Column(nullable = false)
    private String modifier;

    private Long modifierId;
    private String modifierUsername;
    private String modifierName;
    private String modifierCompany;

    @Column
    private String fieldName;

    @CreationTimestamp
    private LocalDateTime modifiedAt;

    @Column(columnDefinition = "TEXT")
    private String changeLog; // "LOT 번호 수정: A -> B" 등 상세 내용

    @Column(columnDefinition = "TEXT")
    private String oldValue;

    @Column(columnDefinition = "TEXT")
    private String newValue;
}
