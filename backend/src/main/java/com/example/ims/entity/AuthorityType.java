package com.example.ims.entity;

/**
 * [기능 정의] 이상사례·제품회수 보고 대상 규제기관 열거형입니다.
 * [매핑 테이블명] Enum (`vigilance_reports.authority_type`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 식약처(MFDS), 미국 FDA, 유럽 EU MDR 규제기관 구분
 */
public enum AuthorityType {
    /** 대한민국 식품의약품안전처 */
    MFDS,   // 대한민국 식품의약품안전처
    /** 미국 식품의약국 (21 CFR Part 803 / 7) */
    FDA,    // 미국 식품의약국 (21 CFR Part 803 / 7)
    /** 유럽연합 MDR 2017/745 (Competent Authority) */
    EU_MDR  // 유럽연합 MDR 2017/745 (Competent Authority)
}
