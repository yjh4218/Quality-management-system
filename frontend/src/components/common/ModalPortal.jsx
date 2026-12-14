import { createPortal } from 'react-dom';

/**
 * @fileoverview React Portal 기반 모달 루트 래퍼 컴포넌트
 * @description 모달/드로어 백드롭이 부모 컨테이너의 `overflow`, `z-index`, `transform` 스태킹 컨텍스트에 갇혀 사이드바 뒤로 잘리지 않도록 `createPortal`을 사용해 `document.body` 최상위 루트에 렌더링합니다. (SSR 등 `document` 미존재 시 `children` 그대로 반환)
 *              Tailwind CSS 미사용 (스타일 미적용 순수 Portal 래퍼).
 * @api 없음
 * @related FeedbackCaptureModal, GridConditionalFormattingModal
 * @param {Object} props
 * @param {React.ReactNode} props.children - `document.body`로 포털 렌더링할 모달/오버레이 엘리먼트
 * @returns {React.ReactPortal|React.ReactNode} `document.body` 포털 또는 children
 */
export default function ModalPortal({ children }) {
    if (typeof document === 'undefined') {
        return children;
    }
    return createPortal(children, document.body);
}
