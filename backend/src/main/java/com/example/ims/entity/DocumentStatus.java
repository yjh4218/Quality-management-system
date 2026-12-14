package com.example.ims.entity;

/**
 * [기능 정의] 협력사 필수서류 제출 요구 상태 라이프사이클 열거형입니다.
 * [매핑 테이블명] Enum (`document_requirements.status`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 요청전대기(PENDING) → 요청됨(REQUESTED) → 제출완료(FULFILLED) / 기한초과(OVERDUE)
 */
public enum DocumentStatus {
    /** 요청 전 대기 */
    PENDING,
    /** 요청 메일 발송됨 (제조사 회신 대기) */
    REQUESTED,
    /** 제조사 업로드 완료 (제출완료) */
    FULFILLED,
    /** 기한 경과 (기한초과) */
    OVERDUE
}
