/**
 * @fileoverview 로그인 사용자 개인정보(프로필) 수정 및 비밀번호 변경 진입 모달
 * @description
 * 현재 로그인한 사용자의 이름·소속 회사(제조사 계정은 드롭다운 선택)·부서·직책을 수정하고 비밀번호 변경 모달(`ChangePasswordModal`)을 호출하는 모달입니다.
 * - Props 계약: `user`(현재 로그인 사용자 객체), `onClose`(닫기 콜백), `onUpdate`(프로필 저장 후 앱 사용자 정보 갱신 콜백)
 * - Portal / z-index 규칙: Portal 미사용, `modal-overlay` 클래스 기본 z-index 규칙 준수
 * - 스타일 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용)
 * @api updateProfile, getManufacturers
 * @related ChangePasswordModal
 */
import React, { useState, useEffect } from 'react';
import { updateProfile, getManufacturers } from './api';
import ChangePasswordModal from './ChangePasswordModal';

const ProfileModal = ({
    // 현재 로그인 사용자 객체, 닫기 콜백, 프로필 갱신 콜백
    user,
    onClose,
    onUpdate
}) => {
    // 사용자 프로필 편집 폼 상태
    const [formData, setFormData] = useState({
        name: user.name || '',
        companyName: user.companyName || '',
        department: user.department || '',
        position: user.position || ''
    });

    // 제조사 계정의 회사 선택용 제조사 목록 및 비밀번호 변경 모달 오픈 상태
    const [manufacturers, setManufacturers] = useState([]);
    const [isChangePwOpen, setIsChangePwOpen] = useState(false);

    // 마운트 시 제조사 선택 드롭다운용 제조사 목록 로드
    useEffect(() => {
        const fetchMfrs = async () => {
            try {
                const res = await getManufacturers();
                setManufacturers(res.data);
            } catch (error) {
                // Silently fail
            }
        };
        fetchMfrs();
    }, []);

    // 입력 필드 변경 시 폼 상태 갱신
    const handleChange = (e) => {
        const { name, value } = e.target;
        setFormData(prev => ({ ...prev, [name]: value }));
    };

    /**
     * 수정된 프로필 정보를 서버에 저장하고 상위 사용자 상태를 갱신합니다.
     */
    const handleSubmit = async (e) => {
        e.preventDefault();
        try {
            // 1. 프로필 수정 API 호출
            await updateProfile(formData);
            // 2. 완료 알림, 상위 사용자 데이터 새로고침 및 모달 닫기
            alert("프로필이 성공적으로 업데이트되었습니다.");
            onUpdate(); // Refresh user data in App.jsx
            onClose();
        } catch (error) {
            alert("프로필 수정에 실패했습니다.");
        }
    };

    return (
        <div className="modal-overlay">
            <div className="modal-content" style={{ width: '450px' }}>
                {/* 1. Fixed Header Area */}
                <div className="modal-header">
                    <h2 style={{ margin: 0, fontSize: '20px', display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span>👤</span> 개인정보 수정
                    </h2>
                    <button onClick={onClose} className="secondary close-button">
                        <span className="icon">×</span> 닫기
                    </button>
                </div>

                {/* 2. Scrollable Body Area */}
                <div className="modal-body white-bg">
                    <form id="profile-edit-form" onSubmit={handleSubmit}>
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>이름 (Full Name)</label>
                            <input name="name" value={formData.name} onChange={handleChange} required placeholder="실명을 입력하세요." />
                        </div>
                        
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>회사(제조사)명</label>
                            {!(user.roles?.some(r => r.authority === 'ROLE_MANUFACTURER') || user.role === 'ROLE_MANUFACTURER') ? (
                                <input name="companyName" value={formData.companyName} disabled style={{ backgroundColor: '#f7fafc', cursor: 'not-allowed' }} />
                            ) : (
                                <select name="companyName" value={formData.companyName} onChange={handleChange} required style={{ height: '45px' }}>
                                    <option value="">제조사를 선택하세요</option>
                                    {manufacturers.map(m => (
                                        <option key={m.id} value={m.name}>{m.name}</option>
                                    ))}
                                </select>
                            )}
                        </div>

                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>소속팀 / 부서</label>
                            <input name="department" value={formData.department} onChange={handleChange} required={!!formData.department}
                                readOnly title="부서는 관리자가 사용자 관리에서 변경합니다." placeholder="예: 품질관리팀, 생산실 등" />
                        </div>

                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>직책 / 직급</label>
                            <input name="position" value={formData.position} onChange={handleChange} placeholder="예: 팀장, 대리 등" />
                        </div>

                        <div style={{ marginTop: '25px', padding: '15px', background: '#f8fafc', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                            <p style={{ margin: '0 0 10px 0', fontSize: '13px', color: '#4a5568', fontWeight: '800' }}>계정 보안 설정</p>
                            <button 
                                type="button" 
                                className="secondary" 
                                style={{ width: '100%', borderColor: '#3182ce', color: '#3182ce', background: '#fff', fontWeight: '800', height: '42px' }}
                                onClick={() => setIsChangePwOpen(true)}
                            >
                                🔒 비밀번호 변경 프로세스 시작
                            </button>
                        </div>
                    </form>
                </div>

                {/* 3. Fixed Footer Area */}
                <div className="modal-footer" style={{ padding: '16px 24px' }}>
                    <div className="footer-actions" style={{ width: '100%', justifyContent: 'flex-end' }}>
                        <button type="button" onClick={onClose} className="secondary" style={{ minWidth: '80px' }}>닫기</button>
                        <button type="submit" form="profile-edit-form" className="primary" style={{ minWidth: '120px', background: '#003366', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: '800', padding: '10px 20px' }}>💾 프로필 업데이트</button>
                    </div>
                </div>

                <ChangePasswordModal isOpen={isChangePwOpen} onClose={() => setIsChangePwOpen(false)} isForced={false} />
            </div>
        </div>
    );
};

export default ProfileModal;
