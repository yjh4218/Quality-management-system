package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] LOT 양방향 추적성 배치 공정 단계(ISO 13485:2016 §7.5.8 / ISO 22716:2007 §8.3) 열거형입니다.
 * [매핑 테이블명] Enum (`traceability_batches.batch_stage`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 원자재 → 포장재 → 반제품(벌크) → 완제품 → 출하(유통) 단계 구분
 */
@Getter
public enum BatchStage {
    /** 배치 제조에 투입되는 원료의약품/원료화합물 */
    RAW_MATERIAL("원자재", "배치 제조에 투입되는 원료의약품/원료화합물"),
    /** 1차 충진 용기, 바이알, 앰플, 드롭퍼, 2차 단상자 */
    PACKAGING("포장재", "1차 충진 용기, 바이알, 앰플, 드롭퍼, 2차 단상자"),
    /** 칭량, 조제, 교반 완료된 벌크 내용물 */
    BULK_PRODUCT("반제품(벌크)", "칭량, 조제, 교반 완료된 벌크 내용물"),
    /** 충진, 포장, 멸균, 라벨링 완료된 최종 판매 제품 */
    FINISHED_GOODS("완제품", "충진, 포장, 멸균, 라벨링 완료된 최종 판매 제품"),
    /** 거래처, 병의원, 유통망으로 출하 유통된 제품 */
    SHIPMENT("출하(유통)", "거래처, 병의원, 유통망으로 출하 유통된 제품");

    private final String description;
    private final String detail;

    BatchStage(String description, String detail) {
        this.description = description;
        this.detail = detail;
    }
}
