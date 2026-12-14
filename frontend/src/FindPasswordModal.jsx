/**
 * @fileoverview 임시 비밀번호 발급(비밀번호 찾기) 모달
 * @description
 * 아이디·성함·이메일·전화번호를 입력받아 회원 정보 일치 여부를 확인한 뒤 등록 이메일로 임시 비밀번호를 발송하는 모달입니다.
 * - Props 계약: `isOpen`(표시 여부), `onClose`(닫기 콜백)
 * - Portal / z-index 규칙: Portal 미사용, `modal-overlay` 클래스 기본 z-index 규칙 준수
 * - 스타일 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용)
 * @api findPassword
 * @related PasswordResetModal
 */
import React, { useState } from 'react';
import { findPassword } from './api';

const FindPasswordModal = ({
    // 모달 표시 여부 및 닫기 콜백
    isOpen,
    onClose
}) => {
    // 회원 확인 폼 입력 상태 및 API 요청 로딩 상태
    const [formData, setFormData] = useState({
        username: '',
        name: '',
        email: '',
        phone: ''
    });
    const [loading, setLoading] = useState(false);

    /**
     * 전화번호 입력값에서 숫자만 추출해 `010-0000-0000` 형식으로 자동 포맷팅합니다.
     */
    const handlePhoneChange = (e) => {
        // 1. 숫자 이외의 문자 제거
        const input = e.target.value.replace(/[^0-9]/g, '');
        let formatted = input;
        
        // 2. 길이에 따른 하이픈(-) 삽입
        if (input.length > 3 && input.length <= 7) {
            formatted = `${input.slice(0, 3)}-${input.slice(3)}`;
        } else if (input.length > 7) {
            formatted = `${input.slice(0, 3)}-${input.slice(3, 7)}-${input.slice(7, 11)}`;
        }
        // 3. 폼 상태 갱신
        setFormData({ ...formData, phone: formatted });
    };

    /**
     * 입력된 계정 정보로 임시 비밀번호 발급 API를 호출합니다.
     */
    const handleSubmit = async (e) => {
        e.preventDefault();
        // 1. 로딩 상태 활성화 및 임시 비밀번호 발급 요청
        setLoading(true);
        try {
            await findPassword(formData);
            // 2. 발송 완료 안내 후 모달 닫기
            alert("입력하신 이메일로 임시 비밀번호가 발송되었습니다.\n로그인 후 반드시 비밀번호를 변경해 주세요.");
            onClose();
        } catch (err) {
            alert(err.response?.data || "일치하는 회원 정보를 찾을 수 없습니다.");
        } finally {
            setLoading(false);
        }
    };

    if (!isOpen) return null;

    return (
        <div className="modal-overlay">
            <div className="modal-content" onClick={(e) => e.stopPropagation()} style={{ width: '450px' }}>
                {/* 1. Fixed Header Area */}
                <div className="modal-header">
                    <h2 style={{ margin: 0, fontSize: '20px', display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span>🔍</span> 비밀번호 찾기
                    </h2>
                    <button onClick={onClose} className="secondary close-button">
                        <span className="icon">×</span> 닫기
                    </button>
                </div>

                {/* 2. Modal Body Area */}
                <div className="modal-body white-bg">
                    <div style={{ padding: '15px', background: '#f8fafc', border: '1px solid #e2e8f0', borderRadius: '12px', marginBottom: '25px' }}>
                        <p style={{ margin: 0, textAlign: 'center', color: '#4a5568', fontSize: '13.5px', lineHeight: '1.6', fontWeight: '800' }}>
                            💡 계정에 등록된 정보를 입력해주세요. <br/>일치하는 경우 <span style={{ color: '#3182ce' }}>임시 비밀번호</span>를 발송해 드립니다.
                        </p>
                    </div>

                    <form id="find-password-form" onSubmit={handleSubmit}>
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>아이디 (ID)</label>
                            <input
                                type="text"
                                placeholder="아이디를 입력하세요."
                                style={{ height: '45px' }}
                                value={formData.username}
                                onChange={(e) => setFormData({ ...formData, username: e.target.value })}
                                required
                            />
                        </div>
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>성함</label>
                            <input
                                type="text"
                                placeholder="실명을 입력하세요."
                                style={{ height: '45px' }}
                                value={formData.name}
                                onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                                required
                            />
                        </div>
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>이메일 주소</label>
                            <input
                                type="email"
                                placeholder="example@email.com"
                                style={{ height: '45px' }}
                                value={formData.email}
                                onChange={(e) => setFormData({ ...formData, email: e.target.value })}
                                required
                            />
                        </div>
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>전화번호</label>
                            <input
                                type="text"
                                placeholder="010-0000-0000"
                                style={{ height: '45px' }}
                                value={formData.phone}
                                onChange={handlePhoneChange}
                                maxLength={13}
                                required
                            />
                        </div>
                    </form>
                </div>

                {/* 3. Fixed Footer Area */}
                <div className="modal-footer" style={{ padding: '16px 24px' }}>
                    <div className="footer-actions" style={{ width: '100%', justifyContent: 'flex-end' }}>
                        <button 
                            type="button" 
                            onClick={onClose}
                            className="secondary"
                            style={{ minWidth: '80px' }}
                        >
                            닫기
                        </button>
                        <button 
                            type="submit" 
                            form="find-password-form"
                            disabled={loading}
                            className="primary"
                            style={{ minWidth: '140px', background: '#003366', color: '#fff', fontWeight: '800', border: 'none', borderRadius: '4px', padding: '10px 20px' }}
                        >
                            {loading ? '🔄 처리 중...' : '📩 임시 비밀번호 발급'}
                        </button>
                    </div>
                </div>
            </div>
        </div>
    );
};

export default FindPasswordModal;
