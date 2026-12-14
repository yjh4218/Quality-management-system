package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 비밀번호 찾기(본인 확인 후 임시 비밀번호 이메일 발급) 요청 DTO
 * [사용 위치] AuthController (/api/auth/find-password) 및 로그인 화면 비밀번호 찾기 모달
 * [주의사항] username, name, email 모두 필수이며 등록 사용자 정보와 일치해야 발급됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record FindPasswordRequestDto(
    /** 사용자 로그인 아이디 (필수) */
    @NotBlank(message = "아이디를 입력해주세요.")
    String username,

    /** 사용자 성명 (필수) */
    @NotBlank(message = "이름을 입력해주세요.")
    String name,

    /** 등록된 이메일 주소 (이메일 형식 검증, 필수) */
    @NotBlank(message = "이메일을 입력해주세요.")
    @Email(message = "유효한 이메일 형식이 아닙니다.")
    String email
) {}
