import React, { useState, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { toast } from 'react-toastify';
import { getInspectionGradeCriteria, updateInspectionGradeCriteria } from '../api';

const DEFAULT_CRITERIA = {
    lookbackDays: 180,
    tightenedDefectCount: 1,
    releaseConsecutivePass: 3,
    reducedConsecutivePass: 5
};

const InspectionGradeCriteriaModal = ({ isOpen, onClose, onSaved }) => {
    const [form, setForm] = useState(DEFAULT_CRITERIA);
    const [loading, setLoading] = useState(false);
    const [saving, setSaving] = useState(false);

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

    const handleNumberChange = (field) => (e) => {
        const val = e.target.value;
        setForm(prev => ({
            ...prev,
            [field]: val === '' ? '' : Number(val)
        }));
    };

    const handleSave = async (e) => {
        e.preventDefault();
        const payload = {
            lookbackDays: Number(form.lookbackDays),
            tightenedDefectCount: Number(form.tightenedDefectCount),
            releaseConsecutivePass: Number(form.releaseConsecutivePass),
            reducedConsecutivePass: Number(form.reducedConsecutivePass)
        };

        if (Object.values(payload).some(v => !Number.isInteger(v) || v < 1)) {
            toast.warning('모든 기준 수치는 1 이상의 정수여야 합니다.');
            return;
        }
        if (payload.reducedConsecutivePass < payload.releaseConsecutivePass) {
            toast.warning('간소화 점검 연속 적합 기준은 집중 점검 해제 기준 이상이어야 합니다.');
            return;
        }

        setSaving(true);
        try {
            const res = await updateInspectionGradeCriteria(payload);
            toast.success('검수 등급 기준이 저장되었습니다. 목록과 통계를 즉시 재계산합니다.');
            if (onSaved) await onSaved(res.data);
            onClose();
        } catch (err) {
            const msg = err?.response?.data?.message || '검수 등급 기준 저장에 실패했습니다.';
            toast.error(msg);
        } finally {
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
                            <div style={{ padding: '30px', textAlign: 'center', color: '#64748b', fontSize: '13px' }}>
                                현재 기준을 불러오는 중입니다...
                            </div>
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
