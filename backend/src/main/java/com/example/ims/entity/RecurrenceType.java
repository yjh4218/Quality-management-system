package com.example.ims.entity;

/**
 * [기능 정의] 서류 제출 갱신 주기 타입 열거형
 * [매핑 테이블명] Enum (서류요청 주기 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum RecurrenceType {
    /** 최초 1회만 제출 */
    ONE_TIME,
    /** 주기적으로 갱신 제출 */
    PERIODIC
}
