/**
 * @fileoverview 공통 저장 확인 다이얼로그 모달 컴포넌트
 * @description
 * - Props 계약: `isOpen`(boolean), `onClose`(Function, 취소 콜백), `onConfirm`(Function, 저장 확정 콜백), `title`(string, 기본값 `"저장 확인"`), `message`(string, 기본값 `"저장하시겠습니까?"`)
 * - Portal / z-index 규칙: `ModalPortal`을 통해 `document.body` 직하위에 포탈 렌더링하며, 백드롭 오버레이는 `zIndex: 12000`을 사용합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 폼·그리드 일괄 저장 전 사용자 재확인 모달을 표시합니다.
 * @api 없음 (순수 프레젠테이션 확인 모달)
 * @related ./common/ModalPortal.jsx
 */
import React from 'react';
import ModalPortal from './common/ModalPortal';

/**
 * 저장 작업 실행 전 사용자 확인을 받는 공통 모달 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {boolean} props.isOpen 모달 열림 여부
 * @param {Function} props.onClose 취소 버튼 클릭 시 호출되는 콜백
 * @param {Function} props.onConfirm 저장 버튼 클릭 시 호출되는 콜백
 * @param {string} [props.title="저장 확인"] 모달 제목
 * @param {string} [props.message="저장하시겠습니까?"] 확인 안내 문구
 * @returns {JSX.Element|null} 저장 확인 모달 또는 `null`
 */
const SaveConfirmModal = ({ isOpen, onClose, onConfirm, title = "저장 확인", message = "저장하시겠습니까?" }) => {
    // 닫힘 상태일 때는 DOM을 렌더링하지 않음
    if (!isOpen) return null;

    return (
        <ModalPortal>
        <div 
            className="save-confirm-modal-overlay"
            onClick={e => e.stopPropagation()}
            style={{
                position: 'fixed',
                inset: 0,
                backgroundColor: 'rgba(15, 23, 42, 0.45)',
                backdropFilter: 'blur(6px)',
                WebkitBackdropFilter: 'blur(6px)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                zIndex: 12000,
                            }}
        >
            <div style={{
                backgroundColor: 'white',
                borderRadius: '8px',
                padding: '24px',
                width: '320px',
                boxShadow: '0 4px 12px rgba(0, 0, 0, 0.15)',
                textAlign: 'center'
            }}>
                <div style={{ fontSize: '18px', fontWeight: 'bold', marginBottom: '16px', color: '#333' }}>
                    {title}
                </div>
                <div style={{ fontSize: '15px', color: '#666', marginBottom: '24px' }}>
                    {message}
                </div>
                <div style={{ display: 'flex', gap: '10px', justifyContent: 'center' }}>
                    <button 
                        onClick={onClose}
                        style={{
                            padding: '10px 20px',
                            borderRadius: '6px',
                            border: '1px solid #cbd5e1',
                            backgroundColor: '#fff',
                            color: '#475569',
                            cursor: 'pointer',
                            fontSize: '14px',
                            fontWeight: 'bold',
                            minWidth: '80px'
                        }}
                    >
                        취소
                    </button>
                    <button 
                        onClick={onConfirm}
                        style={{
                            padding: '10px 20px',
                            borderRadius: '6px',
                            border: 'none',
                            backgroundColor: '#003366',
                            color: '#fff',
                            cursor: 'pointer',
                            fontSize: '14px',
                            fontWeight: 'bold',
                            minWidth: '90px'
                        }}
                    >
                        💾 저장
                    </button>
                </div>
            </div>
        </div>
        </ModalPortal>
    );
};

export default SaveConfirmModal;
