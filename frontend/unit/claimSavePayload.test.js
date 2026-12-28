import { describe, expect, it } from 'vitest';
import { buildClaimSavePayload, isCancelReasonMissing } from '../src/utils/claimSavePayload';

const stored = { qualityReceivedDate: '2026-01-02', mfrRecallDate: '2026-01-03', terminationDate: '2026-01-04' };

describe('buildClaimSavePayload', () => {
    it('저장돼 있던 날짜를 비우면 지울 항목으로 보낸다', () => {
        const payload = buildClaimSavePayload(stored, { qualityReceivedDate: '', mfrRecallDate: '2026-01-03', terminationDate: '2026-01-04' });
        expect(payload.clearedDates).toEqual(['qualityReceivedDate']);
        expect(payload.qualityReceivedDate).toBeNull();
        expect(payload.cancelTermination).toBe(false);
    });

    it('화면에 없는 항목과 원래 빈 항목은 지우지 않는다', () => {
        expect(buildClaimSavePayload(stored, {}).clearedDates).toEqual([]);
        expect(buildClaimSavePayload({}, { mfrRecallDate: '' }).clearedDates).toEqual([]);
    });

    it('종결일을 비우면 종결 취소와 사유가 필요하다', () => {
        const payload = buildClaimSavePayload(stored, { terminationDate: '', terminationCancelReason: ' ' });
        expect(payload.cancelTermination).toBe(true);
        expect(payload.clearedDates).toEqual([]);
        expect(isCancelReasonMissing(payload)).toBe(true);
        expect(isCancelReasonMissing({ ...payload, terminationCancelReason: '재조사' })).toBe(false);
    });
});
