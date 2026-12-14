/**
 * @fileoverview 구성품(자재) BOM 마스터 등록 및 수정 드로어
 * @description
 * - Props 계약: `{ material, onClose, user }`
 *   - `material`: 수정 대상 BOM 자재 객체 (신규 등록 시 null/undefined)
 *   - `onClose(saved)`: 드로어 닫기 콜백 (저장 완료 시 `true` 전달)
 *   - `user`: 현재 로그인 사용자 객체 (`usePermissions`로 `bomMaster` 편집 권한 판별)
 * - 부모 페이지와의 데이터 동기화 및 미저장 이탈 경고 흐름:
 *   - `material` prop 변경 시 `formData`를 동기화하며, `useNavigationGuard()`로 `bom_registration_drawer` 가드를 등록합니다.
 *   - 최초 진입 후 300ms 안정화 딜레이로 `baselineBomSnapshotRef`를 캡처하고, 사용자 입력(`isUserInteractedRef`) 이후 8개 핵심 필드의 변경 여부를 `isDirty`로 판정해 이탈 시 경고를 띄웁니다.
 *   - 저장 확정 시 `api.saveMasterMaterial(formData)` 호출 후 `onClose(true)`로 부모 목록을 갱신합니다.
 * - 스타일링: Tailwind CSS 미사용 (`index.css`의 `.drawer-overlay`, `.drawer`, `.card`, `.form-group` 및 인라인 `style` 전용)
 * @api
 * - `api.getActiveBomCategories()`: 활성 자재 대/중분류 카테고리 목록 조회
 * - `api.generateBomCode(selectedType)`: 대분류 기반 BOM 코드 자동 채번
 * - `api.checkBomCodeExists(bomCode)`: BOM 코드 중복 여부 확인
 * - `api.uploadMasterFile(file, 'BOM')`: 구성품 패키지 이미지 업로드
 * - `api.saveMasterMaterial(formData)`: 구성품 BOM 마스터 저장(생성/수정)
 * @related
 * - `BomMasterPage.jsx` (구성품 BOM 목록 및 드로어 호출)
 * - `context/NavigationGuardContext.jsx` (미저장 이탈 경고 가드)
 * - `ManufacturerSearchModal.jsx` (제조사 마스터 검색 모달)
 * - `components/SaveConfirmModal.jsx` (저장 확인 모달)
 */
import React, { useState, useEffect, useMemo, useRef } from 'react';
import { createPortal } from 'react-dom';
import { useNavigationGuard } from './context/NavigationGuardContext.jsx';
import * as api from './api';
import { toast } from 'react-toastify';
import ManufacturerSearchModal from './ManufacturerSearchModal';
import SaveConfirmModal from './components/SaveConfirmModal';
import { usePermissions } from './usePermissions';

