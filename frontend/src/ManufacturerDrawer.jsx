/**
 * @fileoverview 제조사(협력사) 마스터 정보 등록/수정 및 증빙 서류 관리 드로어
 * @description
 * - Props 계약: `{ manufacturer, onClose, canEdit }`
 *   - `manufacturer`: 수정 대상 제조사 객체 (신규 등록 시 null/undefined)
 *   - `onClose(saved)`: 드로어 닫기 콜백 (저장 성공 시 `true` 전달)
 *   - `canEdit`: 편집 권한 여부 (`false`일 경우 모든 입력·업로드·저장 비활성화)
 * - 부모 페이지와의 데이터 동기화 및 미저장 이탈 경고 흐름:
 *   - `manufacturer` prop 변경 시 `formData`를 동기화하며, 저장 확정 시에만 `onClose(true)`를 호출해 부모 목록을 재조회합니다.
 *   - 저장 버튼 클릭 시 즉시 API를 호출하지 않고 `SaveConfirmModal`을 통해 최종 확인을 거칩니다 (별도 미저장 이탈 경고 모달은 미사용).
 * - 스타일링: Tailwind CSS 미사용 (`index.css`의 `.drawer-overlay`, `.drawer`, `.card`, `.form-group` 및 인라인 `style` 전용)
 * @api
 * - `getManufacturerCategories()`: 제조사 구분 카테고리 목록 조회
 * - `uploadFile(file)`: 증빙 서류 파일 업로드
 * - `createManufacturer(formData)`: 신규 제조사 등록
 * - `updateManufacturer(id, formData)`: 기존 제조사 정보 수정
 * - `getFileUrl(filePath)`: 업로드된 서류 이미지/PDF 미리보기 URL 생성
 * @related
 * - `ManufacturerManagementPage.jsx` (제조사 목록 및 드로어 호출)
 * - `components/SaveConfirmModal.jsx` (저장 최종 확인 모달)
 * - `components/common/CommonFilePreviewModal.jsx` (증빙 서류 이미지/PDF 미리보기 모달)
 */
