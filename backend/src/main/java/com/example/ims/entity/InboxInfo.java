package com.example.ims.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 품목의 인박스(내박스) 치수(mm/inch), 입수량 및 중량(kg/lbs) 임베디드 값 객체입니다.
 * [매핑 테이블명] `@Embeddable` (`products` 테이블 내 임베디드 컬럼)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `hasInbox` 플래그로 인박스 유무 구분
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InboxInfo {
    @Builder.Default
    private Boolean hasInbox = true; // 없음 체크용

    private Double inboxWidth;
    private Double inboxLength;
    private Double inboxHeight;
    private Double inboxWidthInch;
    private Double inboxLengthInch;
    private Double inboxHeightInch;

    private Integer inboxQuantity; // 입수량(ea)
    
    private Double inboxWeight; // 중량(kg)
    private Double inboxWeightLbs; // 중량(lbs)
}
