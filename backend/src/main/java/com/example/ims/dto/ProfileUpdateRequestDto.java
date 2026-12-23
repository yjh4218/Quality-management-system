package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * [기능 정의] 로그인 사용자 본인 프로필(이름/회사/부서/직위) 수정 요청 DTO
 * [사용 위치] AuthController (PUT /api/auth/profile) 및 내 정보 수정 모달
 * [주의사항] name은 필수 입력 항목
 */
public record ProfileUpdateRequestDto(
    /** 사용자 성명 (필수) */
    @NotBlank(message = "이름은 필수 입력 항목입니다.")
    String name,
    
    /** 소속 회사명 */
    String companyName,
    
    /** 소속 부서명 */
    /* 부서는 관리자만 바꾸므로 필수로 받지 않는다(부서가 없는 사용자도 저장할 수 있어야 한다). */
    String department,
    
    /** 직위/직책 */
    String position
) {}
