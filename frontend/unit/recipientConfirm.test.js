import { describe, it, expect } from 'vitest';
import { confirmRecipients, isRecipientWarning, setRecipientDialog } from '../src/utils/recipientConfirm';

describe('수신자 확인', () => {
    it('409 수신자 경고만 골라낸다', () => {
        expect(isRecipientWarning({ response: { status: 409, data: { code: 'UNREGISTERED_RECIPIENTS' } } })).toBe(true);
        expect(isRecipientWarning({ response: { status: 409, data: {} } })).toBe(false);
    });

    it('사유를 입력하면 주소와 함께 담고, 취소하면 null 이다', async () => {
        setRecipientDialog(async () => '담당자 변경');
        expect(JSON.parse(decodeURIComponent(await confirmRecipients(['a@b.test']))))
            .toEqual({ reason: '담당자 변경', emails: ['a@b.test'] });
        setRecipientDialog(async () => null);
        expect(await confirmRecipients(['a@b.test'])).toBeNull();
    });
});
