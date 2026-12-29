/**
 * @fileoverview 조회 화면 공용 로딩 상태 관리 훅 및 페인트 완료 지연 해제 유틸리티
 * @description API 응답 수신 후 데이터 가공 및 AG-Grid 등 DOM 페인트가 완료되는 시점(2-프레임 rAF)까지
 * 로딩 상태를 유지하여 화면 깜빡임이나 미렌더링 구간 노출을 방지합니다.
 * @related useQualityManagement.js
 */

import { useState, useCallback, useRef, useEffect } from 'react';

/**
 * API 응답 후 데이터 가공/그리드 렌더링이 완료되는 시점(2-프레임 페인트)까지 로딩 상태를 유지한 뒤 해제합니다.
 *
 * @description `requestAnimationFrame`을 2중 중첩 호출하여 브라우저의 레이아웃·페인트 사이클이
 * 완전히 끝난 다음 `setLoading(false)`를 실행합니다. (`requestAnimationFrame` 미지원 환경은 즉시 해제)
 * @param {Function} setLoading - 로딩 상태를 false로 전환할 상태 세터 또는 콜백 함수
 * @returns {void}
 */
export const finishLoadingAfterPaint = (setLoading: (loading: boolean) => void): void => {
    // 1. 브라우저가 레이아웃 계산과 페인트를 모두 마친 2프레임 뒤 로딩 해제
    if (typeof requestAnimationFrame === 'function') {
        requestAnimationFrame(() => {
            requestAnimationFrame(() => {
                setLoading(false);
            });
        });
    } else {
        // 2. 비브라우저/SSR 테스트 환경에서는 즉시 해제
        setLoading(false);
    }
};

/**
 * 조회 화면 공용 로딩 훅 (서버 조회 시작 + 프론트엔드 2-프레임 페인트 완료 지연 해제 통합)
 *
 * @description 컴포넌트 언마운트 여부를 `mountedRef`로 추적하여 비동기 페인트 대기 중
 * 메모리 누수나 언마운트된 상태 업데이트 경고를 방지합니다.
 * @param {boolean} [initialState=false] - 초기 로딩 상태
 * @returns {{ loading: boolean, setLoading: Function, startLoading: Function, finishLoading: Function }}
 * 로딩 상태 및 제어 함수 객체
 */
export const useDataLoading = (initialState: boolean = false) => {
    // 로딩 상태 및 언마운트 안전 가드 ref
    const [loading, setLoadingState] = useState(initialState);
    const mountedRef = useRef(true);

    // 마운트 상태 추적(언마운트 후 비동기 setState 경고 방지)
    useEffect(() => {
        mountedRef.current = true;
        return () => {
            mountedRef.current = false;
        };
    }, []);

    /** 로딩 오버레이를 즉시 활성화합니다. */
    const startLoading = useCallback(() => {
        if (mountedRef.current) {
            setLoadingState(true);
        }
    }, []);

    /** 2-프레임 페인트 완료 후 언마운트 여부를 확인해 안전하게 로딩을 해제합니다. */
    const finishLoading = useCallback(() => {
        finishLoadingAfterPaint(() => {
            if (mountedRef.current) {
                setLoadingState(false);
            }
        });
    }, []);

    return { loading, setLoading: setLoadingState, startLoading, finishLoading };
};

export default useDataLoading;
