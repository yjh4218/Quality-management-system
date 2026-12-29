type RecipientDialog = (emails: string[]) => Promise<boolean>;

// 등록 담당자가 아닌 수신자 확인. api 인터셉터가 묻고 경고창(RecipientWarningDialog)이 답한다.
export const RECIPIENT_HEADER = 'X-Recipient-Confirm';

let ask = null;

/** 경고창을 연결한다. handler(emails) 는 사유 문자열(취소면 null)로 끝나는 Promise 를 돌려준다. */
export const setRecipientDialog = (handler: RecipientDialog | null): void => { ask = handler; };

export const isRecipientWarning = (error: any): boolean =>
    error?.response?.status === 409 && error.response.data?.code === 'UNREGISTERED_RECIPIENTS';

/** 확인을 받으면 요청에 붙일 헤더 값을, 취소하면 null 을 돌려준다. */
export const confirmRecipients = async (emails: string[]): Promise<string> => {
    const reason = ask ? await ask(emails) : null;
    return reason ? encodeURIComponent(JSON.stringify({ reason, emails })) : null;
};
