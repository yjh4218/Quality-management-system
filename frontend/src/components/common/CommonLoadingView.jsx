import React from 'react';
import { CircularProgress, LinearProgress } from '@mui/material';

/**
 * QMS/IMS 공통 로딩 뷰 (Tailwind 미사용, 인라인/MUI 표준 스타일)
 * - variant="page": 탭/컨테이너 내부 전체를 덮는 상단 진행바 + 중앙 카드형 스피너 (position: absolute로 비활성 MDI 탭 간섭 차단)
 * - variant="inline": 테이블/드로어/섹션 내부용 컴팩트 스피너
 */
const CommonLoadingView = ({
    variant = 'inline',
    message = '데이터를 불러오는 중입니다...',
    subMessage = '',
    minHeight = '140px'
}) => {
    if (variant === 'page') {
        return (
            <div
                role="status"
                aria-live="polite"
                style={{
                    position: 'absolute',
                    inset: 0,
                    zIndex: 30,
                    backgroundColor: 'rgba(248, 250, 252, 0.86)',
                    backdropFilter: 'blur(2px)',
                    display: 'flex',
                    flexDirection: 'column',
                    alignItems: 'center',
                    justifyContent: 'center'
                }}
            >
                <div style={{ position: 'absolute', top: 0, left: 0, right: 0 }}>
                    <LinearProgress sx={{ height: 3 }} />
                </div>
                <div
                    style={{
                        backgroundColor: '#ffffff',
                        border: '1px solid #e2e8f0',
                        borderRadius: '14px',
                        padding: '24px 32px',
                        boxShadow: '0 10px 25px -5px rgba(15, 23, 42, 0.08)',
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        gap: '12px',
                        maxWidth: '340px',
                        textAlign: 'center'
                    }}
                >
                    <CircularProgress
                        size={32}
                        thickness={4}
                        style={{ width: 32, height: 32, minWidth: 32, minHeight: 32, flexShrink: 0 }}
                        sx={{ color: '#0284c7', width: '32px !important', height: '32px !important' }}
                    />
                    <div style={{ fontSize: '14px', fontWeight: 700, color: '#0f172a' }}>{message}</div>
                    {subMessage && (
                        <div style={{ fontSize: '12px', color: '#64748b', lineHeight: 1.5 }}>{subMessage}</div>
                    )}
                </div>
            </div>
        );
    }

    return (
        <div
            role="status"
            aria-live="polite"
            style={{
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                justifyContent: 'center',
                gap: '10px',
                padding: '24px 16px',
                minHeight,
                width: '100%',
                textAlign: 'center'
            }}
        >
            <CircularProgress size={24} thickness={4} sx={{ color: '#0284c7' }} />
            <div style={{ fontSize: '13px', fontWeight: 600, color: '#475569' }}>{message}</div>
            {subMessage && (
                <div style={{ fontSize: '12px', color: '#94a3b8' }}>{subMessage}</div>
            )}
        </div>
    );
};

export default CommonLoadingView;
