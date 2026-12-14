import React, { useEffect, useState, useCallback, useRef } from 'react';
import { createPortal } from 'react-dom';
import { useNavigationGuard } from '../../context/NavigationGuardContext';

/**
 * @fileoverview QMS 표준 워크스페이스 드로어 팝업 컴포넌트
 * @description `createPortal(..., document.body)`로 렌더링되며 좌측 LNB 사이드바를 보존한 채 우측 메인 작업 영역에 블러·딤드 오버레이를 적용합니다.
 *              `useNavigationGuard`를 자동 등록하여 `isDirty` 또는 `onInput`/`onChange` 기반 `autoDirty` 상태 시 닫기/이동 전 저장 확인 가드를 연동합니다.
 *              Tailwind CSS 미사용 (`index.css`의 `.drawer-*` 클래스 및 인라인 `style` 전용).
 * @api 없음 (`NavigationGuardContext` 연동)
 * @related DrawerCard, UnsavedChangesModal, NavigationGuardContext
 * @param {Object} props
 * @param {boolean} [props.isOpen=false] - 드로어 열림 여부
 * @param {Function} [props.onClose] - 드로어 닫기 콜백
 * @param {string} [props.title] - 드로어 제목
 * @param {string} [props.subtitle] - 드로어 부제목
 * @param {string} [props.docNumber] - 문서/식별번호 배지
 * @param {string} [props.revision] - 개정차수 배지
 * @param {React.ReactNode} [props.statusBadge] - 상태 배지 엘리먼트
 * @param {Array<React.ReactNode>} [props.badges=[]] - 추가 배지 배열
 * @param {React.ReactNode} [props.headerRight=null] - 헤더 우측 액션 영역
 * @param {Array<string|{id: string, label?: string, title?: string, icon?: React.ReactNode}>} [props.tabs=[]] - 상단 탭 목록
 * @param {string} [props.activeTab] - 현재 활성 탭 ID
 * @param {Function} [props.onTabChange] - 탭 전환 콜백
 * @param {string} [props.complianceText] - 하단 푸터 규제 표준 문구
 * @param {React.ReactNode} [props.footerLeft=null] - 푸터 좌측 커스텀 영역
 * @param {React.ReactNode} [props.footerRight=null] - 푸터 우측 액션 영역
 * @param {React.ReactNode} [props.children] - 드로어 본문 콘텐츠
 * @param {string} [props.className=''] - 오버레이 추가 클래스
 * @param {string} [props.bodyClassName=''] - 본문 추가 클래스
 * @param {boolean} [props.closeOnBackdrop=true] - 백드롭 클릭 닫기 허용 여부
 * @param {boolean} [props.closeOnEsc=true] - Escape 키 닫기 허용 여부
 * @param {boolean|Function} [props.isDirty] - 미저장 변경 여부 또는 판별 함수
 * @param {Function|null} [props.onSave=null] - 가드 저장 후 진행 콜백
 * @param {Function|null} [props.onDiscard=null] - 가드 변경 폐기 콜백
 * @returns {React.ReactPortal|null} `document.body` 포털 드로어 또는 null
 */
