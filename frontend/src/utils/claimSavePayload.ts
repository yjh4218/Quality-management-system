type ClaimFields = Record<string, any>;

const DATE_FIELDS = ['receiptDate', 'expectedRetrievalDate', 'recallDate', 'qualityReceivedDate', 'terminationDate', 'mfrRecallDate', 'mfrTerminationDate'];
// 화면에서 비우면 지우는 날짜. 종결일은 종결 취소로만 지운다.
const CLEARABLE_DATE_FIELDS = ['expectedRetrievalDate', 'recallDate', 'qualityReceivedDate', 'mfrRecallDate'];

/** 클레임 저장 요청을 만든다. 저장 버튼과 메일 공유의 사전 저장이 함께 쓴다. */
export function buildClaimSavePayload<T extends ClaimFields>(claim: ClaimFields | null | undefined, formData: T) {
    const payload: ClaimFields = {
        ...formData,
        // 저장돼 있던 종결일을 비웠으면 종결 취소로 보낸다
        cancelTermination: Boolean(claim?.terminationDate && !formData.terminationDate),
        cancelMfrTermination: Boolean(claim?.mfrTerminationDate && !formData.mfrTerminationDate),
        clearedDates: CLEARABLE_DATE_FIELDS.filter(field => claim?.[field] && formData[field] === '')
    };
    DATE_FIELDS.forEach(field => {
        if (payload[field] === '') payload[field] = null;
    });
    return payload as T & { cancelTermination: boolean; cancelMfrTermination: boolean; clearedDates: string[] };
}

export function isCancelReasonMissing(payload: ClaimFields): boolean {
    return Boolean((payload.cancelTermination && !payload.terminationCancelReason?.trim())
        || (payload.cancelMfrTermination && !payload.mfrTerminationCancelReason?.trim()));
}
