package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.ApiResponse;
import com.example.ims.entity.ManufacturerInviteToken;
import com.example.ims.service.ManufacturerInviteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 계정이 없는 협력 제조사가 서류를 안전하게 제출할 수 있도록 초대 링크 토큰을 발급합니다.
 * [주요 역할] 토큰 생성/만료 설정 및 메일 발송 연계
 * [접근 권한/격리 정책] 사내 품질/관리자만 초대 토큰 발급 가능
 * [연관 서비스/화면] ManufacturerInviteService / DocumentRequestManagementPage.jsx
 */
@Tag(name = "03-제조사 비회원 초대 토큰", description = "협력사 서류 업로드용 일회성 초대 토큰 발급 및 이력 관리 API")
@RestController
@RequestMapping("/api/manufacturers")
@RequiredArgsConstructor
public class ManufacturerInviteController {

    private final ManufacturerInviteService inviteService;

    /**
     * 제조사 비회원 초대 토큰 신규 등록/제출 (createInvite)
     * - 주요 처리 흐름: 제조사 비회원 초대 토큰 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 비회원 초대 토큰 신규 등록/제출 (createInvite)", description = "제조사 비회원 초대 토큰 POST 엔드포인트(/{id}/invite) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)")
    @PostMapping("/{id}/invite")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createInvite(
            @PathVariable Long id,
            Authentication authentication) {
        String createdBy = authentication != null ? authentication.getName() : "system";
        ManufacturerInviteToken inviteToken = inviteService.createInviteToken(id, createdBy);

        Map<String, Object> result = Map.of(
            "token", inviteToken.getToken(),
            "manufacturerId", inviteToken.getManufacturer().getId(),
            "manufacturerName", inviteToken.getManufacturer().getName(),
            "expiresAt", inviteToken.getExpiresAt(),
            "inviteUrl", "/register/invite/" + inviteToken.getToken()
        );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 제조사 비회원 초대 토큰 조회 (validateInviteToken)
     * - 주요 처리 흐름: 제조사 비회원 초대 토큰 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 비회원 초대 토큰 조회 (validateInviteToken)", description = "제조사 비회원 초대 토큰 GET 엔드포인트(/invite/{token}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/invite/{token}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validateInviteToken(@PathVariable String token) {
        try {
            ManufacturerInviteToken inviteToken = inviteService.validateToken(token);
            Map<String, Object> result = Map.of(
                "valid", true,
                "manufacturerId", inviteToken.getManufacturer().getId(),
                "manufacturerName", inviteToken.getManufacturer().getName(),
                "expiresAt", inviteToken.getExpiresAt()
            );
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.GONE).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}
