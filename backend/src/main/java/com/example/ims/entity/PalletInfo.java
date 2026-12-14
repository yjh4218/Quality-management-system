package com.example.ims.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 포장사양서 내 팔레트 적재 규격(Embeddable 값 객체)
 * [매핑 테이블명] Embeddable (PackagingSpecification 등 부모 테이블 컬럼에 내장)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 부모 엔티티 생명주기에 종속
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PalletInfo {
    private Double palletWidth;
    private Double palletLength;
    private Double palletHeight;
    private Double palletWidthInch;
    private Double palletLengthInch;
    private Double palletHeightInch;

    private Integer palletQuantity; // 적재수량(ea)
}
