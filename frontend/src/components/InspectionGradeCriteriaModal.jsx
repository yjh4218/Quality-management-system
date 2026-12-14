/**
 * @fileoverview 입고검사 등급(집중·일반·간소화 점검) 자동 판정 기준 설정 모달
 * @description
 * - Props 계약: `isOpen`(boolean), `onClose`(Function), `onSaved`(Function, 저장 완료 후 재계산/목록 갱신 콜백)
 * - Portal / z-index 규칙: `ReactDOM.createPortal(..., document.body)`를 통해 `document.body` 직하위에 포탈 렌더링하며, 백드롭 오버레이는 `zIndex: 10020`을 사용합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 index.css `.modal-overlay` + 인라인 style 전용)
 * - 주요 기능: 최근 부적합 판단 기간(`lookbackDays`), 집중 점검 전환 건수(`tightenedDefectCount`), 해제/간소화 연속 적합 기준을 조회·검증·저장합니다.
 * @api GET /api/quality/inbound/inspection-grade-criteria (`getInspectionGradeCriteria`), PUT /api/quality/inbound/inspection-grade-criteria (`updateInspectionGradeCriteria`)
 * @related ../api.jsx, ./common/CommonLoadingView.jsx
 */
import React, { useState, useEffect } from 'react';
import CommonLoadingView from './common/CommonLoadingView';
import { createPortal } from 'react-dom';
import { toast } from 'react-toastify';
import { getInspectionGradeCriteria, updateInspectionGradeCriteria } from '../api';

// 서버 조회 실패 또는 초기 마운트 시 사용할 기본 검수 등급 기준값
const DEFAULT_CRITERIA = {
    lookbackDays: 180,
    tightenedDefectCount: 1,
    releaseConsecutivePass: 3,
    reducedConsecutivePass: 5
};

/**
 * 입고검사 등급 자동 판정 기준을 조회하고 실시간으로 수정·적용하는 모달 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {boolean} props.isOpen 모달 열림 여부
 * @param {Function} props.onClose 모달 닫기 콜백
 * @param {Function} [props.onSaved] 저장 완료 후 호출되는 콜백 (갱신된 기준 데이터 전달)
 * @returns {JSX.Element|null} 검수 등급 기준 설정 모달 또는 `null`
 */