const StandardWorkspaceDrawer = ({
    isOpen = false,
    onClose,
    title,
    subtitle,
    docNumber,
    revision,
    statusBadge,
    badges = [],
    headerRight = null,
    tabs = [],
    activeTab,
    onTabChange,
    complianceText = 'ISO 13485:2016 §4.2.4 & ISO 22716 §17 품질문서화 기준 전문',
    footerLeft = null,
    footerRight = null,
    children,
    className = '',
    bodyClassName = '',
    closeOnBackdrop = true,
    closeOnEsc = true,
    isDirty = undefined,
    onSave = null,
    onDiscard = null
}) => {
    // NavigationGuardContext 등록 훅 및 자동 입력 감지 상태
    const { registerGuard, unregisterGuard } = useNavigationGuard();
    const [autoDirty, setAutoDirty] = useState(false);
    const drawerRef = useRef(null);

    // Reset autoDirty on drawer open
    useEffect(() => {
        if (isOpen) {
            setAutoDirty(false);
        }
    }, [isOpen]);

    // Register navigation guard
    useEffect(() => {
        if (!isOpen) return;
        const guardId = `drawer-${docNumber || title || Math.random()}`;
        registerGuard({
            id: guardId,
            targetName: title || docNumber || '작성 중인 문서',
            isDirty: () => {
                if (typeof isDirty === 'function') return isDirty();
                if (typeof isDirty === 'boolean') return isDirty;
                return autoDirty;
            },
            onClose: () => {
                setAutoDirty(false);
                onClose?.();
            },
            onSave,
            onDiscard: () => {
                setAutoDirty(false);
                onDiscard?.();
            }
        });

        return () => unregisterGuard(guardId);
    }, [isOpen, title, docNumber, isDirty, autoDirty, onClose, onSave, onDiscard, registerGuard, unregisterGuard]);
    // ESC 키 입력 시 드로어 닫기
    useEffect(() => {
        if (!isOpen || !closeOnEsc) return;
        const handleKeyDown = (e) => {
            if (e.key === 'Escape') {
                onClose?.();
            }
        };
        window.addEventListener('keydown', handleKeyDown);
        return () => window.removeEventListener('keydown', handleKeyDown);
    }, [isOpen, closeOnEsc, onClose]);

    if (!isOpen) return null;

    /** 백드롭 영역 직접 클릭 시 closeOnBackdrop 옵션에 따라 드로어를 닫습니다. */
    const handleBackdropClick = (e) => {
        if (closeOnBackdrop && e.target === e.currentTarget) {
            onClose?.();
        }
    };

    return createPortal(
        <div 
            className={`drawer-overlay ${className}`} 
            onClick={handleBackdropClick}
            role="dialog"
            aria-modal="true"
        >
            <div 
                className="drawer" 
                ref={drawerRef}
                onClick={(e) => e.stopPropagation()}
                onInput={() => setAutoDirty(true)}
                onChange={() => setAutoDirty(true)}
            >
                {/* 1. Drawer Header */}
                <div className="drawer-header">
                    <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap', minWidth: 0 }}>
                        {docNumber && (
                            <span 
                                style={{ 
                                    fontFamily: 'monospace', 
                                    fontWeight: 800, 
                                    color: '#2563eb', 
                                    fontSize: '13px', 
                                    background: '#eff6ff', 
                                    padding: '3px 10px', 
                                    borderRadius: '6px', 
                                    border: '1px solid #bfdbfe' 
                                }}
                            >
                                {docNumber}
                            </span>
                        )}
                        {revision && (
                            <span 
                                style={{ 
                                    fontFamily: 'monospace', 
                                    fontWeight: 700, 
                                    color: '#475569', 
                                    fontSize: '12px', 
                                    background: '#f1f5f9', 
                                    padding: '3px 8px', 
                                    borderRadius: '6px', 
                                    border: '1px solid #cbd5e1' 
                                }}
                            >
                                {revision}
                            </span>
                        )}
                        {statusBadge}
                        {badges && badges.map((badge, idx) => (
                            <React.Fragment key={idx}>{badge}</React.Fragment>
                        ))}

                        <div style={{ display: 'flex', flexDirection: 'column', minWidth: 0 }}>
                            <h2 style={{ margin: 0, fontSize: '19px', fontWeight: 800, color: '#0f172a', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                                {title}
                            </h2>
                            {subtitle && (
                                <span style={{ fontSize: '12px', color: '#64748b', marginTop: '2px' }}>
                                    {subtitle}
                                </span>
                            )}
                        </div>
                    </div>

                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexShrink: 0 }}>
                        {headerRight}
                        <button
                            type="button"
                            onClick={onClose}
                            className="secondary close-button"
                            title="팝업 닫기 (Esc)"
                        >
                            <span className="icon">✕</span> 닫기
                        </button>
                    </div>
                </div>

                {/* 2. Drawer Tabs (옵션) */}
                {tabs && tabs.length > 0 && (
                    <div className="drawer-tabs-wrapper">
                        <div className="drawer-tabs">
                            {tabs.map((tab) => {
                                const tabId = typeof tab === 'string' ? tab : tab.id;
                                const tabLabel = typeof tab === 'string' ? tab : (tab.label || tab.title);
                                const tabIcon = typeof tab === 'object' ? tab.icon : null;
                                const isActive = activeTab === tabId;
                                return (
                                    <button
                                        key={tabId}
                                        type="button"
                                        onClick={() => onTabChange?.(tabId)}
                                        className={`drawer-tab-btn ${isActive ? 'active' : ''}`}
                                    >
                                        {tabIcon && <span style={{ marginRight: '6px' }}>{tabIcon}</span>}
                                        {tabLabel}
                                    </button>
                                );
                            })}
                        </div>
                    </div>
                )}

                {/* 3. Drawer Body (모듈형 스크롤 영역) */}
                <div className={`drawer-body ${bodyClassName}`}>
                    {children}
                </div>

                {/* 4. Drawer Footer (규제 표준 & 액션 버튼) */}
                <div className="drawer-footer">
                    <div className="footer-left">
                        {footerLeft ? footerLeft : (
                            complianceText && (
                                <span style={{ fontSize: '12px', color: '#64748b', fontWeight: 500 }}>
                                    🛡️ {complianceText}
                                </span>
                            )
                        )}
                    </div>
                    <div className="footer-right">
                        {footerRight}
                    </div>
                </div>
            </div>
        </div>,
        document.body
    );
};

export default StandardWorkspaceDrawer;

