/**
 * @fileoverview 데이터 없음(0건) 상태를 일관되게 표시하는 공통 빈 상태(Empty State) 컴포넌트
 * @description
 * - Props 계약: `message`(string, 빈 상태 안내 문구), `icon`(string, 표시할 이모지/아이콘, 기본값 `'🔍'`)
 * - Portal / z-index 규칙: 해당 없음 (인라인 블록 요소로 부모 레이아웃 내부에 렌더링, Portal/`z-index` 미사용)
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 대시보드 및 리스트 뷰에서 조회 결과가 0건일 때 점선 테두리 카드 형태로 안내 UI를 출력합니다.
 * @api 없음 (순수 프레젠테이션 컴포넌트)
 * @related ./common/CommonLoadingView.jsx
 */
import React from 'react';

/**
 * 대시보드 및 리스트 뷰에서 데이터가 없는 경우(0건)
 * 일관된 UI 피드백을 전달하기 위한 공통 빈 상태 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {string} props.message 화면에 표시할 빈 상태 설명 메시지
 * @param {string} [props.icon='🔍'] 표시할 이모지 또는 아이콘 (기본값: 🔍)
 * @returns {JSX.Element} 빈 상태 안내 카드 UI
 */
const EmptyState = ({ message, icon = '🔍' }) => {
    return (
        <div style={{
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            padding: '30px 20px',
            textAlign: 'center',
            color: '#94a3b8',
            background: '#f8fafc',
            borderRadius: '12px',
            border: '1px dashed #cbd5e1',
            margin: '8px 0',
            width: '100%',
            boxSizing: 'border-box'
        }}>
            <span style={{ fontSize: '32px', marginBottom: '10px', display: 'block' }}>{icon}</span>
            <span style={{ fontSize: '13px', fontWeight: '600', color: '#64748b', lineHeight: '1.4' }}>
                {message}
            </span>
        </div>
    );
};

export default EmptyState;
