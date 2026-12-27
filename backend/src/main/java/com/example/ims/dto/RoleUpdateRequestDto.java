package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 사용자 계정의 역할(Role) 변경 요청 DTO
 * [사용 위치] AdminUserController (PUT /api/admin/users/{id}/role) 및 사용자 관리 화면
 * [주의사항] role은 ROLE_ADMIN, ROLE_USER, ROLE_MANUFACTURER 등 역할 키 필수 입력
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record RoleUpdateRequestDto(
    /** 변경할 역할 키 (필수) */
    @NotBlank(message = "변경할 권한(role)은 필수 입력 항목입니다.")
    String role,

    /** 계정별 권한 항목이 있는 계정의 처리: KEEP(유지) 또는 DELETE(삭제) */
    @jakarta.validation.constraints.Pattern(regexp = "KEEP|DELETE")
    String overrides
) {}
