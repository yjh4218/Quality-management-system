import React, { useState, useEffect, useRef } from 'react';

/**
 * @fileoverview 검색 조건 / 필터 프리셋 관리기 컴포넌트
 * @description 자주 쓰는 복합 검색 조건(`currentFilters`)을 이름으로 저장(`localStorage: qms_presets_${storageKey}`)하고 1클릭으로 적용하거나 삭제할 수 있는 팝오버 UI입니다.
 *              Tailwind CSS 미사용 (`index.css`의 `.cmd-quick-tag` 및 인라인 `style` 전용).
 * @api 없음 (localStorage 연동)
 * @related DataGrid
 * @param {Object} props
 * @param {Object} [props.currentFilters={}] - 현재 화면의 필터 상태 객체
 * @param {Function} [props.onApplyPreset] - 저장된 프리셋 선택 시 호출되는 콜백 `(filters) => void`
 * @param {string} [props.storageKey='filter_presets_default'] - localStorage 저장 키 접미사
 * @returns {JSX.Element} 필터 프리셋 버튼 및 팝오버
 */
const FilterPresetManager = ({
    currentFilters = {},
    onApplyPreset,
    storageKey = 'filter_presets_default'
}) => {
    // 저장된 프리셋 목록, 팝오버 열림, 신규 프리셋명 입력 상태
    const [presets, setPresets] = useState([]);
    const [isOpen, setIsOpen] = useState(false);
    const [presetName, setPresetName] = useState('');
    const [isSaving, setIsSaving] = useState(false);
    const popoverRef = useRef(null);

    const fullStorageKey = `qms_presets_${storageKey}`;

    // 초기 마운트 시 localStorage에서 프리셋 목록 로드
    useEffect(() => {
        try {
            const raw = localStorage.getItem(fullStorageKey);
            if (raw) setPresets(JSON.parse(raw));
        } catch (e) {
            console.error('Load filter presets failed', e);
        }
    }, [fullStorageKey]);

    // 외부 영역 클릭 시 팝오버 및 저장 입력폼 닫기
    useEffect(() => {
        const handleClickOutside = (e) => {
            if (popoverRef.current && !popoverRef.current.contains(e.target)) {
                setIsOpen(false);
                setIsSaving(false);
            }
        };
        if (isOpen) {
            document.addEventListener('mousedown', handleClickOutside);
        }
        return () => document.removeEventListener('mousedown', handleClickOutside);
    }, [isOpen]);

    /** 현재 필터 상태를 입력한 이름으로 localStorage에 저장(동일 이름 덮어쓰기)합니다. */
    const handleSavePreset = () => {
        const name = presetName.trim();
        if (!name) return;

        // 1. 새 프리셋 객체 생성 및 동일 명칭 기존 항목 교체
        const newPreset = {
            id: Date.now(),
            name,
            filters: currentFilters,
            createdAt: new Date().toLocaleDateString()
        };

        const updated = [newPreset, ...presets.filter(p => p.name !== name)];
        setPresets(updated);
        // 2. localStorage 영속화 및 입력창 초기화
        try {
            localStorage.setItem(fullStorageKey, JSON.stringify(updated));
        } catch (e) {
            console.error('Save preset failed', e);
        }

        setPresetName('');
        setIsSaving(false);
    };

    /** 특정 프리셋을 삭제하고 localStorage를 갱신합니다. */
    const handleDeletePreset = (id, e) => {
        e.stopPropagation();
        const updated = presets.filter(p => p.id !== id);
        setPresets(updated);
        try {
            localStorage.setItem(fullStorageKey, JSON.stringify(updated));
        } catch (e) {
            console.error('Delete preset failed', e);
        }
    };

    /** 선택한 프리셋의 필터 조건을 부모 화면에 적용하고 팝오버를 닫습니다. */
    const handleSelectPreset = (preset) => {
        if (onApplyPreset) {
            onApplyPreset(preset.filters);
        }
        setIsOpen(false);
    };

    return (
        <div style={{ position: 'relative', display: 'inline-block' }} ref={popoverRef}>
            <button
                type="button"
                className="cmd-quick-tag"
                onClick={() => setIsOpen(!isOpen)}
                style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '5px',
                    padding: '5px 10px',
                    fontSize: '12px',
                    fontWeight: 600,
                    background: isOpen ? '#eff6ff' : '#ffffff',
                    borderColor: isOpen ? '#3b82f6' : '#cbd5e1',
                    color: isOpen ? '#1d4ed8' : '#334155'
                }}
            >
                <span>🔖 필터 프리셋</span>
                {presets.length > 0 && (
                    <span style={{
                        background: '#dbeafe',
                        borderRadius: '10px',
                        padding: '1px 6px',
                        fontSize: '10px',
                        fontWeight: 700,
                        color: '#1e40af'
                    }}>
                        {presets.length}
                    </span>
                )}
            </button>

            {isOpen && (
                <div style={{
                    position: 'absolute',
                    top: '100%',
                    left: 0,
                    marginTop: '6px',
                    width: '260px',
                    backgroundColor: '#ffffff',
                    border: '1px solid #cbd5e1',
                    borderRadius: '10px',
                    boxShadow: '0 10px 25px -5px rgba(0, 0, 0, 0.2)',
                    zIndex: 1000,
                    overflow: 'hidden',
                    animation: 'fadeIn 0.15s ease-out'
                }}>
                    <div style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        padding: '10px 14px',
                        background: '#f8fafc',
                        borderBottom: '1px solid #e2e8f0',
                        fontSize: '12px',
                        fontWeight: 700,
                        color: '#334155'
                    }}>
                        <span>저장된 검색 필터</span>
                        <button
                            type="button"
                            onClick={() => setIsSaving(!isSaving)}
                            style={{
                                background: '#2563eb',
                                color: '#ffffff',
                                border: 'none',
                                borderRadius: '4px',
                                padding: '2px 8px',
                                fontSize: '11px',
                                cursor: 'pointer',
                                fontWeight: 600
                            }}
                        >
                            + 현재 조건 저장
                        </button>
                    </div>

                    {isSaving && (
                        <div style={{ padding: '10px 14px', background: '#eff6ff', borderBottom: '1px solid #bfdbfe' }}>
                            <input
                                type="text"
                                placeholder="프리셋 이름 입력 (예: 최근 7일 불량)"
                                value={presetName}
                                onChange={e => setPresetName(e.target.value)}
                                onKeyDown={e => e.key === 'Enter' && handleSavePreset()}
                                autoFocus
                                style={{
                                    width: '100%',
                                    padding: '6px 8px',
                                    borderRadius: '5px',
                                    border: '1px solid #93c5fd',
                                    fontSize: '12px',
                                    marginBottom: '6px'
                                }}
                            />
                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '4px' }}>
                                <button
                                    type="button"
                                    onClick={() => setIsSaving(false)}
                                    style={{
                                        background: 'transparent',
                                        border: '1px solid #cbd5e1',
                                        borderRadius: '4px',
                                        padding: '2px 8px',
                                        fontSize: '11px',
                                        cursor: 'pointer'
                                    }}
                                >
                                    취소
                                </button>
                                <button
                                    type="button"
                                    onClick={handleSavePreset}
                                    style={{
                                        background: '#2563eb',
                                        color: '#ffffff',
                                        border: 'none',
                                        borderRadius: '4px',
                                        padding: '2px 10px',
                                        fontSize: '11px',
                                        fontWeight: 600,
                                        cursor: 'pointer'
                                    }}
                                >
                                    저장
                                </button>
                            </div>
                        </div>
                    )}

                    <div style={{ maxHeight: '200px', overflowY: 'auto', padding: '6px' }}>
                        {presets.length === 0 ? (
                            <div style={{ padding: '20px', textAlign: 'center', color: '#94a3b8', fontSize: '12px' }}>
                                저장된 프리셋이 없습니다.
                            </div>
                        ) : (
                            presets.map(preset => (
                                <div
                                    key={preset.id}
                                    onClick={() => handleSelectPreset(preset)}
                                    style={{
                                        display: 'flex',
                                        alignItems: 'center',
                                        justifyContent: 'space-between',
                                        padding: '8px 10px',
                                        borderRadius: '6px',
                                        fontSize: '12px',
                                        cursor: 'pointer',
                                        transition: 'background 0.1s'
                                    }}
                                    onMouseEnter={e => e.currentTarget.style.backgroundColor = '#f1f5f9'}
                                    onMouseLeave={e => e.currentTarget.style.backgroundColor = 'transparent'}
                                >
                                    <div style={{ display: 'flex', flexDirection: 'column' }}>
                                        <span style={{ fontWeight: 600, color: '#1e293b' }}>{preset.name}</span>
                                        <span style={{ fontSize: '10px', color: '#94a3b8' }}>{preset.createdAt}</span>
                                    </div>
                                    <button
                                        type="button"
                                        onClick={(e) => handleDeletePreset(preset.id, e)}
                                        style={{
                                            background: 'transparent',
                                            border: 'none',
                                            color: '#94a3b8',
                                            cursor: 'pointer',
                                            padding: '2px 6px',
                                            fontSize: '12px'
                                        }}
                                        title="프리셋 삭제"
                                    >
                                        ✕
                                    </button>
                                </div>
                            ))
                        )}
                    </div>
                </div>
            )}
        </div>
    );
};

export default FilterPresetManager;
