import React, { useState, useEffect, useCallback } from 'react';
import html2canvas from 'html2canvas';
import { toast } from 'react-toastify';
import { submitFeedback } from '../../api';
import { compressImageToWebP } from '../../utils/imageCompressor';
import ModalPortal from './ModalPortal';

/**
 * @fileoverview 화면 자동 캡처 및 개선 제안(피드백) 제출 모달 컴포넌트
 * @description 버튼 클릭 시 `html2canvas`로 현재 화면(`document.body`, `data-feedback-ignore="true"` 제외)을 자동 캡처하고 WebP로 압축(`compressImageToWebP`)하여 미리보기하며, 클립보드 `Ctrl+V` 붙여넣기 및 파일 첨부도 지원합니다.
 *              모달은 `ModalPortal`을 통해 `document.body`에 렌더링됩니다.
 *              Tailwind CSS 미사용 (`index.css` 클래스 및 인라인 `style` 전용).
 * @api submitFeedback (`POST /api/feedback` 계열 FormData 전송)
 * @related ModalPortal, compressImageToWebP
 */

// 실행 환경(LOCAL/PROD) 판별 헬퍼
const detectEnvironment = () => {
    if (typeof window === 'undefined') return 'PROD';
    const host = window.location.hostname || '';
    return (host === 'localhost' || host === '127.0.0.1' || host.startsWith('192.168.')) ? 'LOCAL' : 'PROD';
};

/**
 * 화면 캡처 및 개선 제안 모달 컴포넌트
 * @param {Object} props
 * @param {string} [props.currentPageTitle=''] - 현재 활성 페이지 제목 (전송 시 `screenName`으로 사용)
 * @param {boolean} [props.embeddedInStack=false] - 플로팅 스택 내부 임베드 여부 (`position: static` 적용)
 * @param {boolean} [props.headerMode=false] - 탭 헤더 툴바 버튼 모드 여부
 * @returns {JSX.Element} 개선 제안 트리거 버튼 및 캡처 모달
 */
