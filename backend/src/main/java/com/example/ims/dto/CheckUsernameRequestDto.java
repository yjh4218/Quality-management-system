package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 회원가입 시 로그인 아이디 중복 여부 확인 요청 DTO
 * [사용 위치] AuthController (/api/auth/check-username) 및 회원가입 모달
 * [주의사항] username은 필수 입력이며 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record CheckUsernameRequestDto(
    /** 중복 확인할 사용자 로그인 아이디 (필수) */
    @NotBlank(message = "아이디를 입력해주세요.")
    String username
) {}
