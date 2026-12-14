import React, { useState } from 'react';

/**
 * @fileoverview [기능 정의] CSS 3D Transform 기반 경량 입체 포장 박스 시각화 컴포넌트 (`Packing3DVisualizer`)
 * @description [주요 역할] 인박스·아웃박스·팔레트 제원(장×폭×고 mm)과 입수량을 바탕으로 드래그 회전 가능한 3D 직육면체를 렌더링합니다.
 *   - Props 계약: `{ type = 'outbox', length = 300, width = 200, height = 150, qty = 1, title = '3D 입체 구조' }`
 *   - Portal / `z-index`: 미사용 (문서 흐름 내 인라인 3D 뷰포트 카드로 렌더링)
 *   - 스타일 규칙: Tailwind CSS 미사용 (`index.css` / MUI `sx` / 인라인 `style` 전용)
 *   - 3D 엔진 참고: WebGL/Three.js를 사용하지 않고 순수 CSS 3D(`perspective: 800px`, `transformStyle: 'preserve-3d'`)로 동작하므로 별도의 `geometry`/`material`/`renderer.dispose()` 언마운트 정리가 필요하지 않습니다.
 * @api [연동 API] 직접 호출 없음 (상위 계산기/모달에서 제원 props 전달)
 * @related [연관 모듈] `PackagingViewer3D.jsx`, `OutboxSpecCalculatorPage.jsx`
 */
