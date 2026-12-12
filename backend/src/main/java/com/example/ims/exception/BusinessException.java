package com.example.ims.exception;

/**
 * [기능 정의] 비즈니스 규칙 위반 및 도메인 유효성 검증 실패 시 발생하는 표준 런타임 예외 클래스.
 * [주요 역할]
 * - 서비스 계층에서 업무 규칙 위반을 알릴 때 사용하며, {@link GlobalExceptionHandler}를 통해 HTTP 400 Bad Request 응답으로 변환됩니다.
 * [트랜잭션/보안/성능 정책]
 * - Unchecked 예외({@link RuntimeException})를 상속하여 Spring 선언적 트랜잭션(`@Transactional`)의 기본 롤백 대상이 됩니다.
 * - 내부 시스템 정보 노출 없이 사용자 친화적인 오류 메시지만 전달합니다.
 * [연관 컴포넌트] {@link GlobalExceptionHandler}
 */
public class BusinessException extends RuntimeException {

    /**
     * 오류 메시지를 지정하여 BusinessException을 생성합니다.
     *
     * @param message 클라이언트에 전달할 비즈니스 오류 메시지
     */
    public BusinessException(String message) {
        super(message);
    }

    /**
     * 오류 메시지와 원인 예외를 지정하여 BusinessException을 생성합니다.
     *
     * @param message 클라이언트에 전달할 비즈니스 오류 메시지
     * @param cause 원인이 된 하위 예외
     */
    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}
