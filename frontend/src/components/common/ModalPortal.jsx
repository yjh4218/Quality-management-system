import { createPortal } from 'react-dom';

/**
 * 모달/드로어 백드롭이 부모 컨테이너의 overflow/z-index/transform 스태킹 컨텍스트에
 * 갇혀 사이드바 뒤로 잘리지 않도록 document.body 최상위 루트에 렌더링합니다.
 */
export default function ModalPortal({ children }) {
    if (typeof document === 'undefined') {
        return children;
    }
    return createPortal(children, document.body);
}