const InspectionGradeCriteriaModal = ({ isOpen, onClose, onSaved }) => {
    // 기준 폼 입력 상태, 조회 로딩 상태, 저장 중 상태
    const [form, setForm] = useState(DEFAULT_CRITERIA);
    const [loading, setLoading] = useState(false);
    const [saving, setSaving] = useState(false);

    // 모달이 열릴 때마다 현재 서버의 검수 등급 기준을 조회해 폼에 채웁니다. (언마운트/닫힘 시 cancelled 플래그로 race condition 방지)
    useEffect(() => {
        if (!isOpen) return;
        let cancelled = false;
        setLoading(true);
        getInspectionGradeCriteria()
            .then(res => {
                if (!cancelled && res?.data) {
                    setForm({
                        lookbackDays: res.data.lookbackDays ?? DEFAULT_CRITERIA.lookbackDays,
                        tightenedDefectCount: res.data.tightenedDefectCount ?? DEFAULT_CRITERIA.tightenedDefectCount,
                        releaseConsecutivePass: res.data.releaseConsecutivePass ?? DEFAULT_CRITERIA.releaseConsecutivePass,
                        reducedConsecutivePass: res.data.reducedConsecutivePass ?? DEFAULT_CRITERIA.reducedConsecutivePass
                    });
                }
            })
            .catch(() => {
                if (!cancelled) toast.error('검수 등급 기준을 불러오지 못했습니다.');
            })
            .finally(() => {
                if (!cancelled) setLoading(false);
            });
        return () => { cancelled = true; };
    }, [isOpen]);

    if (!isOpen) return null;

    /**
     * 숫자 입력 필드의 값을 폼 상태에 반영합니다. (빈 문자열 입력 허용)
     * @param {string} field 폼 필드명
     * @returns {Function} input onChange 핸들러
     */
    const handleNumberChange = (field) => (e) => {
        const val = e.target.value;
        setForm(prev => ({
            ...prev,
            [field]: val === '' ? '' : Number(val)
        }));
    };

    /**
     * 입력된 검수 등급 기준을 검증한 뒤 서버에 저장하고 부모 목록/통계 재계산을 트리거합니다.
     * @param {React.FormEvent} e 폼 제출 이벤트
     * @returns {Promise<void>}
     */
    const handleSave = async (e) => {
        // 1. 기본 폼 제출 새로고침 차단 및 숫자형 payload 정규화
        e.preventDefault();
        const payload = {
            lookbackDays: Number(form.lookbackDays),
            tightenedDefectCount: Number(form.tightenedDefectCount),
            releaseConsecutivePass: Number(form.releaseConsecutivePass),
            reducedConsecutivePass: Number(form.reducedConsecutivePass)
        };

        // 2. 모든 기준값이 1 이상의 정수인지 검증
        if (Object.values(payload).some(v => !Number.isInteger(v) || v < 1)) {
            toast.warning('모든 기준 수치는 1 이상의 정수여야 합니다.');
            return;
        }
        // 3. 간소화 점검 기준이 집중 점검 해제 기준 이상인지 논리 정합성 검증
        if (payload.reducedConsecutivePass < payload.releaseConsecutivePass) {
            toast.warning('간소화 점검 연속 적합 기준은 집중 점검 해제 기준 이상이어야 합니다.');
            return;
        }

        // 4. 저장 요청 실행 및 완료 후 부모 콜백(onSaved) 호출 후 모달 닫기
        setSaving(true);
        try {
            const res = await updateInspectionGradeCriteria(payload);
            toast.success('검수 등급 기준이 저장되었습니다. 목록과 통계를 즉시 재계산합니다.');
            if (onSaved) await onSaved(res.data);
            onClose();
        } catch (err) {
            // 5. 서버 오류 메시지 우선 추출 후 에러 토스트 표시
            const msg = err?.response?.data?.message || '검수 등급 기준 저장에 실패했습니다.';
            toast.error(msg);
        } finally {
            // 6. 저장 상태 해제
            setSaving(false);
        }
    };

    return createPortal(
        <div
            className="modal-overlay"
            style={{ zIndex: 10020 }}
            role="dialog"
            aria-modal="true"
            onClick={onClose}
        >
            <div
                onClick={(e) => e.stopPropagation()}
                style={{
                    width: '620px',
                    maxWidth: '94vw',
                    backgroundColor: '#ffffff',
                    borderRadius: '14px',
                    boxShadow: '0 20px 25px -5px rgba(0,0,0,0.2)',
                    display: 'flex',
                    flexDirection: 'column',
                    overflow: 'hidden'
                }}
            >
                <div style={{
                    padding: '18px 24px',
                    borderBottom: '1px solid #e2e8f0',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    backgroundColor: '#f8fafc'
                }}>
                    <div>
                        <h3 style={{ margin: 0, fontSize: '17px', fontWeight: '800', color: '#0f172a' }}>
                            ⚙️ 입고검사 등급 기준 설정
                        </h3>
                        <p style={{ margin: '4px 0 0 0', fontSize: '12px', color: '#64748b' }}>
                            품목별 집중 점검 / 일반 점검 / 간소화 점검 자동 판정 기준을 실시간으로 설정합니다.
                        </p>
                    </div>
                    <button
                        type="button"
                        onClick={onClose}
                        style={{
                            border: 'none',
                            background: 'transparent',
                            fontSize: '20px',
                            cursor: 'pointer',
                            color: '#64748b'
                        }}
                    >
                        ×
                    </button>
                </div>

                <form onSubmit={handleSave}>
                    <div style={{ padding: '20px 24px', display: 'flex', flexDirection: 'column', gap: '14px', maxHeight: '70vh', overflowY: 'auto' }}>
                        {loading ? (
                            <CommonLoadingView variant="inline" message="현재 검사 기준을 불러오는 중입니다..." minHeight="180px" />
                        ) : (
                            <>
                                <div style={{ padding: '12px 14px', borderRadius: '10px', border: '1px solid #e2e8f0', backgroundColor: '#f8fafc' }}>
                                    <label style={{ display: 'block', fontSize: '13px', fontWeight: '800', color: '#1e293b', marginBottom: '6px' }}>
                                        1. 부적합 이력 판단 기간 (일)
                                    </label>
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                        <input
                                            type="number"
                                            min="1"
                                            value={form.lookbackDays}
                                            onChange={handleNumberChange('lookbackDays')}
                                            style={{ width: '120px', padding: '7px 10px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', fontWeight: '700' }}
                                        />
                                        <span style={{ fontSize: '12.5px', color: '#475569' }}>일 이내 입고 이력을 기준으로 집중 점검 여부를 판정합니다.</span>
                                    </div>
                                </div>

                                <div style={{ padding: '12px 14px', borderRadius: '10px', border: '1px solid #fca5a5', backgroundColor: '#fef2f2' }}>
                                    <label style={{ display: 'block', fontSize: '13px', fontWeight: '800', color: '#991b1b', marginBottom: '6px' }}>
                                        2. 🔴 집중 점검 대상 전환 기준 (기간 내 부적합 건수)
                                    </label>
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                        <input
                                            type="number"
                                            min="1"
                                            value={form.tightenedDefectCount}
                                            onChange={handleNumberChange('tightenedDefectCount')}
                                            style={{ width: '120px', padding: '7px 10px', borderRadius: '6px', border: '1px solid #f87171', fontSize: '13px', fontWeight: '700' }}
                                        />
                                        <span style={{ fontSize: '12.5px', color: '#7f1d1d' }}>건 이상 부적합 발생 시 집중 점검 대상으로 전환됩니다.</span>
                                    </div>
                                </div>

                                <div style={{ padding: '12px 14px', borderRadius: '10px', border: '1px solid #fde047', backgroundColor: '#fefce8' }}>
                                    <label style={{ display: 'block', fontSize: '13px', fontWeight: '800', color: '#854d0e', marginBottom: '6px' }}>
                                        3. 🟡 집중 점검 해제 (일반 복귀) 기준
                                    </label>
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                        <input
                                            type="number"
                                            min="1"
                                            value={form.releaseConsecutivePass}
                                            onChange={handleNumberChange('releaseConsecutivePass')}
                                            style={{ width: '120px', padding: '7px 10px', borderRadius: '6px', border: '1px solid #facc15', fontSize: '13px', fontWeight: '700' }}
                                        />
                                        <span style={{ fontSize: '12.5px', color: '#713f12' }}>회 이상 직전 부적합 이후 연속 적합 시 일반 점검으로 복귀합니다.</span>
                                    </div>
                                </div>

                                <div style={{ padding: '12px 14px', borderRadius: '10px', border: '1px solid #86efac', backgroundColor: '#f0fdf4' }}>
                                    <label style={{ display: 'block', fontSize: '13px', fontWeight: '800', color: '#166534', marginBottom: '6px' }}>
                                        4. 🟢 간소화 점검 전환 기준 (부적합 0건 + 연속 적합)
                                    </label>
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                        <input
                                            type="number"
                                            min="1"
                                            value={form.reducedConsecutivePass}
                                            onChange={handleNumberChange('reducedConsecutivePass')}
                                            style={{ width: '120px', padding: '7px 10px', borderRadius: '6px', border: '1px solid #4ade80', fontSize: '13px', fontWeight: '700' }}
                                        />
                                        <span style={{ fontSize: '12.5px', color: '#14532d' }}>회 이상 연속 적합(부적합 0건) 달성 시 간소화 점검 대상이 됩니다.</span>
                                    </div>
                                </div>

                                <div style={{
                                    padding: '12px 14px',
                                    borderRadius: '10px',
                                    backgroundColor: '#eff6ff',
                                    border: '1px solid #bfdbfe',
                                    fontSize: '12.5px',
                                    color: '#1e3a8a',
                                    lineHeight: 1.5
                                }}>
                                    <strong>📌 현재 기준 요약 미리보기:</strong><br />
                                    최근 <strong>{form.lookbackDays || 0}일</strong> 내 부적합 <strong>{form.tightenedDefectCount || 0}건 이상</strong> 시 🔴 집중 점검, 이후 <strong>{form.releaseConsecutivePass || 0}회</strong> 연속 적합 시 🟡 일반 복귀, 부적합 0건 + <strong>{form.reducedConsecutivePass || 0}회</strong> 연속 적합 시 🟢 간소화 점검
                                </div>
                            </>
                        )}
                    </div>

                    <div style={{
                        padding: '14px 24px',
                        borderTop: '1px solid #e2e8f0',
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        backgroundColor: '#f8fafc'
                    }}>
                        <button
                            type="button"
                            onClick={onClose}
                            style={{
                                padding: '8px 18px',
                                borderRadius: '8px',
                                border: '1px solid #cbd5e1',
                                backgroundColor: '#ffffff',
                                color: '#334155',
                                fontWeight: '700',
                                fontSize: '13px',
                                cursor: 'pointer'
                            }}
                        >
                            취소
                        </button>
                        <button
                            type="submit"
                            disabled={loading || saving}
                            style={{
                                padding: '8px 22px',
                                borderRadius: '8px',
                                border: 'none',
                                backgroundColor: '#2563eb',
                                color: '#ffffff',
                                fontWeight: '800',
                                fontSize: '13px',
                                cursor: (loading || saving) ? 'not-allowed' : 'pointer',
                                opacity: (loading || saving) ? 0.6 : 1
                            }}
                        >
                            {saving ? '저장 중...' : '기준 저장 및 즉시 적용'}
                        </button>
                    </div>
                </form>
            </div>
        </div>,
        document.body
    );
};

export default InspectionGradeCriteriaModal;
