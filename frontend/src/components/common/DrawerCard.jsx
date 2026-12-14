import React from 'react';

/**
 * @fileoverview 드로어 내부 모듈형 정보 카드 컴포넌트
 * @description `StandardWorkspaceDrawer` 내부에서 사용하는 표준 카드 컨테이너입니다.
 *              흰색 배경(`#ffffff`), 테두리(`#e2e8f0`), 상단 헤더(아이콘/제목/우측 액션)와 본문 영역을 제공합니다.
 *              Tailwind CSS 미사용 (`index.css`의 `.drawer-card` 및 인라인 `style` 전용).
 * @api 없음
 * @related StandardWorkspaceDrawer
 * @param {Object} props
 * @param {string} [props.title] - 카드 상단 제목
 * @param {React.ReactNode} [props.icon] - 제목 좌측 아이콘
 * @param {React.ReactNode} [props.headerRight=null] - 헤더 우측 보조 액션 영역
 * @param {React.ReactNode} props.children - 카드 본문 콘텐츠
 * @param {Object} [props.style={}] - 카드 루트 인라인 스타일 오버라이드
 * @param {string} [props.className=''] - 추가 CSS 클래스명
 * @param {Object} [props.bodyStyle={}] - 카드 본문 인라인 스타일 오버라이드
 * @returns {JSX.Element} 정보 카드 컨테이너
 */
const DrawerCard = ({
    title,
    icon,
    headerRight = null,
    children,
    style = {},
    className = '',
    bodyStyle = {}
}) => {
    return (
        <div 
            className={`drawer-card ${className}`}
            style={{
                backgroundColor: '#ffffff',
                border: '1px solid #e2e8f0',
                borderRadius: '12px',
                padding: '20px 24px',
                boxShadow: '0 1px 3px rgba(0, 0, 0, 0.04), 0 1px 2px rgba(0, 0, 0, 0.02)',
                display: 'flex',
                flexDirection: 'column',
                gap: '14px',
                ...style
            }}
        >
            {(title || icon || headerRight) && (
                <div style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    paddingBottom: '12px',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                        {icon && <span style={{ fontSize: '16px' }}>{icon}</span>}
                        {title && (
                            <h3 style={{
                                margin: 0,
                                fontSize: '15px',
                                fontWeight: 800,
                                color: '#1e293b'
                            }}>
                                {title}
                            </h3>
                        )}
                    </div>
                    {headerRight && <div>{headerRight}</div>}
                </div>
            )}
            <div style={{ flex: 1, ...bodyStyle }}>
                {children}
            </div>
        </div>
    );
};

export default DrawerCard;

