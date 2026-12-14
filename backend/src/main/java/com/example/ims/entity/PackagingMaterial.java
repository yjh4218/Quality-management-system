package com.example.ims.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 품목의 세부 포장재(용기/라벨/캡/실링/펌프/단상자/도구/박킹/기타) 재질 및 중량 임베디드 값 객체입니다.
 * [매핑 테이블명] `@Embeddable` (`products` 테이블 내 임베디드 컬럼)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 부위별 제조사·재질·중량(g) 관리
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingMaterial {

    private String manufacturerContainer; // 용기 업체 제조사
    private String manufacturerLabel; // 라벨 업체 제조사
    private String manufacturerOuterBox; // 단상자 업체 제조사
    private String manufacturerEtc; // 기타 업체 제조사

    private String materialBody; // 몸체
    private Double weightBody;

    private String materialLabel; // 라벨
    private Double weightLabel;

    private String materialCap; // 캡(마개)
    private Double weightCap;

    private String materialSealing; // 실링지
    private Double weightSealing;

    private String materialPump; // 펌프
    private Double weightPump;

    private String materialOuterBox; // 단상자
    private Double weightOuterBox;

    private String materialTool; // 도구
    private Double weightTool;

    private String materialPacking; // 박킹
    private Double weightPacking;

    private String materialEtc; // 기타
    private Double weightEtc;

    @Column(columnDefinition = "TEXT")
    private String materialRemarks; // 비고
}
