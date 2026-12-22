package com.example.ims.service;

import java.util.List;

/**
 * <p>이메일 실제 전송 추상화 인터페이스.</p>
 * <ul>
 *   <li>[기능 정의] 단건 및 다건(Batch) 이메일 발송과 발송기 설정 활성화 여부 확인 계약을 정의합니다.</li>
 *   <li>[주요 역할] SMTP, Resend API 등 구체적인 메일 발송 구현체를 {@link EmailService}로부터 분리합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 기본 {@code sendBatch}는 단건 순차 발송을 제공하며, 구현체에서 배치 API 최적화 오버라이드가 가능합니다.</li>
 *   <li>[연관 컴포넌트] {@link EmailService}</li>
 * </ul>
 */
public interface EmailSender {
    /**
     * 일괄 이메일 발송용 단건 항목 레코드.
     *
     * @param to      수신자 이메일 주소
     * @param subject 이메일 제목
     * @param body    이메일 본문 (HTML 또는 텍스트)
     */
    record EmailBatchItem(String to, String subject, String body) {}

    /**
     * 단일 이메일을 발송합니다.
     *
     * @param to      수신자 이메일 주소
     * @param subject 이메일 제목
     * @param body    이메일 본문
     * @throws Exception 발송 중 네트워크 또는 API 오류 발생 시
     */
    void send(String to, String subject, String body) throws Exception;

    /**
     * 여러 이메일 항목을 일괄 발송합니다.
     *
     * @param items 발송할 이메일 항목 목록
     * @throws Exception 발송 중 오류 발생 시
     */
    default void sendBatch(List<EmailBatchItem> items) throws Exception {
        if (items == null || items.isEmpty()) return;
        for (EmailBatchItem item : items) {
            if (item != null) {
                send(item.to(), item.subject(), item.body());
            }
        }
    }

    /**
     * 이메일 발송기가 정상적으로 설정(API 키/SMTP 등)되어 있는지 여부를 반환합니다.
     *
     * @return 설정 완료 여부
     */
    boolean isConfigured();

    /** 인증번호처럼 본인만 받아야 하는 메일. 다른 주소로 대신 보내면 안 된다. */
    default void sendSecret(String to, String subject, String body) throws Exception {
        send(to, subject, body);
    }
}
