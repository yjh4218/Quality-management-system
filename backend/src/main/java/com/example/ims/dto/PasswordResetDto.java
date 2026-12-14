package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * [기능 정의] 사용자 비밀번호 재설정(계정 확인·인증코드 발송/검증·재설정·관리자 초기화) 통합 DTO
 * [사용 위치] AuthController, AdminUserController 및 비밀번호 재설정/초기화 모달
 * [주의사항] maskedEmail/maskedPhone으로 개인정보 마스킹 노출, newPassword/resetToken은 보안 취급
 */
public class PasswordResetDto {

    /**
     * [기능 정의] 비밀번호 재설정 대상 계정 조회 요청 레코드
     * [사용 위치] AuthController (/api/auth/password-reset/check)
     * [주의사항] username 필수 입력
     */
    public record CheckUserRequest(
            /** 사용자 로그인 아이디 (필수) */
            @NotBlank(message = "아이디를 입력해주세요.")
            String username
    ) {}

    /**
     * [기능 정의] 비밀번호 재설정 대상 계정의 마스킹된 연락처 정보 응답 레코드
     * [사용 위치] CheckUserRequest 응답
     * [주의사항] 이메일/휴대폰 번호는 마스킹 처리된 문자열만 반환
     */
    public record CheckUserResponse(
            /** 사용자 로그인 아이디 */
            String username,
            /** 마스킹 처리된 이메일 주소 */
            String maskedEmail,
            /** 마스킹 처리된 휴대폰 번호 */
            String maskedPhone,
            /** 등록된 이메일 존재 여부 */
            boolean hasEmail,
            /** 등록된 휴대폰 존재 여부 */
            boolean hasPhone,
            /** 계정 잠금 여부 */
            boolean isLocked
    ) {}

    /**
     * [기능 정의] 인증코드(6자리) 발송 요청 레코드
     * [사용 위치] AuthController (/api/auth/password-reset/send-code)
     * [주의사항] method는 EMAIL 또는 PHONE만 허용
     */
    public record SendCodeRequest(
            /** 사용자 로그인 아이디 (필수) */
            @NotBlank(message = "아이디를 입력해주세요.")
            String username,
            /** 인증 수단 (EMAIL 또는 PHONE, 필수) */
            @NotBlank(message = "인증 수단(EMAIL 또는 PHONE)을 선택해주세요.")
            @Pattern(regexp = "EMAIL|PHONE", message = "인증 수단은 EMAIL 또는 PHONE이어야 합니다.")
            String method
    ) {}

    /**
     * [기능 정의] 수신한 6자리 인증코드 검증 요청 레코드
     * [사용 위치] AuthController (/api/auth/password-reset/verify-code)
     * [주의사항] code는 정확히 6자리 문자열
     */
    public record VerifyCodeRequest(
            /** 사용자 로그인 아이디 (필수) */
            @NotBlank(message = "아이디를 입력해주세요.")
            String username,
            /** 6자리 인증번호 (필수) */
            @NotBlank(message = "인증번호를 입력해주세요.")
            @Size(min = 6, max = 6, message = "인증번호는 6자리 숫자입니다.")
            String code
    ) {}

    /**
     * [기능 정의] 인증코드 검증 성공 시 발급되는 일회성 재설정 토큰 응답 레코드
     * [사용 위치] VerifyCodeRequest 응답
     * [주의사항] expiresInSeconds(초 단위) 내에 비밀번호 변경 확정 필요
     */
    public record VerifyCodeResponse(
            /** 일회성 비밀번호 재설정 토큰 (보안 필드) */
            String resetToken,
            /** 토큰 유효 시간 (초) */
            long expiresInSeconds
    ) {}

    /**
     * [기능 정의] 재설정 토큰 검증 후 신규 비밀번호 확정 요청 레코드
     * [사용 위치] AuthController (/api/auth/password-reset/confirm)
     * [주의사항] newPassword는 8~64자 제한 및 복잡도 정책 적용
     */
    public record ConfirmResetRequest(
            /** 사용자 로그인 아이디 (필수) */
            @NotBlank(message = "아이디를 입력해주세요.")
            String username,
            /** 검증 완료된 재설정 토큰 (필수) */
            @NotBlank(message = "인증 토큰이 유효하지 않습니다.")
            String resetToken,
            /** 변경할 새 비밀번호 (8~64자, 필수) */
            @NotBlank(message = "새 비밀번호를 입력해주세요.")
            @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하이어야 합니다.")
            String newPassword
    ) {}

    /**
     * [기능 정의] 관리자의 사용자 비밀번호 강제 초기화 요청 레코드
     * [사용 위치] AdminUserController (/api/admin/users/{id}/reset-password) 및 사용자 관리 모달
     * [주의사항] mode는 MANUAL(직접 지정) 또는 RANDOM_EMAIL(임시 비밀번호 메일 발송)
     */
    public record AdminPasswordResetRequest(
            /** 초기화 방식 (MANUAL 또는 RANDOM_EMAIL) */
            String mode, // MANUAL or RANDOM_EMAIL
            /** 수동 초기화 시 지정할 비밀번호 (보안 필드) */
            String newPassword,
            /** 비밀번호 복잡도 정책 우회 여부 */
            Boolean bypassPolicy
    ) {}
}

