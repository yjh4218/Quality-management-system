package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

/**
 * 회원가입 전 소속 구분(HQ / MANUFACTURER) 및 회사 식별코드 인증 요청 DTO.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VerifyCompanyRequestDto(
        @NotBlank(message = "소속 구분은 필수입니다.")
        String type,
        String companyCode,
        String inviteToken
) {}
