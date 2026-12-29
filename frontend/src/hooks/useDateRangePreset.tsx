/**
 * @fileoverview 조회 화면 공용 날짜 범위 계산 및 빠른 기간 프리셋 버튼 훅
 * @description 로컬 타임존 기준 `YYYY-MM-DD` 포맷 변환, 기본 조회 기간(3개월/1년) 산출,
 * 및 전체/월/분기/반년/년 단위 빠른 기간 선택 UI 버튼을 제공합니다.
 * @related useQualityManagement.js
 */

import React from 'react';

/** 기본 조회 기간(개월 수: 3개월) */
export const DEFAULT_RANGE_MONTHS = 3;
/** 감사/이력 화면 기본 조회 기간(연 수: 1년) */
export const AUDIT_RANGE_YEARS = 1;

/**
 * Date 객체 또는 날짜 문자열을 로컬 타임존 기준 `YYYY-MM-DD` 문자열로 변환합니다.
 *
 * @param {Date|string|number} [date=new Date()] - 변환할 날짜 값
 * @returns {string} `YYYY-MM-DD` 형식 문자열 (유효하지 않은 날짜인 경우 빈 문자열)
 */
export function formatLocalDate(date: Date = new Date()): string {
    // 1. Date 인스턴스 정규화 및 유효성 검증
    const d = date instanceof Date ? date : new Date(date);
    if (Number.isNaN(d.getTime())) return '';
    // 2. UTC 시차 왜곡을 피하기 위해 로컬 연/월/일 추출 후 YYYY-MM-DD 조합
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
}

/**
 * 현재 날짜 기준으로 지정된 개월 수만큼 이전부터 오늘까지의 기본 조회 기간을 반환합니다.
 *
 * @param {number} [months=DEFAULT_RANGE_MONTHS] - 과거로 거슬러 올라갈 개월 수
 * @returns {{ startDate: string, endDate: string }} 시작일/종료일(`YYYY-MM-DD`) 객체
 */
export function getDefaultDateRangeMonths(months: number = DEFAULT_RANGE_MONTHS): { startDate: string; endDate: string; } {
    const end = new Date();
    const start = new Date();
    start.setMonth(start.getMonth() - months);
    return {
        startDate: formatLocalDate(start),
        endDate: formatLocalDate(end)
    };
}

/**
 * 현재 날짜 기준으로 지정된 연 수만큼 이전부터 오늘까지의 기본 조회 기간을 반환합니다.
 *
 * @param {number} [years=AUDIT_RANGE_YEARS] - 과거로 거슬러 올라갈 연 수
 * @returns {{ startDate: string, endDate: string }} 시작일/종료일(`YYYY-MM-DD`) 객체
 */
export function getDefaultDateRangeYears(years: number = AUDIT_RANGE_YEARS): { startDate: string; endDate: string; } {
    const end = new Date();
    const start = new Date();
    start.setFullYear(start.getFullYear() - years);
    return {
        startDate: formatLocalDate(start),
        endDate: formatLocalDate(end)
    };
}

/**
 * 대시보드 및 조회 화면에서 전체, 월, 분기, 반년, 년 단위의 빠른 날짜 선택을 제공하는 재사용 훅입니다.
 *
 * @param {Function} setStartDate - 시작일 상태 업데이트 함수
 * @param {Function} setEndDate - 종료일 상태 업데이트 함수
 * @returns {{ applyPreset: Function, renderPresetButtons: Function }}
 * 프리셋 적용 함수(`applyPreset`) 및 버튼 그룹 렌더러(`renderPresetButtons`)
 */
export function useDateRangePreset(setStartDate: (date: string) => void, setEndDate: (date: string) => void): { applyPreset: (type: string) => void; renderPresetButtons: () => React.JSX.Element; } {
    /**
     * 선택한 프리셋 키('전체'|'월'|'분기'|'반년'|'년')에 따라 시작일과 종료일을 계산·반영합니다.
     * @param {string} type - 프리셋 구분 키
     */
    const applyPreset = (type: string) => {
        const today = new Date();
        const endStr = formatLocalDate(today);
        let startObj = new Date();

        // 1. 프리셋 종류별 시작 날짜 역산 ('전체'는 null로 무제한 조회)
        switch (type) {
            case '전체':
            case 'all':
            case 'ALL':
                startObj = null;
                break;
            case '월':
            case 'month':
                startObj.setMonth(today.getMonth() - 1);
                break;
            case '분기':
            case 'quarter':
                startObj.setMonth(today.getMonth() - 3);
                break;
            case '반년':
            case 'halfYear':
                startObj.setMonth(today.getMonth() - 6);
                break;
            case '년':
            case 'year':
                startObj.setFullYear(today.getFullYear() - 1);
                break;
            default:
                break;
        }

        // 2. 전체 기간이면 빈 문자열, 아니면 YYYY-MM-DD 범위 반영
        const startStr = startObj ? formatLocalDate(startObj) : '';
        const finalEndStr = startObj ? endStr : '';
        if (setStartDate) setStartDate(startStr);
        if (setEndDate) setEndDate(finalEndStr);
    };

    /** 빠른 기간 선택 버튼 그룹을 렌더링합니다. (인라인 스타일 전용) */
    const renderPresetButtons = () => (
        <div style={{ display: 'flex', gap: '4px', alignItems: 'center' }}>
            {[
                { label: '전체', key: '전체', title: '전체 기간 무제한 조회' },
                { label: '월', key: '월', title: '최근 1개월' },
                { label: '분기', key: '분기', title: '최근 3개월 (분기)' },
                { label: '반년', key: '반년', title: '최근 6개월 (반년)' },
                { label: '년', key: '년', title: '최근 1년' }
            ].map(b => (
                <button
                    key={b.key}
                    type="button"
                    title={b.title}
                    onClick={() => applyPreset(b.key)}
                    style={{
                        padding: '4px 10px',
                        fontSize: '12px',
                        fontWeight: '600',
                        color: '#4f46e5',
                        backgroundColor: '#eef2ff',
                        border: '1px solid #c7d2fe',
                        borderRadius: '6px',
                        cursor: 'pointer',
                        transition: 'all 0.15s ease',
                        whiteSpace: 'nowrap',
                        height: '32px'
                    }}
                    onMouseEnter={e => {
                        e.currentTarget.style.backgroundColor = '#4f46e5';
                        e.currentTarget.style.color = '#ffffff';
                    }}
                    onMouseLeave={e => {
                        e.currentTarget.style.backgroundColor = '#eef2ff';
                        e.currentTarget.style.color = '#4f46e5';
                    }}
                >
                    {b.label}
                </button>
            ))}
        </div>
    );

    return { applyPreset, renderPresetButtons };
}

export default useDateRangePreset;