const BomRegistrationDrawer = ({ material, onClose, user }) => {
    // 상태 관리
    const [formData, setFormData] = useState({
        bomCode: '',
        componentName: '',
        type: '',
        detailedType: '',
        detailedMaterial: '',
        manufacturerCode: '',
        specification: '',
        weight: '',
        thickness: '',
        coatingSpec: '',
        printingSpec: '',
        adhesiveSpec: '',
        postProcessingSpec: '',
        isMultiLayer: false,
        imagePath: '',
        layers: []
    });

    const [categories, setCategories] = useState([]);
    const [isSearchModalOpen, setIsSearchModalOpen] = useState(false);
    // 전역 내비게이션 가드 및 미저장 변경 감지용 기준 스냅샷/사용자 조작 플래그
    const { registerGuard, unregisterGuard, requestNavigation } = useNavigationGuard();
    const baselineBomSnapshotRef = useRef(null);
    const isUserInteractedRef = useRef(false);

    // 초기 진입 후 300ms 안정화 딜레이를 거쳐 비교 기준 스냅샷 캡처
    useEffect(() => {
        if (!baselineBomSnapshotRef.current && (material || formData.componentName)) {
            const timer = setTimeout(() => {
                if (!baselineBomSnapshotRef.current) {
                    try {
                        baselineBomSnapshotRef.current = {
                            bomCode: formData.bomCode || '',
                            componentName: formData.componentName || '',
                            type: formData.type || '',
                            detailedType: formData.detailedType || '',
                            detailedMaterial: formData.detailedMaterial || '',
                            specification: formData.specification || '',
                            weight: formData.weight || '',
                            manufacturerCode: formData.manufacturerCode || ''
                        };
                    } catch {
                        baselineBomSnapshotRef.current = null;
                    }
                }
            }, 300);
            return () => clearTimeout(timer);
        }
    }, [material, formData.componentName]);

    // 전역 내비게이션 가드 등록 (이탈 시 변경 필드 목록 계산 및 저장/폐기 핸들링)
    useEffect(() => {
        registerGuard({
            id: 'bom_registration_drawer',
            targetName: `구성품 BOM [${formData.componentName || formData.bomCode || '신규'}]`,
            isDirty: () => {
                // 1. 사용자 조작 이력 또는 기준 스냅샷 미존재 시 미변경 처리
                if (!isUserInteractedRef.current || !baselineBomSnapshotRef.current) {
                    return { isDirty: false, changedFields: [] };
                }

                // 2. 기준 스냅샷과 현재 폼 주요 필드 비교
                const base = baselineBomSnapshotRef.current;
                const cur = formData;
                const changedFields = [];

                if (base.componentName !== (cur.componentName || '')) changedFields.push('구성품명');
                if (base.bomCode !== (cur.bomCode || '')) changedFields.push('BOM 코드');
                if (base.type !== (cur.type || '')) changedFields.push('자재 대분류');
                if (base.detailedType !== (cur.detailedType || '')) changedFields.push('자재 중분류');
                if (base.detailedMaterial !== (cur.detailedMaterial || '')) changedFields.push('세부 재질');
                if (base.specification !== (cur.specification || '')) changedFields.push('규격');
                if (base.weight !== (cur.weight || '')) changedFields.push('중량');
                if (base.manufacturerCode !== (cur.manufacturerCode || '')) changedFields.push('제조사 코드');

                return {
                    isDirty: changedFields.length > 0,
                    changedFields
                };
            },
            onSave: async () => {
                // 3. 가드에서 저장 요청 시 필수값 검증 후 저장 확인 모달 오픈
                if (!formData.componentName || !formData.componentName.trim()) {
                    toast.warning("구성품명은 필수 항목입니다.");
                    return false;
                }
                setIsConfirmOpen(true);
                return false;
            },
            onDiscard: () => {
                isUserInteractedRef.current = false;
            },
            onClose: () => {
                if (onClose) onClose();
            }
        });

        return () => {
            unregisterGuard('bom_registration_drawer');
        };
    }, [formData, registerGuard, unregisterGuard, onClose]);

    /**
     * 미저장 이탈 가드를 경유한 드로어 닫기 요청 핸들러
     */
    const handleRequestClose = () => {
        requestNavigation(() => {
            if (onClose) onClose();
        });
    };
    const [bomCodeChecking, setBomCodeChecking] = useState(false);
    const [bomCodeAvailable, setBomCodeAvailable] = useState(null);
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [uploadingImage, setUploadingImage] = useState(false);
    const [previewModalOpen, setPreviewModalOpen] = useState(false);
    const { canEdit: canEditBom } = usePermissions(user);
    const canEdit = canEditBom('bomMaster');

    // 초기 데이터 로드 (수정 모드 및 카테고리 목록)
    useEffect(() => {
        fetchActiveCategories();
        if (material) {
            setFormData({
                id: material.id,
                bomCode: material.bomCode || '',
                componentName: material.componentName || '',
                type: material.type || '',
                detailedType: material.detailedType || '',
                detailedMaterial: material.detailedMaterial || '',
                manufacturer: material.manufacturer || '',
                manufacturerCode: material.manufacturerCode || '',
                specification: material.specification || '',
                weight: material.weight || '',
                thickness: material.thickness || '',
                coatingSpec: material.coatingSpec || '',
                printingSpec: material.printingSpec || '',
                adhesiveSpec: material.adhesiveSpec || '',
                postProcessingSpec: material.postProcessingSpec || '',
                isMultiLayer: material.isMultiLayer || false,
                imagePath: material.imagePath || '',
                layers: material.layers || [],
                createdAt: material.createdAt || '',
                updatedAt: material.updatedAt || ''
            });
            setBomCodeAvailable(true);
        }
    }, [material]);

    const fetchActiveCategories = async () => {
        try {
            const res = await api.getActiveBomCategories();
            const list = Array.isArray(res.data) ? res.data : (res.data?.data || []);
            setCategories(list);
        } catch (error) {
            if (!categories.length) {
                setCategories([]);
            }
        }
    };

    const handleAutoGenerateCode = async (selectedType = formData.type) => {
        try {
            const res = await api.generateBomCode(selectedType);
            const code = typeof res.data === 'string' ? res.data : (res.data?.data || '');
            if (code) {
                setFormData(prev => ({ ...prev, bomCode: code }));
                setBomCodeAvailable(true);
                toast.info(`BOM 코드가 자동 채번되었습니다: ${code}`);
            }
        } catch (err) {
            console.error("Auto generate BOM code error:", err);
        }
    };

    const selectedMainTypeSubCategories = useMemo(() => {
        if (!formData.type) return [];
        return categories.filter(c => c.mainType === formData.type).map(c => c.subType);
    }, [formData.type, categories]);

    const uniqueMainTypes = useMemo(() => {
        return [...new Set(categories.map(c => c.mainType))];
    }, [categories]);

    const totals = useMemo(() => {
        if (!formData.isMultiLayer || !formData.layers.length) {
            return { 
                weight: parseFloat(formData.weight) || 0, 
                thickness: parseFloat(formData.thickness) || 0 
            };
        }
        return formData.layers.reduce((acc, layer) => {
            acc.weight += parseFloat(layer.weight) || 0;
            acc.thickness += parseFloat(layer.thickness) || 0;
            return acc;
        }, { weight: 0, thickness: 0 });
    }, [formData.isMultiLayer, formData.layers, formData.weight, formData.thickness]);

    useEffect(() => {
        if (formData.isMultiLayer) {
            setFormData(prev => ({
                ...prev,
                weight: totals.weight,
                thickness: totals.thickness
            }));
        }
    }, [totals.weight, totals.thickness, formData.isMultiLayer]);

    const handleCheckBomCode = async () => {
        if (!formData.bomCode) return;
        setBomCodeChecking(true);
        try {
            const res = await api.checkBomCodeExists(formData.bomCode);
            setBomCodeAvailable(!res.data);
            if (res.data) toast.warn("이미 존재하는 BOM 코드입니다.");
            else toast.info("사용 가능한 BOM 코드입니다.");
        } catch (error) {
            toast.error("중복 체크 실패");
        } finally {
            setBomCodeChecking(false);
        }
    };

    const addLayer = () => {
        setFormData(prev => ({
            ...prev,
            layers: [...prev.layers, { materialName: '', weight: '', thickness: '' }]
        }));
    };

    const removeLayer = (idx) => {
        setFormData(prev => ({
            ...prev,
            layers: prev.layers.filter((_, i) => i !== idx)
        }));
    };

    const updateLayer = (idx, field, value) => {
        const newLayers = [...formData.layers];
        newLayers[idx] = { ...newLayers[idx], [field]: value };
        setFormData(prev => ({ ...prev, layers: newLayers }));
    };

    const handleManufacturerSelect = (m) => {
        setFormData(prev => ({
            ...prev,
            manufacturer: m.name,
            manufacturerCode: m.manufacturerCode || m.identificationCode || ''
        }));
    };

    /**
     * 구성품 패키지 이미지 업로드 핸들러
     */
    const handleImageUpload = async (e) => {
        // 1. 선택된 파일 존재 여부 확인
        const file = e.target.files?.[0];
        if (!file) return;

        // 2. 이미지 MIME 타입 및 최대 용량(10MB) 검증
        if (!file.type.startsWith('image/')) {
            return toast.error("이미지 파일만 업로드 가능합니다 (JPG, PNG, GIF, WEBP 등).");
        }

        if (file.size > 10 * 1024 * 1024) {
            return toast.error("파일 크기는 최대 10MB까지 가능합니다.");
        }

        // 3. 업로드 진행 상태 잠금 후 마스터 이미지 업로드 API 호출
        setUploadingImage(true);
        try {
            const res = await api.uploadMasterFile(file, 'BOM');
            const imageUrl = typeof res.data === 'string' ? res.data : (res.data?.url || res.data?.data || '');
            // 4. 반환 URL을 formData.imagePath에 반영
            if (imageUrl) {
                setFormData(prev => ({ ...prev, imagePath: imageUrl }));
                toast.success("패키지 사진이 성공적으로 업로드되었습니다.");
            }
        } catch (err) {
            console.error("Image upload failed:", err);
            toast.error("사진 업로드 중 오류가 발생했습니다.");
        } finally {
            // 5. 업로드 잠금 해제 및 input value 초기화
            setUploadingImage(false);
            e.target.value = '';
        }
    };

    const handleRemoveImage = () => {
        setFormData(prev => ({ ...prev, imagePath: '' }));
        toast.info("패키지 사진이 삭제되었습니다.");
    };

    /**
     * 폼 제출 시 다층 구조/중량/BOM 코드 중복 여부 사전 검증 후 저장 확인 모달 오픈
     */
    const handleSubmit = (e) => {
        // 1. 기본 submit 동작 차단
        if (e) e.preventDefault();
        // 2. 다층 구조 선택 시 레이어 최소 1개 이상 검증
        if (formData.isMultiLayer && formData.layers.length === 0) {
            return toast.error("다층 구조 선택 시 최소 1개 이상의 레이어를 입력해야 합니다.");
        }
        // 3. 중량 양수 입력 검증
        if (!formData.weight || formData.weight <= 0) {
            return toast.error("중량 정보를 입력해주세요.");
        }
        // 4. BOM 코드 중복 체크 실패 상태 차단
        if (bomCodeAvailable === false) {
            return toast.error("BOM 코드 중복 확인이 필요합니다.");
        }
        // 5. 저장 최종 확인 모달 표시
        setIsConfirmOpen(true);
    };

    /**
     * 저장 확인 모달 승인 시 구성품 BOM 마스터 저장 API 호출
     */
    const handleConfirmSave = async () => {
        // 1. 확인 모달 닫기
        setIsConfirmOpen(false);
        try {
            // 2. 마스터 저장 API 호출 및 완료 알림
            await api.saveMasterMaterial(formData);
            toast.success("저장되었습니다.");
            // 3. 저장 성공 플래그(true)와 함께 드로어 닫기
            onClose(true);
        } catch (error) {
            toast.error(error.response?.data?.message || "저장 실패");
        }
    };

    const isAluminum = (name) => name && (name.includes('알루미늄') || name.toUpperCase().includes('AL'));

    return createPortal(
        <div className="drawer-overlay" style={{ zIndex: 5000 }}>
            <div className="drawer" onClick={e => e.stopPropagation()} style={{ width: '100%', height: '100%', maxWidth: 'none', maxHeight: '100%' }}>
                {/* 1. Fixed Header Area */}
                <div className="drawer-header" style={{ padding: '12px 24px', minHeight: '52px', flexShrink: 0 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '15px' }}>
                        <h2>{material ? '📦 구성품 수정' : '🆕 신규 구성품 등록'}</h2>
                    </div>
                    <button type="button" onClick={handleRequestClose} className="secondary close-button">
                        <span className="icon">×</span> 닫기
                    </button>
                </div>

                {/* 2. Scrollable Body Area */}
                <div className="drawer-body">
                    <form id="bom-registration-form" onSubmit={handleSubmit} className="drawer-body-form" onChange={() => { isUserInteractedRef.current = true; }} onInput={() => { isUserInteractedRef.current = true; }}>
                        {/* 섹션 1: 기본 정보 */}
                        <div className="card">
                            <h3>
                                <span style={{ color: '#4a90e2' }}>📌</span> 기본 정보
                            </h3>
                            <div className="form-group">
                                <label>BOM 코드 (필수)</label>
                                <div style={{ display: 'flex', gap: '10px' }}>
                                    <input 
                                        value={formData.bomCode} 
                                        onChange={e => {
                                            setFormData({...formData, bomCode: e.target.value});
                                            setBomCodeAvailable(null);
                                        }} 
                                        placeholder="예: MAT-CNT-0001" 
                                        required 
                                        disabled={!!material}
                                        style={{ flex: 1 }} 
                                    />
                                    {!material && (
                                        <>
                                            <button 
                                                type="button" 
                                                onClick={() => handleAutoGenerateCode(formData.type)} 
                                                className="secondary" 
                                                style={{ padding: '0 12px', fontSize: '13px', background: '#eff6ff', color: '#2563eb', border: '1px solid #bfdbfe' }}
                                                title="선택된 유형에 맞게 코드를 자동 채번합니다"
                                            >
                                                ⚡ 자동 채번
                                            </button>
                                            <button type="button" onClick={handleCheckBomCode} disabled={bomCodeChecking || !formData.bomCode} className="secondary" style={{ padding: '0 12px', fontSize: '13px' }}>
                                                {bomCodeChecking ? '...' : '중복 확인'}
                                            </button>
                                        </>
                                    )}
                                </div>
                            </div>

                            <div className="form-group">
                                <label>구성품명 (필수)</label>
                                <input 
                                    value={formData.componentName} 
                                    onChange={e => setFormData({...formData, componentName: e.target.value})} 
                                    placeholder="예: 500ml 신규 투명 PET병" 
                                    required 
                                />
                            </div>

                            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
                                <div className="form-group">
                                    <label>유형 (필수)</label>
                                    <select 
                                        value={formData.type} 
                                        onChange={e => {
                                            const newType = e.target.value;
                                            setFormData(prev => ({ ...prev, type: newType, detailedType: '' }));
                                            if (!material && (!formData.bomCode || formData.bomCode.startsWith('MAT-'))) {
                                                handleAutoGenerateCode(newType);
                                            }
                                        }} 
                                        required
                                    >
                                        <option value="">선택하세요</option>
                                        {uniqueMainTypes.map(t => <option key={t} value={t}>{t}</option>)}
                                    </select>
                                </div>
                                <div className="form-group">
                                    <label>세부 유형 (필수)</label>
                                    <select 
                                        value={formData.detailedType} 
                                        onChange={e => setFormData({...formData, detailedType: e.target.value})} 
                                        required
                                        disabled={!formData.type}
                                    >
                                        <option value="">전체</option>
                                        {selectedMainTypeSubCategories.map(st => <option key={st} value={st}>{st}</option>)}
                                    </select>
                                </div>
                            </div>
                            <div className="form-group">
                                <label>구성품 규격 (필수)</label>
                                <input 
                                    value={formData.specification || ''} 
                                    onChange={e => setFormData({...formData, specification: e.target.value})} 
                                    placeholder="예: 50 * 50 * 150 (mm)" 
                                    required 
                                />
                            </div>
                        </div>

                        {/* 섹션 2: 상세 재질 정보 */}
                        <div className="card" style={{ borderLeft: '5px solid #38b2ac' }}>
                            <h3>
                                <span style={{ color: '#38b2ac' }}>🧪</span> 상세 재질 정보
                            </h3>
                            
                            <div className="form-group" style={{ padding: '20px', background: '#f8fafc', borderRadius: '12px', border: '1px solid #e2e8f0', marginBottom: '25px' }}>
                                <label style={{ display: 'flex', alignItems: 'center', gap: '12px', cursor: 'pointer', margin: 0 }}>
                                    <input 
                                        type="checkbox" 
                                        checked={formData.isMultiLayer} 
                                        onChange={e => setFormData({...formData, isMultiLayer: e.target.checked})} 
                                        style={{ width: '20px', height: '20px' }}
                                    />
                                    <span style={{ fontWeight: '800', fontSize: '15px', color: '#2d3748' }}>다층 구조(Multi-layer)로 정보 입력</span>
                                </label>
                                <p style={{ margin: '8px 0 0 32px', fontSize: '13px', color: '#64748b' }}>체크 시 각 레이어별 중량/두께를 입력하며, 합계는 자동 계산됩니다.</p>
                            </div>

                            {formData.isMultiLayer ? (
                                <div style={{ marginTop: '15px' }}>
                                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '15px' }}>
                                        <label style={{ margin: 0, fontWeight: 'bold', color: '#4a5568' }}>📏 레이어 구성 내역</label>
                                        <button type="button" onClick={addLayer} className="secondary" style={{ padding: '4px 12px', fontSize: '12px' }}>+ 레이어 추가</button>
                                    </div>
                                    <div style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', overflow: 'hidden', boxShadow: '0 2px 8px rgba(0,0,0,0.02)' }}>
                                        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
                                            <thead>
                                                <tr style={{ background: '#f1f5f9', borderBottom: '2px solid #38b2ac' }}>
                                                    <th style={{ padding: '12px', textAlign: 'left', color: '#475569' }}>순번</th>
                                                    <th style={{ padding: '12px', textAlign: 'left', color: '#475569' }}>재질명</th>
                                                    <th style={{ padding: '12px', textAlign: 'right', color: '#475569' }}>중량(g)</th>
                                                    <th style={{ padding: '12px', textAlign: 'right', color: '#475569' }}>두께(um)</th>
                                                    <th style={{ padding: '12px' }}></th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                {formData.layers.map((layer, idx) => (
                                                    <tr key={idx} style={{ 
                                                        borderBottom: '1px solid #edf2f7',
                                                        backgroundColor: isAluminum(layer.materialName) ? '#fffaf0' : 'transparent'
                                                    }}>
                                                        <td style={{ padding: '10px', width: '40px', color: '#94a3b8' }}>{idx + 1}</td>
                                                        <td style={{ padding: '10px' }}>
                                                            <input 
                                                                value={layer.materialName} 
                                                                onChange={e => updateLayer(idx, 'materialName', e.target.value)} 
                                                                placeholder="예: 알루미늄" 
                                                                style={{ width: '100%', border: isAluminum(layer.materialName) ? '1px solid #ed8936' : '1px solid #cbd5e0' }} 
                                                                required
                                                            />
                                                        </td>
                                                        <td style={{ padding: '10px', width: '100px' }}>
                                                            <input type="number" step="0.01" value={layer.weight} onChange={e => updateLayer(idx, 'weight', e.target.value)} style={{ width: '100%', textAlign: 'right' }} required />
                                                        </td>
                                                        <td style={{ padding: '10px', width: '100px' }}>
                                                            <input type="number" step="1" value={layer.thickness} onChange={e => updateLayer(idx, 'thickness', e.target.value)} style={{ width: '100%', textAlign: 'right', fontWeight: isAluminum(layer.materialName) ? 'bold' : 'normal' }} required />
                                                        </td>
                                                        <td style={{ padding: '10px', width: '40px', textAlign: 'center' }}>
                                                            <button type="button" onClick={() => removeLayer(idx)} style={{ color: '#e53e3e', background: 'none', border: 'none', fontSize: '20px', cursor: 'pointer' }}>&times;</button>
                                                        </td>
                                                    </tr>
                                                ))}
                                            </tbody>
                                            <tfoot>
                                                <tr style={{ background: '#f8fafc', fontWeight: 'bold' }}>
                                                    <td colSpan="2" style={{ padding: '12px', textAlign: 'right' }}>합계:</td>
                                                    <td style={{ padding: '12px', textAlign: 'right', color: '#2b6cb0' }}>{totals.weight.toFixed(2)}g</td>
                                                    <td style={{ padding: '12px', textAlign: 'right', color: '#2b6cb0' }}>{Math.round(totals.thickness)}um</td>
                                                    <td></td>
                                                </tr>
                                            </tfoot>
                                        </table>
                                    </div>
                                </div>
                            ) : (
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '25px', marginTop: '20px' }}>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontSize: '13px', color: '#64748b' }}>중량(g) (필수)</label>
                                        <div className="input-group">
                                            <input 
                                                type="number" 
                                                value={formData.weight} 
                                                onChange={e => setFormData({...formData, weight: e.target.value})} 
                                                step="0.01" 
                                                required 
                                            />
                                            <div className="input-group-addon">g</div>
                                        </div>
                                    </div>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontSize: '13px', color: '#64748b' }}>두께(um) (선택)</label>
                                        <div className="input-group">
                                            <input 
                                                type="number" 
                                                value={formData.thickness} 
                                                onChange={e => setFormData({...formData, thickness: e.target.value})} 
                                                step="0.1" 
                                            />
                                            <div className="input-group-addon">um</div>
                                        </div>
                                    </div>
                                </div>
                            )}
                        </div>

                        {/* 섹션 2-1: 포장재 가공 세부 사양 (코팅, 인쇄, 접착제, 후가공) */}
                        <div className="card" style={{ borderLeft: '5px solid #2563eb' }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px' }}>
                                <h3 style={{ margin: 0, fontSize: '16px', fontWeight: '800', color: '#1e293b' }}>
                                    <span style={{ color: '#2563eb' }}>🎨</span> 포장재 가공 세부 사양 (공정/품질 기준)
                                </h3>
                                <span style={{ fontSize: '11px', color: '#64748b', fontWeight: '600' }}>
                                    * 코팅, 인쇄, 접착제 등의 상세 스펙 기재
                                </span>
                            </div>

                            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px', marginBottom: '16px' }}>
                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#334155' }}>
                                        🖌️ 코팅 사양
                                    </label>
                                    <input 
                                        type="text" 
                                        value={formData.coatingSpec || ''} 
                                        onChange={e => setFormData({...formData, coatingSpec: e.target.value})} 
                                        placeholder="예: 전면 UV 무광 코팅, 수성 바니시, 하드코팅" 
                                        style={{ width: '100%', padding: '9px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    />
                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '4px' }}>
                                        추천: UV 무광 / UV 유광 / 수성 바니시 / 라미네이팅 / 무코팅
                                    </div>
                                </div>

                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#334155' }}>
                                        🖨️ 인쇄 사양
                                    </label>
                                    <input 
                                        type="text" 
                                        value={formData.printingSpec || ''} 
                                        onChange={e => setFormData({...formData, printingSpec: e.target.value})} 
                                        placeholder="예: 옵셋 4도+별색 1도, 실크스크린 1도, 금박" 
                                        style={{ width: '100%', padding: '9px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    />
                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '4px' }}>
                                        추천: 옵셋 4도 / 실크스크린 / 핫스탬핑(금/은박) / 그라비아
                                    </div>
                                </div>
                            </div>

                            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#334155' }}>
                                        🧴 접착제 사양
                                    </label>
                                    <input 
                                        type="text" 
                                        value={formData.adhesiveSpec || ''} 
                                        onChange={e => setFormData({...formData, adhesiveSpec: e.target.value})} 
                                        placeholder="예: 친환경 수성 접착제, 핫멜트(EVA계), 아크릴계" 
                                        style={{ width: '100%', padding: '9px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    />
                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '4px' }}>
                                        추천: 친환경 수성 / 핫멜트 / 아크릴 에멀전 / 무용제형
                                    </div>
                                </div>

                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#334155' }}>
                                        ✨ 후가공 및 특이 사양
                                    </label>
                                    <input 
                                        type="text" 
                                        value={formData.postProcessingSpec || ''} 
                                        onChange={e => setFormData({...formData, postProcessingSpec: e.target.value})} 
                                        placeholder="예: 전면 형압(엠보싱), 에칭 가공, 샌딩, 윈도우 타공" 
                                        style={{ width: '100%', padding: '9px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    />
                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '4px' }}>
                                        추천: 형압/엠보싱 / 디보싱 / 에칭 / 타공 / 톰슨가공
                                    </div>
                                </div>
                            </div>
                        </div>

                        {/* 섹션 3: 제조사 정보 */}
                        <div className="card" style={{ borderLeft: '5px solid #9b59b6' }}>
                            <h3>
                                <span style={{ color: '#9b59b6' }}>🏢</span> 제조사 정보
                            </h3>
                            <div style={{ display: 'grid', gridTemplateColumns: '1fr 2fr', gap: '20px' }}>
                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label>제조사 선택</label>
                                    <div style={{ display: 'flex', gap: '10px' }}>
                                        <input value={formData.manufacturer || ''} readOnly placeholder="검색을 이용하세요" style={{ flex: 1, backgroundColor: '#f8fafc' }} />
                                        <button type="button" onClick={() => setIsSearchModalOpen(true)} className="secondary" style={{ padding: '0 15px' }}>검색</button>
                                    </div>
                                </div>
                                <div className="form-group" style={{ marginBottom: 0 }}>
                                    <label>제조사 코드</label>
                                    <input value={formData.manufacturerCode || ''} readOnly style={{ backgroundColor: '#f8fafc' }} />
                                </div>
                            </div>
                        </div>

                        {/* 섹션 4: 패키지 실물 사진 */}
                        <div className="card" style={{ borderLeft: '5px solid #0284c7' }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                                <h3 style={{ margin: 0 }}>
                                    <span style={{ color: '#0284c7' }}>📸</span> 패키지 실물 사진
                                </h3>
                                {formData.imagePath && (
                                    <span style={{ fontSize: '12px', color: '#16a34a', fontWeight: 600 }}>
                                        ✓ 사진 등록 완료
                                    </span>
                                )}
                            </div>

                            <div style={{ display: 'flex', gap: '20px', alignItems: 'flex-start' }}>
                                {/* 썸네일 미리보기 영역 */}
                                <div style={{
                                    width: '120px',
                                    height: '120px',
                                    borderRadius: '10px',
                                    border: '2px dashed #cbd5e1',
                                    background: '#f8fafc',
                                    display: 'flex',
                                    flexDirection: 'column',
                                    alignItems: 'center',
                                    justifyContent: 'center',
                                    overflow: 'hidden',
                                    position: 'relative',
                                    cursor: formData.imagePath ? 'pointer' : 'default',
                                    flexShrink: 0
                                }}
                                onClick={() => formData.imagePath && setPreviewModalOpen(true)}
                                title={formData.imagePath ? '클릭 시 확대 미리보기' : ''}
                                >
                                    {formData.imagePath ? (
                                        <>
                                            <img 
                                                src={formData.imagePath} 
                                                alt="패키지 실물 사진" 
                                                style={{ width: '100%', height: '100%', objectFit: 'contain', background: '#fff' }} 
                                            />
                                            <div style={{
                                                position: 'absolute',
                                                bottom: 0,
                                                left: 0,
                                                right: 0,
                                                background: 'rgba(0,0,0,0.6)',
                                                color: '#fff',
                                                fontSize: '10px',
                                                textAlign: 'center',
                                                padding: '2px 0'
                                            }}>
                                                🔍 클릭 시 확대
                                            </div>
                                        </>
                                    ) : (
                                        <div style={{ textAlign: 'center', color: '#94a3b8', padding: '10px' }}>
                                            <div style={{ fontSize: '24px', marginBottom: '4px' }}>📦</div>
                                            <div style={{ fontSize: '11px' }}>사진 미등록</div>
                                        </div>
                                    )}
                                </div>

                                {/* 업로드 및 삭제 액션 영역 */}
                                <div style={{ flex: 1 }}>
                                    <div style={{ fontSize: '13px', color: '#475569', marginBottom: '10px', lineHeight: '1.5' }}>
                                        부자재의 외관, 형태, 인쇄 상태를 확인할 수 있는 실물 사진을 등록하세요.<br />
                                        <span style={{ fontSize: '12px', color: '#64748b' }}>
                                            • 지원 형식: JPG, PNG, GIF, WEBP (최대 10MB)
                                        </span>
                                    </div>

                                    <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
                                        <label style={{
                                            display: 'inline-flex',
                                            alignItems: 'center',
                                            gap: '6px',
                                            padding: '8px 16px',
                                            background: '#0284c7',
                                            color: '#fff',
                                            borderRadius: '6px',
                                            fontSize: '13px',
                                            fontWeight: 500,
                                            cursor: canEdit && !uploadingImage ? 'pointer' : 'not-allowed',
                                            opacity: canEdit && !uploadingImage ? 1 : 0.6
                                        }}>
                                            <span>📷</span> {uploadingImage ? '업로드 중...' : (formData.imagePath ? '사진 변경하기' : '사진 파일 등록')}
                                            <input 
                                                type="file" 
                                                accept="image/*" 
                                                onChange={handleImageUpload} 
                                                disabled={!canEdit || uploadingImage} 
                                                style={{ display: 'none' }} 
                                            />
                                        </label>

                                        {formData.imagePath && (
                                            <>
                                                <button
                                                    type="button"
                                                    onClick={() => setPreviewModalOpen(true)}
                                                    className="secondary"
                                                    style={{ padding: '8px 14px', fontSize: '13px', display: 'flex', alignItems: 'center', gap: '4px' }}
                                                >
                                                    🔍 확대 보기
                                                </button>
                                                {canEdit && (
                                                    <button
                                                        type="button"
                                                        onClick={handleRemoveImage}
                                                        className="secondary"
                                                        style={{ padding: '8px 14px', fontSize: '13px', color: '#ef4444', borderColor: '#fca5a5' }}
                                                    >
                                                        🗑️ 사진 삭제
                                                    </button>
                                                )}
                                            </>
                                        )}
                                    </div>
                                </div>
                            </div>
                        </div>

                    </form>
                </div>

                {/* 3. Footer Area */}
                <div className="drawer-footer">
                    <div className="footer-left">
                        <span>📅 등록일: <strong>{formData.createdAt ? formData.createdAt.substring(0, 16).replace('T', ' ') : '-'}</strong></span>
                        <span>🔄 마지막 수정: <strong>{formData.updatedAt ? formData.updatedAt.substring(0, 16).replace('T', ' ') : '-'}</strong></span>
                    </div>
                    <div className="footer-actions">
                        <button type="button" className="secondary" onClick={onClose} style={{ minWidth: '80px' }}>
                            닫기
                        </button>
                        <button 
                            type="submit" 
                            form="bom-registration-form" 
                            className="primary" 
                            style={{ 
                                minWidth: '120px', 
                                background: '#003366', 
                                color: '#fff', 
                                border: 'none', 
                                borderRadius: '4px', 
                                fontWeight: 'bold', 
                                padding: '10px 20px',
                                opacity: canEdit ? 1 : 0.5,
                                cursor: canEdit ? 'pointer' : 'not-allowed'
                            }} 
                            disabled={!canEdit}
                        >
                            {canEdit ? (material ? '💾 변경 사항 저장' : '💾 신규 등록하기') : '🚫 수정 권한 없음'}
                        </button>
                    </div>
                </div>
            </div>

            {/* Modals and Confirmations */}
            {isSearchModalOpen && (
                <ManufacturerSearchModal 
                    onClose={() => setIsSearchModalOpen(false)} 
                    onSelect={handleManufacturerSelect} 
                />
            )}

            <SaveConfirmModal
                isOpen={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                onConfirm={handleConfirmSave}
            />

            {/* Photo Preview Lightbox Modal */}
            {previewModalOpen && formData.imagePath && (
                <div 
                    style={{
                        position: 'fixed',
                        top: 0,
                        left: 0,
                        right: 0,
                        bottom: 0,
                        backgroundColor: 'rgba(0, 0, 0, 0.8)',
                        zIndex: 99999,
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        justifyContent: 'center',
                        padding: '20px'
                    }}
                    onClick={() => setPreviewModalOpen(false)}
                >
                    <div 
                        style={{
                            maxWidth: '90vw',
                            maxHeight: '85vh',
                            background: '#fff',
                            borderRadius: '12px',
                            overflow: 'hidden',
                            boxShadow: '0 20px 25px -5px rgba(0, 0, 0, 0.5)',
                            display: 'flex',
                            flexDirection: 'column'
                        }}
                        onClick={e => e.stopPropagation()}
                    >
                        <div style={{
                            padding: '12px 18px',
                            background: '#0f172a',
                            color: '#fff',
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center'
                        }}>
                            <span style={{ fontWeight: 600, fontSize: '15px' }}>
                                📸 {formData.componentName || formData.bomCode || '패키지 사진 미리보기'}
                            </span>
                            <button 
                                onClick={() => setPreviewModalOpen(false)}
                                style={{
                                    background: 'none',
                                    border: 'none',
                                    color: '#fff',
                                    fontSize: '20px',
                                    cursor: 'pointer',
                                    padding: '0 4px'
                                }}
                            >
                                ✕
                            </button>
                        </div>
                        <div style={{ padding: '16px', display: 'flex', justifyContent: 'center', alignItems: 'center', background: '#f1f5f9' }}>
                            <img 
                                src={formData.imagePath} 
                                alt={formData.componentName} 
                                style={{
                                    maxWidth: '80vw',
                                    maxHeight: '70vh',
                                    objectFit: 'contain',
                                    borderRadius: '6px'
                                }} 
                            />
                        </div>
                    </div>
                </div>
            )}
        </div>,
        document.body
    );
};

export default BomRegistrationDrawer;
