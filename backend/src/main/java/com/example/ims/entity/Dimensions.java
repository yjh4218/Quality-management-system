package com.example.ims.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 품목의 가로/세로/높이(mm 및 inch), 체적 및 확정 상태 임베디드 값 객체입니다.
 * [매핑 테이블명] `@Embeddable` (`products` 테이블 내 임베디드 컬럼)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 체적 확정 상태(`"가안"` / `"확정"`) 관리
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Dimensions {
    private Double width;
    private Double length;
    private Double height;

    private Double widthInch;
    private Double lengthInch;
    private Double heightInch;

    private Double volume; // Calculated or manual

    @jakarta.persistence.Column(columnDefinition = "VARCHAR(255) DEFAULT '가안'")
    private String status = "가안"; // "가안", "확정"
}
