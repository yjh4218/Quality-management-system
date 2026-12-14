package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

/**
 * [기능 정의] 회원가입 전 소속 구분(HQ/MANUFACTURER) 및 회사 식별코드 인증 요청 DTO
 * [사용 위치] AuthController (POST /api/auth/verify-company) 및 회원가입 모달
 * [주의사항] 비로그인 전체 제조사 목록 노출을 차단하고 코드 검증된 단일 회사·부서만 반환하기 위해 사용
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VerifyCompanyRequestDto(
        /** 소속 구분 (HQ: 본사, MANUFACTURER: 협력 제조사, 필수) */
        @NotBlank(message = "소속 구분은 필수입니다.")
        String type,
        /** 협력 제조사 식별 코드 */
        String companyCode,
        /** 제조사 초대 링크 토큰 */
        String inviteToken
) {}
