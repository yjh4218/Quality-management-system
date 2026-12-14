/**
 * @fileoverview 품질서류 커스텀 추가 유형(품목/제조사 단위, 일회성/정기 갱신 주기)을 등록하고 활성화 상태를 관리하는 설정 페이지 컴포넌트입니다.
 * @description
 * - 주요 역할 및 워크플로우: 좌측 폼에서 신규 추가 품질서류 유형(서류명, 적용 범위 `PRODUCT`/`MANUFACTURER`, 제출 주기 `ONE_TIME`/`PERIODIC`, 개월 수)을 등록·전체 배포하고, 우측 테이블에서 활성/비활성 상태를 전환합니다.
 * - 날짜 범위 정책: 날짜 범위 필터 미사용(none — 마스터 서류 유형 설정 화면).
 * - MDI 및 권한 정책: `onBack` 콜백을 통해 대시보드로 복귀하며, 별도 MDI 탭 복구 없이 단일 설정 뷰로 동작합니다.
 * - 스타일링 정책: Tailwind CSS 미사용 — `index.css` 커스텀 클래스(`quality-audit-container`, `config-grid`, `qms-form`, `qms-table` 등) 및 인라인 `style` 전용으로 구성되어 있습니다.
 * @api
 * - `api.get('/api/document-requests/custom-types')` : 등록된 커스텀 추가 품질서류 유형 목록 조회
 * - `api.post('/api/document-requests/custom-types')` : 신규 커스텀 품질서류 유형 등록 및 일제 배포
 * - `api.put('/api/document-requests/custom-types/{id}')` : 커스텀 품질서류 유형 활성/비활성 상태 토글
 * @related
 * - 연관 페이지: `DocumentRequestManagementPage`, `DocumentCycleConfigPage`
 * @compliance ISO 22716(화장품 GMP) 및 식약처(MFDS)/글로벌 협력사 품질서류(비건인증서, 잔류용제분석서 등) 요구 기준 관리를 지원합니다.
 */
import React, { useState, useEffect } from 'react';
import api from './api';

