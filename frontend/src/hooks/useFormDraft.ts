/**
 * @fileoverview 폼 입력 데이터 자동 임시저장(Autosave) 및 복원 훅
 * @description 사용자 입력 폼 데이터를 `localStorage`(`qms_draft_<draftKey>`)에 디바운스 저장하고,
 * 재진입 시 이전 작성본 존재 여부 확인·복원·삭제 기능을 제공합니다.
 */

import React, { useState, useEffect, useRef, useCallback } from 'react';

/**
 * 폼 자동 임시저장(Autosave) 및 복원 훅
 *
 * @description 초기 마운트 및 복원 직후의 불필요한 재저장을 건너뛰며, `debounceMs` 간격으로
 * `localStorage`에 `{ savedAt, data }` 페이로드를 기록합니다.
 * @param {string} draftKey - 고유 임시저장 키 (예: `'draft_product_new'`, `'draft_claim_new'`)
 * @param {Object} formData - 현재 폼 상태 객체
 * @param {Function} setFormData - 상태 갱신 함수
 * @param {Object} [options={}] - 추가 옵션
 * @param {number} [options.debounceMs=1500] - 자동 저장 디바운스 지연 시간(ms)
 * @param {boolean} [options.enabled=true] - 임시저장 활성화 여부
 * @returns {{ hasDraft: boolean, draftSavedAt: string|null, restoreDraft: Function, clearDraft: Function }}
 * 임시저장 존재 여부, 마지막 저장 시각, 복원 함수, 삭제 함수
 */
export const useFormDraft = (draftKey: string | null | undefined, formData: any, setFormData: (data: any) => void, options: { enabled?: boolean; debounceMs?: number; [key: string]: any } = {}) => {
    const { debounceMs = 1500, enabled = true } = options;
    // 임시저장 존재 여부, 저장 시각 및 초기 마운트/복원 직후 재저장 스킵 플래그
    const [hasDraft, setHasDraft] = useState(false);
    const [draftSavedAt, setDraftSavedAt] = useState(null);
    const isInitialMount = useRef(true);
    const isRestoring = useRef(false);

    const storageKey = `qms_draft_${draftKey}`;

    // 초기 마운트 시 저장된 임시저장본 확인
    useEffect(() => {
        if (!enabled || !draftKey) return;
        try {
            const raw = localStorage.getItem(storageKey);
            if (raw) {
                const parsed = JSON.parse(raw);
                if (parsed && parsed.data && parsed.savedAt) {
                    setHasDraft(true);
                    setDraftSavedAt(new Date(parsed.savedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }));
                }
            }
        } catch (e) {
            console.error('Draft check failed', e);
        }
    }, [draftKey, enabled, storageKey]);

    // 폼 데이터 변경 시 디바운스 자동 저장
    useEffect(() => {
        if (!enabled || !draftKey) return;
        if (isInitialMount.current) {
            isInitialMount.current = false;
            return;
        }
        if (isRestoring.current) {
            isRestoring.current = false;
            return;
        }

        // 비어있는 초기 상태는 저장하지 않음
        const isEmpty = !formData || Object.keys(formData).length === 0;
        if (isEmpty) return;

        const timer = setTimeout(() => {
            try {
                const payload = {
                    savedAt: new Date().toISOString(),
                    data: formData
                };
                localStorage.setItem(storageKey, JSON.stringify(payload));
                setDraftSavedAt(new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }));
            } catch (e) {
                console.error('Failed to autosave draft', e);
            }
        }, debounceMs);

        return () => clearTimeout(timer);
    }, [formData, draftKey, enabled, storageKey, debounceMs]);

    // 임시저장 데이터 복원 (복원 직후 auto-save 1회 스킵 플래그 활성화)
    const restoreDraft = useCallback(() => {
        try {
            const raw = localStorage.getItem(storageKey);
            if (raw) {
                const parsed = JSON.parse(raw);
                if (parsed && parsed.data) {
                    // 복원 setFormData로 인한 불필요한 재저장 방지
                    isRestoring.current = true;
                    setFormData(prev => ({
                        ...prev,
                        ...parsed.data
                    }));
                    setHasDraft(false);
                    return true;
                }
            }
        } catch (e) {
            console.error('Draft restore failed', e);
        }
        return false;
    }, [storageKey, setFormData]);

    // 임시저장 데이터 삭제
    const clearDraft = useCallback(() => {
        try {
            localStorage.removeItem(storageKey);
            setHasDraft(false);
            setDraftSavedAt(null);
        } catch (e) {
            console.error('Draft clear failed', e);
        }
    }, [storageKey]);

    return {
        hasDraft,
        draftSavedAt,
        restoreDraft,
        clearDraft
    };
};

export default useFormDraft;
