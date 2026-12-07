import { useState, useCallback, useRef, useEffect } from 'react';

/**
 * API 응답 후 데이터 가공/그리드 렌더링이 완료되는 시점(2-프레임 페인트)까지 로딩 상태를 유지합니다.
 */
export const finishLoadingAfterPaint = (setLoading) => {
    if (typeof requestAnimationFrame === 'function') {
        requestAnimationFrame(() => {
            requestAnimationFrame(() => {
                setLoading(false);
            });
        });
    } else {
        setLoading(false);
    }
};

/**
 * 조회 화면 공용 로딩 훅 (서버 조회 + 프론트엔드 페인트 완료 지연 해제 통합)
 */
export const useDataLoading = (initialState = false) => {
    const [loading, setLoadingState] = useState(initialState);
    const mountedRef = useRef(true);

    useEffect(() => {
        mountedRef.current = true;
        return () => {
            mountedRef.current = false;
        };
    }, []);

    const startLoading = useCallback(() => {
        if (mountedRef.current) {
            setLoadingState(true);
        }
    }, []);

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
