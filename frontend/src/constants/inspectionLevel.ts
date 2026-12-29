/**
 * @fileoverview 입고 품질검사 등급(집중 점검·일반·간소화) 메타데이터 상수 및 조회 유틸
 * @description 제조사별 품질 이력에 따른 검사 등급 배지 라벨 및 색상(인라인 스타일 전용, Tailwind 미사용)을 정의합니다.
 * @api 없음 (정적 상수 모듈)
 * @related ../QualityManagementPage.jsx, ../hooks/useQualityManagement.js
 */
/** 검사 등급별 라벨 및 배지 색상 메타데이터 맵 */
export const INSPECTION_LEVEL_META = {
    TIGHTENED: {
        key: 'TIGHTENED',
        label: '🔴 집중 점검',
        shortLabel: '집중 점검 대상',
        bg: '#fef2f2',
        color: '#dc2626',
        border: '#fca5a5'
    },
    NORMAL: {
        key: 'NORMAL',
        label: '🟡 일반',
        shortLabel: '일반 점검',
        bg: '#fefce8',
        color: '#ca8a04',
        border: '#fde047'
    },
    REDUCED: {
        key: 'REDUCED',
        label: '🟢 간소화',
        shortLabel: '간소화 점검',
        bg: '#f0fdf4',
        color: '#16a34a',
        border: '#86efac'
    }
};

/**
 * 검사 등급 문자열에 해당하는 메타데이터 객체를 대소문자 무관하게 반환합니다.
 *
 * @param {string|null|undefined} level 검사 등급 키 (`TIGHTENED` | `NORMAL` | `REDUCED`)
 * @returns {Object} 등급 메타데이터 객체 (미일치 시 `NORMAL` 기본 반환)
 */
export const getInspectionLevelMeta = (level?: string | null) => {
    // 1. 등급 값이 비어 있으면 기본 일반(NORMAL) 등급 반환
    if (!level) return INSPECTION_LEVEL_META.NORMAL;
    // 2. 대문자 정규화 후 메타데이터 조회, 미존재 시 NORMAL 폴백
    return INSPECTION_LEVEL_META[String(level).toUpperCase()] || INSPECTION_LEVEL_META.NORMAL;
};
