package com.example.ims.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * [기능 정의] 신규 사용자 회원가입 신청 요청 DTO
 * [사용 위치] AuthController (POST /api/auth/register) 및 로그인 화면 회원가입 모달
 * [주의사항] password는 영문·숫자·특수기호 포함 8~64자 보안 필드, 협력 제조사 가입 시 companyCode/inviteToken 검증
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record RegisterRequestDto(
    /** 사용자 로그인 아이디 (4~20자, 필수) */
    @NotBlank(message = "아이디는 필수입니다.")
    @Size(min = 4, max = 20, message = "아이디는 4~20자 사이여야 합니다.")
    String username,

    /** 비밀번호 (영문/숫자/특수기호 포함 8~64자, 필수, 보안 필드) */
    @NotBlank(message = "비밀번호는 필수입니다.")
    @jakarta.validation.constraints.Pattern(
        regexp = "^(?=.*[a-zA-Z])(?=.*[0-9])(?=.*[!@#$%^&*()_+={}\\[\\]:;\"'<>,.?/\\\\|~`]).{8,64}$",
        message = "비밀번호는 영문, 숫자, 특수기호를 포함하여 8~64자리로 입력해주세요."
    )
    String password,

    /** 사용자 성명 (필수) */
    @NotBlank(message = "이름은 필수입니다.")
    String name,

    /** 소속 회사명 (본사 또는 제조사명, 필수) */
    @NotBlank(message = "소속 회사는 필수입니다.")
    String companyName,

    /** 소속 부서명 (필수) */
    @NotBlank(message = "부서는 필수입니다.")
    String department,

    /** 연락처 전화번호 (필수) */
    @NotBlank(message = "연락처는 필수입니다.")
    String phone,

    /** 이메일 주소 (이메일 형식 검증, 필수) */
    @NotBlank(message = "이메일은 필수입니다.")
    @Email(message = "유효한 이메일 형식이 아닙니다.")
    String email,

    /** 가입 회사 구분 (HEADQUARTERS / MANUFACTURER) */
    String companyType,
    /** 협력 제조사 식별 코드 (제조사 가입 시 검증용) */
    String companyCode,
    /** 제조사 초대 링크 토큰 (초대 가입 시 사용) */
    String inviteToken
) {}
