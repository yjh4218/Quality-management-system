package com.example.ims.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * SMS 문자 인증 발송 서비스 인터페이스
 *
 * <p><b>[기능 정의]</b><br>
 * 비밀번호 재설정 등 본인인증 흐름에서 휴대폰 번호로 6자리 인증코드를 발송하는 추상화 계층입니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>수신 번호 및 6자리 인증번호 전달 규격 정의({@link #sendVerificationCode})</li>
 *   <li>기본 구현체({@link DefaultSmsService})를 통한 연동 전에는 발송 실패({@code false}) 반환</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>외부 SMS 게이트웨이(Aligo, CoolSMS, Twilio 등) 연동 전 단계에서는 인증번호를 보내지 않고 실패를 반환합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link PasswordResetService}
 */
public interface SmsService {
    /**
     * 지정된 수신 번호로 6자리 본인확인 인증번호 SMS를 발송합니다.
     * @param toPhoneNumber 수신자 휴대폰 번호 (예: 010-1234-5678)
     * @param verificationCode 6자리 인증번호
     * @return 발송 성공 여부
     */
    boolean sendVerificationCode(String toPhoneNumber, String verificationCode);
}

/**
 * {@link SmsService}의 기본 시뮬레이션 구현체
 *
 * <p>외부 SMS 통신사 API 연동 전 환경에서 아무것도 보내지 않고 {@code false}를 반환합니다.
 */
@Slf4j
@Service
class DefaultSmsService implements SmsService {

    @Override
    public boolean sendVerificationCode(String toPhoneNumber, String verificationCode) {
        // 문자 발송 연동 전: 아무것도 보내지 않으며, 번호와 인증코드는 로그에 남기지 않습니다.
        log.warn("[SMS-SERVICE] SMS 발송이 연동되지 않아 인증번호를 보내지 않았습니다.");
        return false;
    }
}

