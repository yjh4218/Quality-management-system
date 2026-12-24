package com.example.ims.exception;

import java.util.List;

/** 메일 수신자 확인에 걸린 경우. 주소는 응답에만 담고 예외 메시지에는 넣지 않는다. */
public class RecipientException extends RuntimeException {

    private final boolean rejected;
    private final List<String> emails;

    public RecipientException(boolean rejected, List<String> emails) {
        super(rejected ? "다른 제조사의 담당자 주소로는 보낼 수 없습니다."
                : "등록된 담당자가 아닌 주소가 있습니다. 확인 후 사유를 입력해 주세요.");
        this.rejected = rejected;
        this.emails = emails;
    }

    public boolean isRejected() {
        return rejected;
    }

    public List<String> getEmails() {
        return emails;
    }
}