export default function DocumentTypeConfigPage({ user, onBack }) {
    // 커스텀 품질서류 유형 목록, 로딩 및 인라인 토스트 상태
    const [customTypes, setCustomTypes] = useState([]);
    const [loading, setLoading] = useState(false);
    const [toast, setToast] = useState(null);

    // 신규 추가 폼 상태
    const [name, setName] = useState('');
    const [scope, setScope] = useState('PRODUCT');
    const [recurrenceType, setRecurrenceType] = useState('ONE_TIME');
    const [periodMonths, setPeriodMonths] = useState(12);

    // 신규 등록 요청 진행 상태
    const [submitting, setSubmitting] = useState(false);

    /**
     * 화면 상단 인라인 토스트 알림을 표시하고 3초 후 자동으로 숨깁니다.
     * @param {string} message - 표시할 안내 메시지
     * @param {'success'|'error'} [type='success'] - 토스트 스타일 유형
     */
    const showToast = (message, type = 'success') => {
        setToast({ message, type });
        setTimeout(() => setToast(null), 3000);
    };

    /**
     * 서버에서 등록된 커스텀 추가 품질서류 유형 목록을 조회합니다.
     * @returns {Promise<void>}
     */
    const fetchCustomTypes = async () => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. 커스텀 품질서류 유형 목록 API 호출 및 상태 반영
            const res = await api.get('/api/document-requests/custom-types');
            setCustomTypes(res.data || []);
        } catch (err) {
            showToast("커스텀 추가서류 목록 로드 실패", "error");
        } finally {
            // 3. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 컴포넌트 마운트 시 커스텀 품질서류 유형 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchCustomTypes();
    }, []);

    /**
     * 신규 커스텀 품질서류 유형을 검증 후 등록·전체 배포하고 목록을 새로고침합니다.
     * @param {React.FormEvent<HTMLFormElement>} e - 폼 제출 이벤트
     * @returns {Promise<void>}
     */
    const handleCreateType = async (e) => {
        // 1. 기본 폼 제출 동작 차단 및 서류명 필수 입력 검증
        e.preventDefault();
        if (!name.trim()) {
            showToast("서류 종류명을 입력해 주십시오.", "error");
            return;
        }

        setSubmitting(true);
        try {
            // 2. 주기 구분(ONE_TIME/PERIODIC)에 따른 요청 페이로드 구성
            const payload = {
                name: name.trim(),
                scope,
                recurrenceType,
                periodMonths: recurrenceType === 'PERIODIC' ? periodMonths : null,
                isActive: true
            };

            // 3. 신규 서류 유형 등록 API 호출 후 입력 폼 초기화 및 목록 재조회
            await api.post('/api/document-requests/custom-types', payload);
            showToast("신규 품질서류 종류가 등록 및 전체 배포되었습니다.");
            setName('');
            setRecurrenceType('ONE_TIME');
            setPeriodMonths(12);
            fetchCustomTypes();
        } catch (err) {
            const errorMsg = err.response?.data?.message || "등록 실패";
            showToast(errorMsg, "error");
        } finally {
            setSubmitting(false);
        }
    };

    /**
     * 특정 커스텀 품질서류 유형의 활성/비활성 상태를 토글하여 서버에 반영합니다.
     * @param {number|string} id - 대상 커스텀 서류 유형 ID
     * @param {boolean} currentActive - 현재 활성 상태 여부
     * @returns {Promise<void>}
     */
    const handleToggleActive = async (id, currentActive) => {
        try {
            // 1. 반대 활성 상태(!currentActive)로 PUT 요청 전송
            await api.put(`/api/document-requests/custom-types/${id}`, { isActive: !currentActive });
            // 2. 토스트 알림 및 목록 재조회
            showToast("상태 변경이 저장되었습니다.");
            fetchCustomTypes();
        } catch (err) {
            showToast("상태 변경 저장 실패", "error");
        }
    };

    return (
        <div className="quality-audit-container">
            {toast && (
                <div className={`toast-message ${toast.type}`}>
                    {toast.type === 'error' ? '❌' : '✅'} {toast.message}
                </div>
            )}

            <div className="section-header">
                <h2>⚙️ 품질서류 갱신 주기 및 종류 설정</h2>
                <div className="header-actions">
                    <button className="secondary-btn" onClick={onBack}>
                        ◀ 대시보드로 복귀
                    </button>
                </div>
            </div>

            <div className="config-grid">
                {/* 1. 신규 품질 서류 유형 추가 폼 */}
                <div className="config-form-card">
                    <h3>➕ 신규 추가 품질서류 추가</h3>
                    <form onSubmit={handleCreateType} className="qms-form">
                        <div className="form-group">
                            <label>서류명</label>
                            <input 
                                type="text" 
                                placeholder="예: 비건인증서, 잔류용제분석서..." 
                                value={name} 
                                onChange={(e) => setName(e.target.value)} 
                                required
                            />
                        </div>

                        <div className="form-group">
                            <label>적용 범위 (Scope)</label>
                            <select value={scope} onChange={(e) => setScope(e.target.value)}>
                                <option value="PRODUCT">📦 품목 단위 (마스터 제품별 제출)</option>
                                <option value="MANUFACTURER">🏭 제조사 단위 (제조처 공통 제출)</option>
                            </select>
                        </div>

                        <div className="form-group">
                            <label>제출 주기 구분</label>
                            <select value={recurrenceType} onChange={(e) => setRecurrenceType(e.target.value)}>
                                <option value="ONE_TIME">최초 1회만 제출 (ONE_TIME)</option>
                                <option value="PERIODIC">주기적 자동 갱신 요청 (PERIODIC)</option>
                            </select>
                        </div>

                        {recurrenceType === 'PERIODIC' && (
                            <div className="form-group">
                                <label>갱신 주기 개월 수</label>
                                <div className="input-with-addon">
                                    <input 
                                        type="number" 
                                        min="1" 
                                        max="60" 
                                        value={periodMonths} 
                                        onChange={(e) => setPeriodMonths(parseInt(e.target.value) || 12)} 
                                    />
                                    <span className="addon">개월</span>
                                </div>
                            </div>
                        )}

                        <button type="submit" className="submit-btn" disabled={submitting}>
                            {submitting ? "배포 생성 중..." : "품질서류 일제 적용 배포"}
                        </button>
                    </form>
                </div>

                {/* 2. 등록된 커스텀 주기 서류 리스트 관리 */}
                <div className="config-list-card">
                    <h3>📋 활성 추가 품질서류 유형 목록</h3>
                    {loading ? (
                        <div className="table-loading">
                            <div className="spinner"></div>
                            <p>서류 설정을 조회 중입니다...</p>
                        </div>
                    ) : (
                        <table className="qms-table">
                            <thead>
                                <tr>
                                    <th>서류명</th>
                                    <th>적용 범위</th>
                                    <th>주기 구분</th>
                                    <th>활성 상태</th>
                                    <th>조작</th>
                                </tr>
                            </thead>
                            <tbody>
                                {customTypes.length === 0 ? (
                                    <tr>
                                        <td colSpan="5" className="empty-row">
                                            등록된 추가 품질 서류 종류가 존재하지 않습니다.
                                        </td>
                                    </tr>
                                ) : (
                                    customTypes.map(type => (
                                        <tr key={type.id} className={!type.isActive ? 'disabled-row' : ''}>
                                            <td style={{ fontWeight: 700 }}>{type.name}</td>
                                            <td>{type.scope === 'PRODUCT' ? "📦 품목" : "🏭 제조사"}</td>
                                            <td>
                                                {type.recurrenceType === 'ONE_TIME' 
                                                    ? "최초 1회" 
                                                    : `매 ${type.periodMonths || 12}개월`}
                                            </td>
                                            <td>
                                                <span className={`status-badge ${type.isActive ? 'badge-success' : 'badge-secondary'}`}>
                                                    {type.isActive ? "활성" : "비활성"}
                                                </span>
                                            </td>
                                            <td>
                                                <button 
                                                    className={`small-btn ${type.isActive ? 'btn-danger-outline' : 'btn-primary-outline'}`}
                                                    onClick={() => handleToggleActive(type.id, type.isActive)}
                                                >
                                                    {type.isActive ? "비활성화" : "활성화"}
                                                </button>
                                            </td>
                                        </tr>
                                    ))
                                )}
                            </tbody>
                        </table>
                    )}
                </div>
            </div>
        </div>
    );
}
