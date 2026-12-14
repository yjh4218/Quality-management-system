package com.example.ims.util;

import com.example.ims.entity.WmsInbound.OverallStatus;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.extern.slf4j.Slf4j;

/**
 * [기능 정의] {@link WmsInbound.OverallStatus} 열거형과 DB 문자열 컬럼 간의 안전한 JPA AttributeConverter.
 * [주요 역할]
 * - 엔티티의 `OverallStatus` 열거형을 DB 저장용 문자열(`name()`)로 변환합니다.
 * - DB에 null, 공백, 또는 레거시/손상된 문자열이 저장되어 있더라도 500 예외 대신 기본값(`STEP1_WAITING`)으로 안전하게 매핑합니다.
 * [트랜잭션/보안/성능 정책]
 * - 레거시 데이터 발견 시 WARN 로그를 기록하여 데이터 정합성 추적을 지원합니다.
 * [연관 컴포넌트] {@link com.example.ims.entity.WmsInbound.OverallStatus}
 */
@Converter
@Slf4j
public class OverallStatusConverter implements AttributeConverter<OverallStatus, String> {

    /**
     * OverallStatus 열거형을 DB 컬럼 문자열로 변환합니다.
     *
     * @param attribute 엔티티의 OverallStatus 값
     * @return 열거형 상수명 문자열 (null 입력 시 null 반환)
     */
    @Override
    public String convertToDatabaseColumn(OverallStatus attribute) {
        if (attribute == null) {
            return null;
        }
        return attribute.name();
    }

    /**
     * DB 문자열을 OverallStatus 열거형으로 변환하며, 유효하지 않은 값은 {@code STEP1_WAITING}으로 폴백합니다.
     *
     * @param dbData DB에 저장된 상태 문자열
     * @return 매핑된 {@link OverallStatus} (null/공백/미정의 값인 경우 {@code STEP1_WAITING})
     */
    @Override
    public OverallStatus convertToEntityAttribute(String dbData) {
        // 1. null 또는 공백 문자열은 기본 대기 상태(STEP1_WAITING)로 폴백
        if (dbData == null || dbData.trim().isEmpty()) {
            return OverallStatus.STEP1_WAITING;
        }

        try {
            // 2. 표준 열거형 상수명 매핑 시도
            return OverallStatus.valueOf(dbData);
        } catch (IllegalArgumentException e) {
            // 3. 레거시/손상 문자열 발견 시 WARN 로그 기록 후 안전 폴백
            log.warn(">>>> [LEGACY DATA FOUND] Invalid OverallStatus in DB: '{}'. Mapping to STEP1_WAITING.", dbData);
            return OverallStatus.STEP1_WAITING;
        }
    }
}