const FeedbackCaptureModal = ({ currentPageTitle = '', embeddedInStack = false, headerMode = false }) => {
    // 모달 열림·캡처중·제출중 상태 및 피드백 입력값/스크린샷/미리보기 URL 상태
    const [isOpen, setIsOpen] = useState(false);
    const [capturing, setCapturing] = useState(false);
    const [submitting, setSubmitting] = useState(false);
    const [description, setDescription] = useState('');
    const [severity, setSeverity] = useState('MEDIUM');
    const [screenshotFile, setScreenshotFile] = useState(null);
    const [previewUrl, setPreviewUrl] = useState('');
    const [captureError, setCaptureError] = useState('');
    const [isMobile, setIsMobile] = useState(() => typeof window !== 'undefined' && window.innerWidth < 768);

    useEffect(() => {
        const onResize = () => setIsMobile(window.innerWidth < 768);
        window.addEventListener('resize', onResize);
        return () => window.removeEventListener('resize', onResize);
    }, []);

    useEffect(() => {
        return () => {
            if (previewUrl) URL.revokeObjectURL(previewUrl);
        };
    }, [previewUrl]);

    /**
     * 전달받은 이미지 파일을 WebP로 압축하고 기존 ObjectURL을 정리한 뒤 미리보기 URL을 갱신합니다.
     * @param {File} rawFile - 원본 이미지 파일
     */
    const applyImageFile = useCallback(async (rawFile) => {
        if (!rawFile || !rawFile.type?.startsWith('image/')) return;
        try {
            // 1. WebP 압축 시도 후 기존 blob URL 해제 및 새 미리보기 생성
            const optimized = await compressImageToWebP(rawFile);
            setScreenshotFile(optimized);
            setPreviewUrl((prev) => {
                if (prev) URL.revokeObjectURL(prev);
                return URL.createObjectURL(optimized);
            });
            setCaptureError('');
        } catch (err) {
            // 2. 압축 실패 시 원본 파일 그대로 미리보기 연결
            setScreenshotFile(rawFile);
            setPreviewUrl((prev) => {
                if (prev) URL.revokeObjectURL(prev);
                return URL.createObjectURL(rawFile);
            });
        }
    }, []);

    /**
     * 현재 화면을 html2canvas로 캡처(피드백 모달/버튼 제외)한 뒤 모달을 엽니다.
     */
    const handleOpenAndCapture = async () => {
        setCapturing(true);
        setCaptureError('');
        try {
            // 1. data-feedback-ignore 요소 제외 후 document.body 캡처
            const canvas = await html2canvas(document.body, {
                useCORS: true,
                logging: false,
                scale: Math.min(window.devicePixelRatio || 1, 1.5),
                ignoreElements: (el) => el?.dataset?.feedbackIgnore === 'true'
            });
            // 2. PNG Blob 변환 및 WebP 압축 적용
            const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/png'));
            if (blob) {
                const rawFile = new File([blob], `feedback_${Date.now()}.png`, { type: 'image/png' });
                await applyImageFile(rawFile);
            } else {
                setCaptureError('자동 화면 캡처 생성에 실패했습니다. Ctrl+V 또는 파일 첨부를 이용해 주세요.');
            }
        } catch (err) {
            // 3. 캡처 실패 시에도 모달은 열어 수동 첨부(Ctrl+V/파일 선택) 가능하게 유지
            console.warn('html2canvas capture failed, opening modal with fallback:', err);
            setCaptureError('자동 화면 캡처를 건너뛰었습니다. Ctrl+V 붙여넣기 또는 파일 선택으로 이미지를 첨부할 수 있습니다.');
        } finally {
            setCapturing(false);
            setIsOpen(true);
        }
    };

    const handlePaste = useCallback(async (e) => {
        if (!isOpen) return;
        const items = e.clipboardData?.items;
        if (!items) return;
        for (let i = 0; i < items.length; i++) {
            if (items[i].type.startsWith('image/')) {
                const file = items[i].getAsFile();
                if (file) {
                    e.preventDefault();
                    await applyImageFile(file);
                    toast.info('클립보드 이미지가 첨부되었습니다.');
                    break;
                }
            }
        }
    }, [isOpen, applyImageFile]);

    useEffect(() => {
        if (!isOpen) return;
        window.addEventListener('paste', handlePaste);
        return () => window.removeEventListener('paste', handlePaste);
    }, [isOpen, handlePaste]);

    const handleClose = () => {
        setIsOpen(false);
        setDescription('');
        setSeverity('MEDIUM');
        setScreenshotFile(null);
        setCaptureError('');
        setPreviewUrl((prev) => {
            if (prev) URL.revokeObjectURL(prev);
            return '';
        });
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!description.trim()) {
            toast.warning('개선 요청 내용을 입력해 주세요.');
            return;
        }
        setSubmitting(true);
        try {
            const formData = new FormData();
            formData.append('screenName', currentPageTitle || window.__QMS_ACTIVE_PAGE__ || window.location.pathname || '화면 개선 제안');
            formData.append('url', window.location.href);
            formData.append('description', description.trim());
            formData.append('severity', severity);
            formData.append('environment', detectEnvironment());
            formData.append('steps', `[화면 개선 제안]\n경로: ${window.location.href}\n메뉴: ${currentPageTitle || window.__QMS_ACTIVE_PAGE__ || '-'}`);
            if (screenshotFile) {
                formData.append('file', screenshotFile);
            }
            await submitFeedback(formData);
            toast.success('💡 개선 제안이 관리자에게 전달되었습니다. 감사합니다!');
            handleClose();
        } catch (err) {
            console.error('Feedback submit failed:', err);
            toast.error('개선 제안 전송 중 오류가 발생했습니다.');
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <>
            {/* 상단 헤더 또는 우측 하단 개선 제안 버튼 */}
            <button
                type="button"
                className={headerMode ? 'tab-header-tool-btn' : 'floating-feedback-trigger'}
                data-feedback-ignore="true"
                onClick={handleOpenAndCapture}
                disabled={capturing}
                title="현재 화면 캡처 후 개선 제안 보내기"
                style={headerMode ? {
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '4px',
                    padding: '4px 10px',
                    borderRadius: '6px',
                    border: '1px solid #cbd5e1',
                    backgroundColor: '#f8fafc',
                    color: '#1e293b',
                    fontSize: '12px',
                    fontWeight: 700,
                    whiteSpace: 'nowrap',
                    flexShrink: 0,
                    cursor: capturing ? 'wait' : 'pointer',
                    height: '28px'
                } : {
                    ...(embeddedInStack ? { position: 'static' } : {
                        position: 'fixed',
                        right: isMobile ? '14px' : '22px',
                        bottom: isMobile ? '70px' : '22px',
                        zIndex: 2500
                    }),
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    padding: isMobile ? '9px 11px' : '10px 16px',
                    borderRadius: '9999px',
                    border: '1px solid rgba(99, 102, 241, 0.35)',
                    background: 'linear-gradient(135deg, #1e293b 0%, #312e81 100%)',
                    color: '#ffffff',
                    fontSize: '13px',
                    fontWeight: 700,
                    whiteSpace: 'nowrap',
                    flexShrink: 0,
                    cursor: capturing ? 'wait' : 'pointer',
                    boxShadow: '0 8px 20px rgba(15, 23, 42, 0.25)'
                }}
            >
                <span>{capturing ? '📸' : '💬'}</span>
                {!isMobile && <span>{capturing ? '캡처 중...' : '개선 제안'}</span>}
            </button>

            {/* 개선 제안 모달 */}
            {isOpen && (
                <ModalPortal>
                <div
                    data-feedback-ignore="true"
                    className="modal-overlay"
                    style={{ zIndex: 9500 }}
                    onClick={(e) => e.target === e.currentTarget && handleClose()}
                >
                    <div
                        style={{
                            background: '#ffffff',
                            borderRadius: '14px',
                            width: isMobile ? '100%' : '680px',
                            maxWidth: '96vw',
                            maxHeight: '92vh',
                            display: 'flex',
                            flexDirection: 'column',
                            overflow: 'hidden',
                            boxShadow: '0 25px 50px -12px rgba(0, 0, 0, 0.3)'
                        }}
                        onClick={(e) => e.stopPropagation()}
                    >
                        <div style={{
                            padding: '14px 20px',
                            background: '#0f172a',
                            color: '#ffffff',
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between'
                        }}>
                            <div>
                                <h3 style={{ margin: 0, fontSize: '16px', fontWeight: 800 }}>💬 화면 개선 제안 (관리자 전용 열람)</h3>
                                <div style={{ fontSize: '11.5px', color: '#cbd5e1', marginTop: '2px' }}>
                                    대상 화면: {currentPageTitle || window.__QMS_ACTIVE_PAGE__ || window.location.pathname} ({detectEnvironment()})
                                </div>
                            </div>
                            <button
                                type="button"
                                onClick={handleClose}
                                style={{ background: 'transparent', border: 'none', color: '#cbd5e1', fontSize: '20px', cursor: 'pointer' }}
                            >
                                ✕
                            </button>
                        </div>

                        <form onSubmit={handleSubmit} style={{ padding: '18px 20px', overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: '14px' }}>
                            <div>
                                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '6px' }}>
                                    <label style={{ fontSize: '12.5px', fontWeight: 700, color: '#334155' }}>
                                        📸 화면 캡처 미리보기 (Ctrl+V 붙여넣기 또는 파일 변경 가능)
                                    </label>
                                    <div style={{ display: 'flex', gap: '6px' }}>
                                        <label style={{
                                            padding: '4px 10px',
                                            borderRadius: '6px',
                                            border: '1px solid #cbd5e1',
                                            background: '#f8fafc',
                                            fontSize: '11.5px',
                                            fontWeight: 600,
                                            cursor: 'pointer',
                                            color: '#334155'
                                        }}>
                                            파일 선택
                                            <input
                                                type="file"
                                                accept="image/*"
                                                style={{ display: 'none' }}
                                                onChange={(e) => e.target.files?.[0] && applyImageFile(e.target.files[0])}
                                            />
                                        </label>
                                        {previewUrl && (
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    setScreenshotFile(null);
                                                    setPreviewUrl((prev) => { if (prev) URL.revokeObjectURL(prev); return ''; });
                                                }}
                                                style={{ padding: '4px 10px', borderRadius: '6px', border: '1px solid #fecaca', background: '#fff1f2', color: '#be123c', fontSize: '11.5px', fontWeight: 600, cursor: 'pointer' }}
                                            >
                                                제거
                                            </button>
                                        )}
                                    </div>
                                </div>

                                {captureError && (
                                    <div style={{ padding: '8px 10px', borderRadius: '6px', background: '#fffbeb', border: '1px solid #fde68a', color: '#b45309', fontSize: '12px', marginBottom: '6px' }}>
                                        {captureError}
                                    </div>
                                )}

                                {previewUrl ? (
                                    <div style={{ border: '1px solid #e2e8f0', borderRadius: '8px', overflow: 'hidden', background: '#f8fafc', maxHeight: '220px', display: 'flex', justifyContent: 'center' }}>
                                        <img src={previewUrl} alt="화면 캡처 미리보기" style={{ maxWidth: '100%', maxHeight: '220px', objectFit: 'contain' }} />
                                    </div>
                                ) : (
                                    <div style={{ padding: '24px', borderRadius: '8px', border: '1px dashed #cbd5e1', textAlign: 'center', color: '#64748b', fontSize: '12px', background: '#f8fafc' }}>
                                        첨부된 캡처 이미지가 없습니다. (Ctrl+V로 붙여넣거나 파일 선택을 눌러 첨부할 수 있습니다)
                                    </div>
                                )}
                            </div>

                            <div>
                                <label style={{ display: 'block', fontSize: '12.5px', fontWeight: 700, color: '#334155', marginBottom: '6px' }}>
                                    우선순위
                                </label>
                                <select
                                    value={severity}
                                    onChange={(e) => setSeverity(e.target.value)}
                                    style={{ width: '100%', padding: '8px 10px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '13px', background: '#fff' }}
                                >
                                    <option value="LOW">낮음 (단순 UX 건의)</option>
                                    <option value="MEDIUM">보통 (업무 효율 개선)</option>
                                    <option value="HIGH">높음 (중요 기능 불편/개선 필요)</option>
                                </select>
                            </div>

                            <div>
                                <label style={{ display: 'block', fontSize: '12.5px', fontWeight: 700, color: '#334155', marginBottom: '6px' }}>
                                    개선이 필요한 내용 <span style={{ color: '#dc2626' }}>*</span>
                                </label>
                                <textarea
                                    rows={4}
                                    value={description}
                                    onChange={(e) => setDescription(e.target.value)}
                                    placeholder="불편한 점이나 개선되었으면 하는 기능을 구체적으로 작성해 주세요."
                                    required
                                    style={{ width: '100%', padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '13px', resize: 'vertical', boxSizing: 'border-box' }}
                                />
                            </div>

                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', paddingTop: '8px', borderTop: '1px solid #e2e8f0' }}>
                                <button
                                    type="button"
                                    onClick={handleClose}
                                    style={{ padding: '8px 16px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', color: '#475569', fontSize: '13px', fontWeight: 600, cursor: 'pointer' }}
                                >
                                    취소
                                </button>
                                <button
                                    type="submit"
                                    disabled={submitting}
                                    style={{ padding: '8px 20px', borderRadius: '8px', border: 'none', background: '#2563eb', color: '#ffffff', fontSize: '13px', fontWeight: 700, cursor: submitting ? 'wait' : 'pointer' }}
                                >
                                    {submitting ? '전송 중...' : '개선 제안 제출'}
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
                </ModalPortal>
            )}
        </>
    );
};

export default FeedbackCaptureModal;
