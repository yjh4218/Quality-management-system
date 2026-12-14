package com.example.ims.entity;

import lombok.Getter;

/**
 * [기능 정의] 바코드 및 UDI 규격 유형(ISO 13485:2016 §7.5.8 / 21 CFR 820.120) 열거형입니다.
 * [매핑 테이블명] Enum (`barcode_records.barcode_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] GS1-128, GS1 DataMatrix, QR Code, Code 128 규격 구분
 */
@Getter
public enum BarcodeType {
    /** 1D 바코드 (AI 식별자 포함 표준 물류/의료 라벨) */
    GS1_128("GS1-128", "1D 바코드 (AI 식별자 포함 표준 물류/의료 라벨)"),
    /** 2D 2차원 매트릭스 (의료기기 UDI 표준) */
    DATA_MATRIX("GS1 DataMatrix", "2D 2차원 매트릭스 (의료기기 UDI 표준)"),
    /** 2D QR 코드 (고객 인증 및 성적서 모바일 열람) */
    QR_CODE("QR Code", "2D QR 코드 (고객 인증 및 성적서 모바일 열람)"),
    /** 내부 공정 식별용 표준 1D 바코드 */
    CODE_128("Code 128", "내부 공정 식별용 표준 1D 바코드");

    private final String description;
    private final String detail;

    BarcodeType(String description, String detail) {
        this.description = description;
        this.detail = detail;
    }
}
