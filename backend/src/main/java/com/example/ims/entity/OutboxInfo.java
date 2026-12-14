package com.example.ims.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 품목의 아웃박스(외박스) 치수(mm/inch), 입수량(ea) 및 중량(kg/lbs) 임베디드 값 객체입니다.
 * [매핑 테이블명] `@Embeddable` (`products` 테이블 내 임베디드 컬럼)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 물류 적재 및 수출 포장 계산 기준 데이터
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutboxInfo {
    private Double outboxWidth;
    private Double outboxLength;
    private Double outboxHeight;
    private Double outboxWidthInch;
    private Double outboxLengthInch;
    private Double outboxHeightInch;

    private Integer outboxQuantity; // 입수량(ea)
    
    private Double outboxWeight; // 중량(kg)
    private Double outboxWeightLbs; // 중량(lbs)
}
