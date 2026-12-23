package com.example.ims.entity;

/** 전자서명 무결성 판정 결과 (조회할 때마다 계산하며 저장하지 않는다). */
public enum SignatureIntegrityStatus {
    VALID,
    /** 서명 후 문서 내용이 바뀜 (재서명 필요) */
    CONTENT_CHANGED,
    /** 서명 기록 자체가 해시와 다름 */
    TAMPERED,
    TARGET_MISSING,
    REVOKED,
    /** 문서 내용에 결속되기 전의 서명 (검증 대상 아님) */
    LEGACY
}