export default function Packing3DVisualizer({ type = 'outbox', length = 300, width = 200, height = 150, qty = 1, title = '3D 입체 구조' }) {
    const [viewAngle, setViewAngle] = useState({ rx: -25, ry: 45 });
    const [isDragging, setIsDragging] = useState(false);
    const [dragStart, setDragStart] = useState({ x: 0, y: 0 });

    // 1. 입력 치수(mm) 하한선 50mm 보정 (0/음수/NaN 방어)
    const l = Math.max(parseFloat(length) || 300, 50);
    const w = Math.max(parseFloat(width) || 200, 50);
    const h = Math.max(parseFloat(height) || 150, 50);

    // 2. 220px 뷰포트 안에 안정적으로 수용되도록 최대 치수(최소 400mm 기준) 대비 160px 스케일 팩터 산출
    const maxDim = Math.max(l, w, h, 400);
    const scaleFactor = 160 / maxDim;

    const scaledL = l * scaleFactor;
    const scaledW = w * scaleFactor;
    const scaledH = h * scaleFactor;

    // 3. 마우스 드래그 시작/이동/종료 핸들러 (상하 각도 rx는 -80°~10° 범위로 클램핑)
    const handleMouseDown = (e) => {
        setIsDragging(true);
        setDragStart({ x: e.clientX, y: e.clientY });
    };

    const handleMouseMove = (e) => {
        if (!isDragging) return;
        const dx = e.clientX - dragStart.x;
        const dy = e.clientY - dragStart.y;
        setViewAngle(prev => ({
            rx: Math.min(Math.max(prev.rx - dy * 0.5, -80), 10),
            ry: prev.ry + dx * 0.5
        }));
        setDragStart({ x: e.clientX, y: e.clientY });
    };

    const handleMouseUp = () => setIsDragging(false);

    // 4. 포장 유형(pallet / inbox / outbox)별 3면 명암 테마 색상 정의
    const colors = type === 'pallet' ? {
        top: '#d97706',
        front: '#b45309',
        side: '#92400e',
        border: '#78350f',
        accent: '#f59e0b'
    } : type === 'inbox' ? {
        top: '#3b82f6',
        front: '#2563eb',
        side: '#1d4ed8',
        border: '#1e40af',
        accent: '#60a5fa'
    } : {
        top: '#10b981',
        front: '#059669',
        side: '#047857',
        border: '#065f46',
        accent: '#34d399'
    };

    return (
        <div style={{ background: '#0f172a', borderRadius: '12px', padding: '16px', color: '#fff', border: '1px solid #334155', boxShadow: '0 4px 12px rgba(0,0,0,0.2)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px', borderBottom: '1px solid #1e293b', paddingBottom: '8px' }}>
                <span style={{ fontWeight: 'bold', fontSize: '13px', color: '#94a3b8', display: 'flex', alignItems: 'center', gap: '6px' }}>
                    🧊 {title} <span style={{ fontSize: '11px', color: '#64748b' }}>(드래그하여 360° 회전)</span>
                </span>
                <span style={{ fontSize: '11px', color: colors.accent, fontWeight: 'bold', background: 'rgba(255,255,255,0.05)', padding: '2px 8px', borderRadius: '4px' }}>
                    {l} &times; {w} &times; {h} mm
                </span>
            </div>

            {/* 3D Canvas Container */}
            <div
                onMouseDown={handleMouseDown}
                onMouseMove={handleMouseMove}
                onMouseUp={handleMouseUp}
                onMouseLeave={handleMouseUp}
                style={{
                    height: '220px',
                    perspective: '800px',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    cursor: isDragging ? 'grabbing' : 'grab',
                    userSelect: 'none',
                    position: 'relative',
                    overflow: 'hidden'
                }}
            >
                {/* Grid Floor */}
                <div style={{
                    position: 'absolute',
                    width: '300px',
                    height: '300px',
                    border: '1px dashed #334155',
                    borderRadius: '50%',
                    transform: `rotateX(75deg) translateZ(-80px)`,
                    background: 'radial-gradient(circle, rgba(51,65,85,0.2) 0%, rgba(15,23,42,0) 70%)',
                    pointerEvents: 'none'
                }} />

                {/* 3D Cube Container */}
                <div style={{
                    width: `${scaledL}px`,
                    height: `${scaledH}px`,
                    position: 'relative',
                    transformStyle: 'preserve-3d',
                    transform: `rotateX(${viewAngle.rx}deg) rotateY(${viewAngle.ry}deg)`,
                    transition: isDragging ? 'none' : 'transform 0.1s ease-out'
                }}>
                    {/* Top Face */}
                    <div style={{
                        position: 'absolute',
                        width: `${scaledL}px`,
                        height: `${scaledW}px`,
                        background: colors.top,
                        opacity: 0.9,
                        transform: `rotateX(90deg) translateZ(${scaledW / 2}px)`,
                        border: `1px solid ${colors.border}`,
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        fontSize: '11px',
                        fontWeight: 'bold',
                        color: '#fff',
                        boxShadow: 'inset 0 0 15px rgba(255,255,255,0.2)'
                    }}>
                        상단 (Top: {l}mm)
                    </div>

                    {/* Front Face */}
                    <div style={{
                        position: 'absolute',
                        width: `${scaledL}px`,
                        height: `${scaledH}px`,
                        background: colors.front,
                        opacity: 0.95,
                        transform: `translateZ(${scaledW / 2}px)`,
                        border: `1px solid ${colors.border}`,
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        justifyContent: 'center',
                        fontSize: '11px',
                        fontWeight: 'bold',
                        color: '#fff',
                        boxShadow: 'inset 0 0 15px rgba(0,0,0,0.2)'
                    }}>
                        <span>정면 (Front)</span>
                        <span style={{ fontSize: '10px', opacity: 0.8 }}>높이: {h}mm</span>
                    </div>

                    {/* Right Side Face */}
                    <div style={{
                        position: 'absolute',
                        width: `${scaledW}px`,
                        height: `${scaledH}px`,
                        background: colors.side,
                        opacity: 0.9,
                        transform: `rotateY(90deg) translateZ(${scaledL - scaledW / 2}px)`,
                        border: `1px solid ${colors.border}`,
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        justifyContent: 'center',
                        fontSize: '10.5px',
                        fontWeight: 'bold',
                        color: '#fff',
                        boxShadow: 'inset 0 0 15px rgba(0,0,0,0.3)'
                    }}>
                        <span>측면 (Side)</span>
                        <span style={{ fontSize: '10px', opacity: 0.8 }}>폭: {w}mm</span>
                    </div>
                </div>
            </div>

            {/* 제원 요약 바 */}
            <div style={{ display: 'flex', justifyContent: 'space-around', fontSize: '12px', color: '#94a3b8', paddingTop: '10px', borderTop: '1px solid #1e293b' }}>
                <div>가로(Length): <b style={{ color: '#fff' }}>{l} mm</b></div>
                <div>세로(Width): <b style={{ color: '#fff' }}>{w} mm</b></div>
                <div>높이(Height): <b style={{ color: '#fff' }}>{h} mm</b></div>
                {qty && <div>입수량: <b style={{ color: colors.accent }}>{qty} ea</b></div>}
            </div>
        </div>
    );
}
