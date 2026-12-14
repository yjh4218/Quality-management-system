import React from 'react';
import { CircularProgress, LinearProgress } from '@mui/material';

/**
 * @fileoverview QMS/IMS 공통 로딩 뷰 컴포넌트
 * @description `variant="page"`(상단 `LinearProgress` + 반투명 블러 카드형 스피너, `position: absolute`로 비활성 MDI 탭 간섭 차단)와 `variant="inline"`(컨테이너 내부용 컴팩트 스피너) 두 가지 로딩 UI를 제공합니다.
 *              Tailwind CSS 미사용 (MUI `sx` 및 인라인 `style` 전용).
 * @api 없음
 * @related DataGrid, RegulatoryManualBanner
 * @param {Object} props
 * @param {'page'|'inline'} [props.variant='inline'] - 로딩 뷰 표시 형태
 * @param {string} [props.message='데이터를 불러오는 중입니다...'] - 주 안내 문구
 * @param {string} [props.subMessage=''] - 보조 안내 문구
 * @param {string} [props.minHeight='140px'] - inline 모드 최소 높이
 * @returns {JSX.Element} 로딩 상태 UI
 */
const CommonLoadingView = ({
    variant = 'inline',
    message = '데이터를 불러오는 중입니다...',
    subMessage = '',
    minHeight = '140px'
}) => {
    // 1. 페이지 전체 오버레이 모드(position: absolute로 활성 MDI 탭 내부에만 격리)
    if (variant === 'page') {
        // 2. 드로어/카드 내부용 인라인 컴팩트 스피너 모드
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

    // 2. 드로어/카드 내부용 인라인 컴팩트 스피너 모드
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
