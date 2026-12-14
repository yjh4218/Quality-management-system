/**
 * @fileoverview 사용자 비밀번호 변경 모달 (일반 변경 및 임시 비밀번호 강제 변경 공용)
 * @description
 * 로그인한 사용자가 현재 비밀번호를 확인하고 새 비밀번호로 변경하거나, 임시 비밀번호 로그인 시 강제 변경을 수행하는 모달입니다.
 * - Props 계약: `isOpen`(표시 여부), `onClose`(닫기 콜백), `isForced`(임시 비밀번호 강제 변경 여부, true 시 현재 비밀번호 입력 및 닫기 버튼 숨김)
 * - Portal / z-index 규칙: Portal 미사용, `modal-overlay` 클래스 기본 z-index 규칙 준수
 * - 스타일 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용)
 * @api changePassword
 * @related ProfileModal
 */
import React, { useState } from 'react';
import { changePassword } from './api';

const ChangePasswordModal = ({
    // 모달 표시 여부, 닫기 콜백, 임시 비밀번호 강제 변경 모드 여부
    isOpen,
    onClose,
    isForced = false
}) => {
    // 비밀번호 변경 입력 폼 상태 및 제출 로딩 상태
    const [formData, setFormData] = useState({
        currentPassword: '',
        newPassword: '',
        confirmNewPassword: ''
    });
    const [loading, setLoading] = useState(false);

    /**
     * 새 비밀번호 일치 여부를 검증하고 서버에 비밀번호 변경을 요청합니다.
     */
    const handleSubmit = async (e) => {
        e.preventDefault();
        
        // 1. 새 비밀번호와 확인 입력값 일치 여부 검증
        if (formData.newPassword !== formData.confirmNewPassword) {
            alert("새 비밀번호와 확인 입력이 일치하지 않습니다.");
            return;
        }

        // 2. 비밀번호 변경 API 호출 (강제 변경 모드 시 currentPassword는 null 전송)
        setLoading(true);
        try {
            await changePassword({
                currentPassword: isForced ? null : formData.currentPassword,
                newPassword: formData.newPassword
            });
            // 3. 변경 성공 안내 및 모달 닫기
            alert("비밀번호가 성공적으로 변경되었습니다.");
            onClose();
        } catch (err) {
            const errorMsg = err.response?.data?.message || (typeof err.response?.data === 'string' ? err.response?.data : null) || "비밀번호 변경 중 오류가 발생했습니다.";
            alert(errorMsg);
        } finally {
            setLoading(false);
        }
    };

    if (!isOpen) return null;

    return (
        <div className="modal-overlay">
            <div className="modal-content" style={{ width: '400px' }}>
                {/* 1. Fixed Header Area */}
                <div className="modal-header">
                    <h2 style={{ margin: 0, fontSize: '20px', display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span>🔒</span> {isForced ? '임시 비밀번호 필수 변경' : '비밀번호 변경'}
                    </h2>
                    {!isForced && (
                        <button onClick={onClose} className="secondary close-button">
                            <span className="icon">×</span> 닫기
                        </button>
                    )}
                </div>

                {/* 2. Modal Body Area */}
                <div className="modal-body white-bg">
                    {isForced && (
                        <div style={{ padding: '15px', background: '#fff5f5', border: '1px solid #feb2b2', borderRadius: '12px', marginBottom: '25px' }}>
                            <p style={{ color: '#c53030', fontSize: '13px', margin: 0, textAlign: 'center', fontWeight: '800', lineHeight: '1.5' }}>
                                ⚠️ 보안을 위해 임시 비밀번호를 새로운 비밀번호로 변경해야 서비스 이용이 가능합니다.
                            </p>
                        </div>
                    )}

                    <form id="change-password-form" onSubmit={handleSubmit}>
                        {!isForced && (
                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>현재 비밀번호</label>
                                <input
                                    type="password"
                                    placeholder="••••••••"
                                    style={{ height: '45px' }}
                                    value={formData.currentPassword}
                                    onChange={(e) => setFormData({ ...formData, currentPassword: e.target.value })}
                                    required
                                    autoComplete="current-password"
                                />
                            </div>
                        )}
                        
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>새 비밀번호</label>
                            <input
                                type="password"
                                placeholder="최소 8자 이상 (영문/숫자/특수문자)"
                                style={{ height: '45px' }}
                                value={formData.newPassword}
                                onChange={(e) => setFormData({ ...formData, newPassword: e.target.value })}
                                required
                                autoComplete="new-password"
                            />
                        </div>

                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>새 비밀번호 확인</label>
                            <input
                                type="password"
                                placeholder="동일하게 입력해주세요."
                                style={{ height: '45px' }}
                                value={formData.confirmNewPassword}
                                onChange={(e) => setFormData({ ...formData, confirmNewPassword: e.target.value })}
                                required
                                autoComplete="new-password"
                            />
                        </div>
                    </form>
                </div>

                {/* 3. Fixed Footer Area */}
                <div className="modal-footer" style={{ padding: '16px 24px' }}>
                    <div className="footer-actions" style={{ width: '100%', justifyContent: 'flex-end' }}>
                        {!isForced && (
                            <button 
                                type="button" 
                                onClick={onClose}
                                className="secondary"
                                style={{ minWidth: '80px' }}
                            >
                                닫기
                            </button>
                        )}
                        <button 
                            type="submit" 
                            form="change-password-form"
                            disabled={loading}
                            className="primary"
                            style={{ minWidth: '120px', background: '#003366', color: '#fff', fontWeight: '800', border: 'none', borderRadius: '4px', padding: '10px 20px' }}
                        >
                            {loading ? '🔄 처리 중...' : '💾 비밀번호 변경 완료'}
                        </button>
                    </div>
                </div>
            </div>
        </div>
    );
};

export default ChangePasswordModal;
