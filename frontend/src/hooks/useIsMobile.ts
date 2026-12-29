/**
 * @fileoverview 반응형 모바일 뷰포트 감지 훅
 * @description `window.matchMedia`를 구독하여 지정한 브레이크포인트 이하의 모바일 화면 여부를 실시간 반환합니다.
 */

import { useState, useEffect } from 'react';

/**
 * 현재 뷰포트가 지정한 브레이크포인트(px) 이하인지 여부를 반환하는 반응형 훅입니다.
 *
 * @param {number} [breakpoint=768] - 모바일 판정 기준 최대 너비(px)
 * @returns {boolean} 뷰포트 너비가 `breakpoint` 이하이면 `true`, 아니면 `false`
 */
export default function useIsMobile(breakpoint: number = 768): boolean {
    // 초기 모바일 여부 상태(SSR 안전 처리)
    const [isMobile, setIsMobile] = useState(() =>
        typeof window !== 'undefined' ? window.innerWidth <= breakpoint : false
    );

    // matchMedia 리스너 등록으로 브레이크포인트 교차 시에만 상태 갱신
    useEffect(() => {
        if (typeof window === 'undefined') return;
        const mq = window.matchMedia(`(max-width: ${breakpoint}px)`);
        const onChange = (e: MediaQueryListEvent) => setIsMobile(e.matches);
        setIsMobile(mq.matches);
        mq.addEventListener('change', onChange);
        return () => mq.removeEventListener('change', onChange);
    }, [breakpoint]);

    return isMobile;
}
