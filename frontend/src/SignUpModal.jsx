import React, { useState, useEffect, useCallback } from 'react';
import { checkUsername, verifySignupCompany, registerUser } from './api';
import ModalPortal from './components/common/ModalPortal';

const SignUpModal = ({ isOpen, onClose }) => {
    const [formData, setFormData] = useState({
        username: '',
        password: '',
        confirmPassword: '',
        name: '',
        companyName: '',
        department: '',
        phone: '',
        email: ''
    });
    const [companyType, setCompanyType] = useState('HQ'); // 'HQ' | 'MANUFACTURER'
    const [companyCode, setCompanyCode] = useState('');
    const [companyVerified, setCompanyVerified] = useState(false);
    const [companyVerifyError, setCompanyVerifyError] = useState('');
    const [verifyingCompany, setVerifyingCompany] = useState(false);
    const [departments, setDepartments] = useState([]);
    const [useCustomDept, setUseCustomDept] = useState(false);
    const [isIdChecked, setIsIdChecked] = useState(false);
    const [loading, setLoading] = useState(false);

    const loadHqInfo = useCallback(async () => {
        setVerifyingCompany(true);
        setCompanyVerifyError('');
        try {
            const res = await verifySignupCompany({ type: 'HQ' });
            const info = res.data?.data || res.data || {};
            const depts = Array.isArray(info.departments) ? info.departments : [];
            setDepartments(depts);
            setUseCustomDept(depts.length === 0);
            setCompanyVerified(true);
            setFormData(prev => ({
                ...prev,
                companyName: info.companyName || (import.meta.env.VITE_HQ_COMPANY_NAME || '더파운더즈'),
                department: depts.length > 0 ? '' : prev.department
            }));
        } catch (err) {
            setCompanyVerified(false);
            setDepartments([]);
            setUseCustomDept(true);
            setFormData(prev => ({
                ...prev,
                companyName: import.meta.env.VITE_HQ_COMPANY_NAME || '더파운더즈'
            }));
        } finally {
            setVerifyingCompany(false);
        }
    }, []);

    useEffect(() => {
        if (isOpen && companyType === 'HQ') {
            loadHqInfo();
        }
    }, [isOpen, companyType, loadHqInfo]);

    const handleSwitchCompanyType = (nextType) => {
        setCompanyType(nextType);
        setCompanyVerifyError('');
        if (nextType === 'HQ') {
            setCompanyCode('');
            loadHqInfo();
        } else {
            setCompanyVerified(false);
            setDepartments([]);
            setUseCustomDept(false);
            setFormData(prev => ({ ...prev, companyName: '', department: '' }));
        }
    };

    const handleVerifyManufacturerCode = async () => {
        const trimmed = companyCode.trim();
        if (!trimmed) {
            setCompanyVerifyError('회사 식별코드를 입력해 주세요.');
            return;
        }
        setVerifyingCompany(true);
        setCompanyVerifyError('');
        try {
            const res = await verifySignupCompany({ type: 'MANUFACTURER', companyCode: trimmed });
            const info = res.data?.data || res.data || {};
            const depts = Array.isArray(info.departments) ? info.departments : [];
            setDepartments(depts);
            setUseCustomDept(depts.length === 0);
            setCompanyVerified(true);
            setFormData(prev => ({
                ...prev,
                companyName: info.companyName || '',
                department: ''
            }));
        } catch (err) {
            const msg = err.response?.data?.message || '유효하지 않은 회사 식별코드입니다. 담당자에게 코드를 확인해 주세요.';
            setCompanyVerified(false);
            setDepartments([]);
            setCompanyVerifyError(msg);
            setFormData(prev => ({ ...prev, companyName: '', department: '' }));
        } finally {
            setVerifyingCompany(false);
        }
    };

    const handleCheckId = async () => {
        if (!formData.username) {
            alert("아이디를 입력해주세요.");
            return;
        }
        try {
            const res = await checkUsername(formData.username);
            if (res.data.exists) {
                alert("이미 사용 중인 아이디입니다.");
                setIsIdChecked(false);
            } else {
                alert("사용 가능한 아이디입니다.");
                setIsIdChecked(true);
            }
        } catch (err) {
            alert("아이디 중복 확인 중 오류가 발생했습니다.");
        }
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!isIdChecked) {
            alert("아이디 중복 확인을 먼저 진행해주세요.");
            return;
        }
        if (formData.password !== formData.confirmPassword) {
            alert("비밀번호가 일치하지 않습니다.");
            return;
        }
        
        const passwordRegex = /^(?=.*[a-zA-Z])(?=.*[0-9])(?=.*[!@#$%^&*()_+={}\[\]:;"'<>,.?/\\|~`]).{8,64}$/;
        if (!passwordRegex.test(formData.password)) {
            alert("비밀번호는 영문, 숫자, 특수기호를 포함하여 8~64자리로 입력해주세요.");
            return;
        }
        if (!formData.companyName || (companyType === 'MANUFACTURER' && !companyVerified)) {
            alert(companyType === 'MANUFACTURER' ? "회사 식별코드 확인을 먼저 진행해주세요." : "소속 회사 정보를 확인해주세요.");
            return;
        }
        if (!formData.department || !formData.department.trim()) {
            alert("부서 / 팀을 선택하거나 입력해주세요.");
            return;
        }

        setLoading(true);
        try {
            await registerUser({
                ...formData,
                companyType,
                companyCode: companyType === 'MANUFACTURER' ? companyCode.trim() : undefined
            });
            alert("회원가입 신청이 완료되었습니다. 입력하신 이메일의 인증 링크를 클릭하셔야 정상 신청되며, 이후 관리자 승인을 통해 이용이 가능합니다.");
            onClose();
        } catch (err) {
            const errorData = err.response?.data;
            if (errorData && typeof errorData === 'object') {
                // validation errors (Map<String, String>) or structured error
                const messages = Object.values(errorData).join('\n');
                alert(messages || "입력 정보를 다시 확인해주세요.");
            } else {
                alert(errorData || "회원가입 중 오류가 발생했습니다.");
            }
        } finally {
            setLoading(false);
        }
    };

    const handlePhoneChange = (e) => {
        const input = e.target.value.replace(/[^0-9]/g, ''); // 숫자만 남기기
        let formatted = input;
        
        if (input.length > 3 && input.length <= 7) {
            formatted = `${input.slice(0, 3)}-${input.slice(3)}`;
        } else if (input.length > 7) {
            formatted = `${input.slice(0, 3)}-${input.slice(3, 7)}-${input.slice(7, 11)}`;
        }
        
        setFormData({ ...formData, phone: formatted });
    };

    if (!isOpen) return null;

    return (
        <ModalPortal>
        <div className="modal-overlay" style={{ zIndex: 10100 }}>
            <div className="modal-content" style={{ width: 'min(520px, calc(100vw - 32px))', maxWidth: 'min(1320px, calc(100vw - 32px))', maxHeight: 'calc(100vh - 32px)', display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
                {/* 1. Fixed Header Area */}
                <div className="modal-header">
                    <h2 style={{ margin: 0, fontSize: '22px', display: 'flex', alignItems: 'center', gap: '10px', color: '#0056b3' }}>
                        <span>✨</span> 회원가입 신청
                    </h2>
                    <button onClick={onClose} className="secondary close-button">
                        <span className="icon">×</span> 닫기
                    </button>
                </div>

                {/* 2. Scrollable Body Area */}
                <div className="modal-body white-bg">
                    <form id="signup-form" onSubmit={handleSubmit} className="drawer-body-form">
                        <div className="form-group">
                            <label style={{ fontWeight: '700', color: '#4a5568' }}>아이디 (ID)</label>
                            <div style={{ display: 'flex', gap: '10px' }}>
                                <input
                                    type="text"
                                    placeholder="사용할 아이디를 입력하세요."
                                    style={{ flex: 1, height: '45px' }}
                                    value={formData.username}
                                    onChange={(e) => {
                                        setFormData({ ...formData, username: e.target.value });
                                        setIsIdChecked(false);
                                    }}
                                    required
                                />
                                <button 
                                    type="button" 
                                    onClick={handleCheckId}
                                    className="secondary"
                                    style={{ padding: '0 20px', height: '45px', fontSize: '13px', whiteSpace: 'nowrap', fontWeight: '700' }}
                                >
                                    중복 확인
                                </button>
                            </div>
                            {isIdChecked && <p style={{ margin: '5px 0 0 0', fontSize: '12px', color: '#38a169', fontWeight: '600' }}>✓ 사용 가능한 아이디입니다.</p>}
                        </div>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>비밀번호</label>
                                <input
                                    type="password"
                                    placeholder="••••••••"
                                    style={{ height: '45px' }}
                                    value={formData.password}
                                    onChange={(e) => setFormData({ ...formData, password: e.target.value })}
                                    required
                                    autoComplete="new-password"
                                />
                                <p style={{ margin: '5px 0 0 0', fontSize: '11px', color: '#718096', lineHeight: '1.4' }}>
                                    ✓ 영문, 숫자, 특수기호 포함 8~64자
                                </p>
                            </div>
                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>비밀번호 확인</label>
                                <input
                                    type="password"
                                    placeholder="••••••••"
                                    style={{ height: '45px' }}
                                    value={formData.confirmPassword}
                                    onChange={(e) => setFormData({ ...formData, confirmPassword: e.target.value })}
                                    required
                                    autoComplete="new-password"
                                />
                                {formData.confirmPassword && (
                                    <p style={{
                                        margin: '5px 0 0 0',
                                        fontSize: '11px',
                                        color: formData.password === formData.confirmPassword ? '#38a169' : '#e53e3e',
                                        fontWeight: '600'
                                    }}>
                                        {formData.password === formData.confirmPassword ? '✓ 비밀번호가 일치합니다.' : '✗ 비밀번호가 일치하지 않습니다.'}
                                    </p>
                                )}
                            </div>
                        </div>

                        <div className="card" style={{ marginBottom: '20px' }}>
                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>성함 (Full Name)</label>
                                <input
                                    type="text"
                                    placeholder="홍길동"
                                    style={{ height: '45px', background: '#fff' }}
                                    value={formData.name}
                                    onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                                    required
                                />
                            </div>

                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>소속 구분</label>
                                <div style={{ display: 'flex', gap: '8px' }}>
                                    <button
                                        type="button"
                                        onClick={() => handleSwitchCompanyType('HQ')}
                                        style={{
                                            flex: 1,
                                            height: '42px',
                                            borderRadius: '8px',
                                            border: companyType === 'HQ' ? '2px solid #0284c7' : '1px solid #cbd5e1',
                                            background: companyType === 'HQ' ? '#eff6ff' : '#ffffff',
                                            color: companyType === 'HQ' ? '#0369a1' : '#475569',
                                            fontWeight: 700,
                                            fontSize: '13px',
                                            cursor: 'pointer'
                                        }}
                                    >
                                        🏢 본사 (임직원)
                                    </button>
                                    <button
                                        type="button"
                                        onClick={() => handleSwitchCompanyType('MANUFACTURER')}
                                        style={{
                                            flex: 1,
                                            height: '42px',
                                            borderRadius: '8px',
                                            border: companyType === 'MANUFACTURER' ? '2px solid #0284c7' : '1px solid #cbd5e1',
                                            background: companyType === 'MANUFACTURER' ? '#eff6ff' : '#ffffff',
                                            color: companyType === 'MANUFACTURER' ? '#0369a1' : '#475569',
                                            fontWeight: 700,
                                            fontSize: '13px',
                                            cursor: 'pointer'
                                        }}
                                    >
                                        🏭 협력 제조사
                                    </button>
                                </div>
                            </div>

                            {companyType === 'HQ' ? (
                                <div className="form-group">
                                    <label style={{ fontWeight: '700', color: '#4a5568' }}>소속 회사</label>
                                    <div style={{
                                        padding: '10px 14px',
                                        borderRadius: '8px',
                                        background: '#f0f9ff',
                                        border: '1px solid #bae6fd',
                                        color: '#0369a1',
                                        fontWeight: 700,
                                        fontSize: '13.5px',
                                        display: 'flex',
                                        alignItems: 'center',
                                        justifyContent: 'space-between'
                                    }}>
                                        <span>✓ {formData.companyName || '본사'}</span>
                                        {verifyingCompany && <span style={{ fontSize: '11px', color: '#64748b' }}>부서 조회 중...</span>}
                                    </div>
                                </div>
                            ) : (
                                <div className="form-group">
                                    <label style={{ fontWeight: '700', color: '#4a5568' }}>회사 식별코드</label>
                                    <div style={{ display: 'flex', gap: '8px' }}>
                                        <input
                                            type="text"
                                            placeholder="담당자에게 안내받은 식별코드 입력"
                                            style={{ flex: 1, height: '42px', background: '#fff' }}
                                            value={companyCode}
                                            onChange={(e) => {
                                                setCompanyCode(e.target.value);
                                                setCompanyVerified(false);
                                                setCompanyVerifyError('');
                                                setFormData(prev => ({ ...prev, companyName: '', department: '' }));
                                                setDepartments([]);
                                            }}
                                        />
                                        <button
                                            type="button"
                                            onClick={handleVerifyManufacturerCode}
                                            disabled={verifyingCompany}
                                            className="secondary"
                                            style={{ padding: '0 18px', height: '42px', fontSize: '13px', whiteSpace: 'nowrap', fontWeight: 700 }}
                                        >
                                            {verifyingCompany ? '확인 중...' : '확인'}
                                        </button>
                                    </div>
                                    {companyVerified && formData.companyName && (
                                        <div style={{
                                            marginTop: '8px',
                                            padding: '8px 12px',
                                            borderRadius: '8px',
                                            background: '#ecfdf5',
                                            border: '1px solid #a7f3d0',
                                            color: '#047857',
                                            fontSize: '13px',
                                            fontWeight: 700
                                        }}>
                                            ✓ 확인된 제조사: {formData.companyName}
                                        </div>
                                    )}
                                    {companyVerifyError && (
                                        <p style={{ margin: '6px 0 0 0', fontSize: '12px', color: '#dc2626', fontWeight: 600 }}>
                                            ⚠️ {companyVerifyError}
                                        </p>
                                    )}
                                </div>
                            )}

                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>부서 / 팀</label>
                                {departments.length > 0 && !useCustomDept ? (
                                    <select
                                        value={formData.department}
                                        onChange={(e) => {
                                            const val = e.target.value;
                                            if (val === '__CUSTOM__') {
                                                setUseCustomDept(true);
                                                setFormData(prev => ({ ...prev, department: '' }));
                                            } else {
                                                setFormData(prev => ({ ...prev, department: val }));
                                            }
                                        }}
                                        disabled={companyType === 'MANUFACTURER' && !companyVerified}
                                        required
                                        style={{ width: '100%', height: '45px', background: '#fff' }}
                                    >
                                        <option value="">부서 / 팀을 선택하세요</option>
                                        {departments.map((d) => (
                                            <option key={d.id || d.name} value={d.name}>{d.name}</option>
                                        ))}
                                        <option value="__CUSTOM__">직접 입력...</option>
                                    </select>
                                ) : (
                                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                                        <input
                                            type="text"
                                            placeholder={companyType === 'MANUFACTURER' && !companyVerified ? '먼저 회사 식별코드를 확인해 주세요' : '예: 품질관리팀'}
                                            style={{ flex: 1, height: '45px', background: '#fff' }}
                                            value={formData.department}
                                            disabled={companyType === 'MANUFACTURER' && !companyVerified}
                                            onChange={(e) => setFormData({ ...formData, department: e.target.value })}
                                            required
                                        />
                                        {departments.length > 0 && (
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    setUseCustomDept(false);
                                                    setFormData(prev => ({ ...prev, department: '' }));
                                                }}
                                                className="secondary"
                                                style={{ height: '45px', padding: '0 12px', fontSize: '12px', whiteSpace: 'nowrap' }}
                                            >
                                                목록 선택
                                            </button>
                                        )}
                                    </div>
                                )}
                            </div>
                        </div>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
                            <div className="form-group">
                                <label style={{ fontWeight: '700', color: '#4a5568' }}>연락처 (Phone)</label>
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
                            form="signup-form"
                            disabled={loading}
                            className="primary"
                            style={{ minWidth: '140px', background: '#003366', color: '#fff', fontWeight: '800', border: 'none', borderRadius: '4px', padding: '10px 20px' }}
                        >
                            {loading ? '🚀 가입 신청 중...' : '🎉 회원가입 신청 완료'}
                        </button>
                    </div>
                </div>
            </div>
        </div>
        </ModalPortal>
    );
};

export default SignUpModal;
