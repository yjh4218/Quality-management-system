/**
 * @fileoverview [기능 정의] 대시보드 공용 빈 상태(Empty State) 표시 컴포넌트
 * @description [주요 역할] 조회 결과가 없을 때 아이콘, 제목, 안내 메시지를 중앙 정렬로 표시. Tailwind CSS 미사용 (`index.css` / MUI `sx` / 인라인 `style` 전용).
 * @api [연동 API] 없음 (순수 프레젠테이션 컴포넌트)
 * @related [연관 모듈] `AnalyticsDashboardShell.jsx`, `DashboardDataTable.jsx`
 */
import React from 'react';

export default function EmptyState({ icon = "📋", title = "데이터가 없습니다", message = "" }) {
    return (
        <div style={{
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            padding: '48px 24px',
            textAlign: 'center'
        }}>
            <div style={{ fontSize: '48px', marginBottom: '16px' }}>{icon}</div>
            <h3 style={{ fontSize: '16px', fontWeight: '700', color: '#1e293b', marginBottom: '8px', margin: 0 }}>
                {title}
            </h3>
            {message && (
                <p style={{ fontSize: '13px', color: '#64748b', maxWidth: '420px', margin: 0, lineHeight: '1.5' }}>
                    {message}
                </p>
            )}
        </div>
    );
}