import React, { useState, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { createManufacturer, updateManufacturer, uploadFile, getManufacturerCategories, getFileUrl } from './api';
import SaveConfirmModal from './components/SaveConfirmModal';
import { toast } from 'react-toastify';
import CommonFilePreviewModal from './components/common/CommonFilePreviewModal';

/**
 * 제조사 정보 편집/등록 드로어
 * [디자인 고도화] 750px 너비의 중앙 집중형 레이아웃과 세분화된 카드 섹션을 적용했습니다.
 * [UX 개선] 파일 업로드 시 카테고리별 시각적 그룹화 및 프리미엄 버튼 스타일을 적용했습니다.
 */
const ManufacturerDrawer = ({ manufacturer, onClose, canEdit }) => {
// 폼 입력 상태 및 확인/미리보기 모달 상태
    const [formData, setFormData] = useState({
        name: '',
        contactPerson: '',
        department: '',
        position: '',
        phoneNumber: '',
        email: '',
        manufacturerCode: '',
        identificationCode: '',
        category: '',
        files: [] 
    });
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [previewModalFile, setPreviewModalFile] = useState(null);

    // 제조사 증빙 서류 고정 카테고리 정의 및 서버 동적 구분 목록 상태
    const categories = [
        { key: 'BIZ_REG', label: '사업자 등록증 (최대 10MB)' },
        { key: 'BIZ_LICENSE', label: '영업등록증 (최대 10MB)' },
        { key: 'INSURANCE', label: '보험증권 (최대 10MB)' },
        { key: 'FACTORY_REG', label: '공장등록증 (최대 10MB)' },
        { key: 'OTHER', label: '기타 인증 서류' }
    ];
    const [manufacturerCategories, setManufacturerCategories] = useState([]);

    // 마운트 시 제조사 구분 마스터 목록 로드 (실패 시 기본 카테고리 폴백)
    useEffect(() => {
        getManufacturerCategories().then(data => {
            setManufacturerCategories(data.map(c => c.name));
        }).catch(() => {
            setManufacturerCategories(['화장품', '공산품', '부자재(용기)', '사료', '동물용 의약외품']);
        });
    }, []);

    // 수정 대상 manufacturer prop 변경 시 폼 상태 동기화
    useEffect(() => {
        if (manufacturer) {
            setFormData({
                ...manufacturer,
                files: manufacturer.files || []
            });
        }
    }, [manufacturer]);

    /**
     * 일반 입력 필드 변경 핸들러
     */
    const handleChange = (e) => {
        const { name, value } = e.target;
        setFormData(prev => ({ ...prev, [name]: value }));
    };

    /**
     * 카테고리별 증빙 서류 다중 업로드 핸들러
     */
    const handleFileUpload = async (e, category) => {
        // 1. 선택된 파일 목록 추출 및 빈 선택 조기 반환
        const files = Array.from(e.target.files);
        if (files.length === 0) return;

        // 2. 개별 파일 용량(최대 10MB) 사전 검증
        const MAX_SIZE = 10 * 1024 * 1024;
        for (const file of files) {
            if (file.size > MAX_SIZE) {
                toast.warn(`파일 용량이 너무 큽니다. (최대 10MB)`);
                e.target.value = '';
                return;
            }
        }

        try {
            // 3. 순차 업로드 수행 및 카테고리 메타데이터 포함하여 formData.files에 추가
            for (const file of files) {
                const res = await uploadFile(file);
                const newFile = {
                    filePath: res.data,
                    fileName: file.name,
                    category: category
                };
                setFormData(prev => ({
                    ...prev,
                    files: [...prev.files, newFile]
                }));
            }
            // 4. 성공 토스트 표시 및 input value 초기화
            toast.success("파일이 성공적으로 업로드되었습니다.");
            e.target.value = ''; 
        } catch (error) {
            toast.error("파일 업로드 중 오류가 발생했습니다.");
        }
    };

    /**
     * 첨부 파일 목록에서 특정 인덱스 항목 제거
     */
    const removeFile = (index) => {
        setFormData(prev => ({
            ...prev,
            files: prev.files.filter((_, i) => i !== index)
        }));
    };

    /**
     * 폼 제출 시 저장 확인 모달 오픈
     */
    const handleSubmit = (e) => {
        if (e) e.preventDefault();
        setIsConfirmOpen(true);
    };

    /**
     * 저장 확인 모달 승인 시 등록/수정 API 호출
     */
    const handleConfirmSave = async () => {
        // 1. 확인 모달 닫기
        setIsConfirmOpen(false);
        try {
            // 2. 기존 제조사 여부(manufacturer)에 따라 수정 또는 신규 생성 API 분기 호출
            if (manufacturer) {
                await updateManufacturer(manufacturer.id, formData);
                toast.success("제조사 정보가 수정되었습니다.");
            } else {
                await createManufacturer(formData);
                toast.success("새 제조사가 성공적으로 등록되었습니다.");
            }
            // 3. 저장 성공 플래그(true)를 전달하며 드로어 닫기
            onClose(true);
        } catch (error) {
            toast.error("저장 중 오류가 발생했습니다.");
        }
    };

// getFileUrl imported from ./api

    return createPortal(
        <div className="drawer-overlay" style={{ zIndex: 5000 }}>
            <div className="drawer" onClick={(e) => e.stopPropagation()} style={{ width: '100%', height: '100%', maxWidth: 'none', maxHeight: '100%', borderRadius: '12px', overflow: 'hidden' }}>
                <div className="drawer-header" style={{ padding: '12px 24px', minHeight: '52px', flexShrink: 0 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                        <span style={{ fontSize: '28px' }}>🏢</span>
                        <h2 style={{ fontSize: '22px', fontWeight: '800', margin: 0 }}>
                            {manufacturer ? '제조사 마스터 상세 정보' : '신규 제조사 마스터 등록'}
                        </h2>
                    </div>
                    <button onClick={onClose} className="secondary" style={{ borderRadius: '50%', width: '36px', height: '36px', padding: 0, border: 'none', background: '#f1f5f9' }}>✕</button>
                </div>

                <div className="drawer-body" style={{ padding: '40px', background: '#f8fafc' }}>
                    <form id="manufacturer-form" onSubmit={handleSubmit} className="drawer-body-form">
                        
                        <div className="card" style={{ padding: '30px', borderRadius: '20px', marginBottom: '30px', border: '1px solid #e2e8f0' }}>
                            <h3 style={{ fontSize: '17px', fontWeight: '800', marginBottom: '25px', color: 'var(--primary-color)' }}>
                                📌 기업 기본 정보
                            </h3>
                            
                            <div className="responsive-filter-grid" style={{ marginBottom: '25px' }}>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>제조사명 *</label>
                                    <input name="name" value={formData.name || ''} onChange={handleChange} required disabled={!canEdit} placeholder="공식 기업명을 입력하세요." style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>제조사 구분</label>
                                    <select name="category" value={formData.category || ''} onChange={handleChange} required disabled={!canEdit} style={{ padding: '12px', borderRadius: '10px', border: '1px solid #ced4da', width: '100%' }}>
                                        <option value="">구분 선택</option>
                                        {manufacturerCategories.map(c => (
                                            <option key={c} value={c}>{c}</option>
                                        ))}
                                    </select>
                                </div>
                            </div>

                            <div className="responsive-filter-grid">
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>업체 고유 코드</label>
                                    <input name="manufacturerCode" value={formData.manufacturerCode || ''} onChange={handleChange} placeholder="ERP 업체 코드" disabled={!canEdit} style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>식별 코드 (기타)</label>
                                    <input name="identificationCode" value={formData.identificationCode || ''} onChange={handleChange} placeholder="내부 관리 식별자" disabled={!canEdit} style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                            </div>
                        </div>

                        <div className="card" style={{ padding: '30px', borderRadius: '20px', marginBottom: '30px', border: '1px solid #e2e8f0' }}>
                            <h3 style={{ fontSize: '17px', fontWeight: '800', marginBottom: '25px', color: '#38b2ac' }}>
                                👤 메인 담당자 연락처
                            </h3>
                            
                            <div className="responsive-filter-grid" style={{ marginBottom: '25px' }}>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>담당자 성함</label>
                                    <input name="contactPerson" value={formData.contactPerson || ''} onChange={handleChange} disabled={!canEdit} placeholder="예: 홍길동" style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>부서 및 직급</label>
                                    <input name="position" value={formData.position || ''} onChange={handleChange} disabled={!canEdit} placeholder="예: 품질관리팀 / 차장" style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                            </div>

                            <div className="responsive-filter-grid">
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>대표 연락처</label>
                                    <input name="phoneNumber" value={formData.phoneNumber || ''} onChange={handleChange} disabled={!canEdit} placeholder="010-0000-0000" style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                                <div className="form-group">
                                    <label style={{ fontSize: '13px', fontWeight: '700', color: '#4a5568' }}>이메일 주소</label>
                                    <input name="email" value={formData.email || ''} onChange={handleChange} disabled={!canEdit} placeholder="example@company.com" style={{ padding: '12px', borderRadius: '10px' }} />
                                </div>
                            </div>
                        </div>

                        <div className="card" style={{ padding: '30px', borderRadius: '20px', marginBottom: '30px', border: '1px solid #e2e8f0' }}>
                            <h3 style={{ fontSize: '17px', fontWeight: '800', marginBottom: '25px', color: '#ed8936' }}>
                                📄 핵심 증빙 서류 관리
                            </h3>
                            
                            <div className="file-categories-list">
                                {categories.map(cat => (
                                    <div key={cat.key} style={{ marginBottom: '30px', padding: '20px', background: '#ffffff', borderRadius: '15px', border: '1px solid #f1f5f9' }}>
                                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '15px' }}>
                                            <label style={{ fontWeight: '800', fontSize: '14px', color: '#4a5568', margin: 0 }}>{cat.label}</label>
                                            {canEdit && (
                                                <div className="file-input-wrapper" style={{ position: 'relative' }}>
                                                    <button type="button" className="secondary" style={{ padding: '8px 16px', fontSize: '12px', borderRadius: '8px', border: 'none', background: '#ebf4ff', color: 'var(--primary-color)', fontWeight: '700' }}>📁 파일 업로드</button>
                                                    <input
                                                        type="file"
                                                        multiple
                                                        accept=".pdf,image/*"
                                                        onChange={(e) => handleFileUpload(e, cat.key)}
                                                        style={{ position: 'absolute', top: 0, left: 0, opacity: 0, cursor: 'pointer', width: '100%', height: '100%' }}
                                                    />
                                                </div>
                                            )}
                                        </div>

                                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px' }}>
                                            {formData.files.filter(f => f.category === cat.key).length === 0 && (
                                                <div style={{ padding: '15px', background: '#f8fafc', border: '1px dashed #cbd5e0', borderRadius: '12px', width: '100%', fontSize: '13px', color: '#a0aec0', textAlign: 'center' }}>
                                                    업로드된 서류가 없습니다.
                                                </div>
                                            )}
                                            {formData.files.filter(f => f.category === cat.key).map((f, idx) => {
                                                const isImage = f.filePath?.toLowerCase().match(/\.(jpeg|jpg|gif|png)$/) != null;
                                                return (
                                                    <div key={idx} className="file-card" style={{
                                                        display: 'flex', alignItems: 'center', gap: '10px',
                                                        background: '#fff', padding: isImage ? '0' : '10px 15px', borderRadius: '12px', border: '1px solid #e2e8f0',
                                                        fontSize: '12px', overflow: 'hidden', transition: 'all 0.2s',
                                                        boxShadow: '0 2px 4px rgba(0,0,0,0.04)'
                                                    }}>
                                                        {isImage ? (
                                                            <div style={{ position: 'relative', width: '100px', height: '100px' }}>
                                                                <img 
                                                                    src={getFileUrl(f.filePath)} 
                                                                    alt={f.fileName} 
                                                                    style={{ width: '100%', height: '100%', objectFit: 'cover', cursor: 'pointer' }}
                                                                    onClick={() => setPreviewModalFile({ url: getFileUrl(f.filePath), title: f.fileName, type: 'IMAGE' })}
                                                                />
                                                                {canEdit && (
                                                                    <button 
                                                                        type="button" 
                                                                        onClick={(e) => { e.stopPropagation(); removeFile(formData.files.indexOf(f)); }}
                                                                        style={{ 
                                                                            position: 'absolute', top: '5px', right: '5px', 
                                                                            background: 'rgba(239, 68, 68, 0.9)', color: 'white', border: 'none', 
                                                                            borderRadius: '50%', width: '22px', height: '22px', 
                                                                            display: 'flex', alignItems: 'center', justifyContent: 'center', cursor: 'pointer'
                                                                        }}
                                                                    >✕</button>
                                                                )}
                                                            </div>
                                                        ) : (
                                                            <>
                                                                <span style={{ fontSize: '18px' }}>📄</span>
                                                                <a 
                                                                    href={getFileUrl(f.filePath)} 
                                                                    onClick={(e) => {
                                                                        e.preventDefault();
                                                                        setPreviewModalFile({
                                                                            url: getFileUrl(f.filePath),
                                                                            title: f.fileName,
                                                                            type: f.filePath.toLowerCase().endsWith('.pdf') ? 'PDF' : 'FILE'
                                                                        });
                                                                    }}
                                                                    style={{ textDecoration: 'none', color: '#2b6cb0', fontWeight: '700', maxWidth: '200px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', cursor: 'pointer' }}
                                                                >
                                                                    {f.fileName}
                                                                </a>
                                                                {canEdit && (
                                                                    <button
                                                                        type="button"
                                                                        onClick={() => removeFile(formData.files.indexOf(f))}
                                                                        style={{ color: '#ef4444', background: 'none', border: 'none', cursor: 'pointer', fontWeight: 'bold', fontSize: '18px' }}
                                                                    >✕</button>
                                                                )}
                                                            </>
                                                        )}
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    </div>
                                ))}
                            </div>
                        </div>
                    </form>
                </div>

                <div className="drawer-footer">
                    <div className="footer-left">
                        <span>📅 최초 등록일: <strong>{formData.createdAt ? new Date(formData.createdAt).toLocaleString() : '-'}</strong></span>
                        <span>🔄 최종 수정일: <strong>{formData.updatedAt ? new Date(formData.updatedAt).toLocaleString() : '-'}</strong></span>
                    </div>
                    <div className="footer-actions">
                        <button type="button" className="secondary" onClick={onClose} style={{ minWidth: '80px' }}>
                            닫기
                        </button>
                        <button 
                            type="submit" 
                            form="manufacturer-form"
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
                            {canEdit ? (manufacturer ? '💾 변경 사항 저장' : '🚀 신규 협력사 등록') : '🚫 권한 없음'}
                        </button>
                    </div>
                </div>
            </div>

            <SaveConfirmModal
                isOpen={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                onConfirm={handleConfirmSave}
            />

            <CommonFilePreviewModal
                isOpen={!!previewModalFile}
                file={previewModalFile}
                title={previewModalFile?.title || '제조사 첨부파일 미리보기'}
                onClose={() => setPreviewModalFile(null)}
            />
        </div>,
        document.body
    );
};

export default ManufacturerDrawer;
