package com.example.ims.controller;

import com.example.ims.entity.SalesChannel;
import com.example.ims.service.SalesChannelService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제품 및 생산감리에 연계되는 유통채널 마스터를 등록·조회·수정·삭제합니다.
 * [주요 역할] 활성 채널 목록 조회, 채널 추가/수정/비활성화
 * [접근 권한/격리 정책] 활성 채널 목록은 인증 사용자 전체 조회 허용, 등록/수정/삭제는 관리자/기준정보 권한 필요
 * [연관 서비스/화면] SalesChannelService / SalesChannelManagement.jsx
 */
@Tag(name = "02-유통채널 마스터", description = "국내/해외 주요 유통채널(올리브영/쿠팡/EU 등) 기준정보 관리 API")
@RestController
@RequestMapping("/api/admin/master-data/sales-channels")
@RequiredArgsConstructor
public class SalesChannelController {

    private final SalesChannelService service;

    /**
     * 유통채널 마스터 목록/상세 조회 (getAllChannels)
     * - 주요 처리 흐름: 유통채널 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "유통채널 마스터 목록/상세 조회 (getAllChannels)", description = "유통채널 마스터 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<List<SalesChannel>> getAllChannels() {
        return ResponseEntity.ok(service.getAllChannels());
    }

    /**
     * 유통채널 마스터 목록/상세 조회 (getActiveChannels)
     * - 주요 처리 흐름: 유통채널 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "유통채널 마스터 목록/상세 조회 (getActiveChannels)", description = "유통채널 마스터 GET 엔드포인트(/active) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/active")
    @org.springframework.security.access.prepost.PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<List<SalesChannel>> getActiveChannels() {
        return ResponseEntity.ok(service.getActiveChannels());
    }

    /**
     * 유통채널 마스터 신규 등록/제출 (saveChannel)
     * - 주요 처리 흐름: 유통채널 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "유통채널 마스터 신규 등록/제출 (saveChannel)", description = "유통채널 마스터 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    @PostMapping
    @PreAuthorize("@perm.can('salesChannels', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<SalesChannel> saveChannel(@jakarta.validation.Valid @RequestBody SalesChannel channel, @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.saveChannel(channel, userDetails.getUsername()));
    }

    /**
     * 유통채널 마스터 수정/상태 전이 (toggleActive)
     * - 주요 처리 흐름: 유통채널 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "유통채널 마스터 수정/상태 전이 (toggleActive)", description = "유통채널 마스터 POST 엔드포인트(/{id}/toggle) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    @PostMapping("/{id}/toggle")
    @PreAuthorize("@perm.can('salesChannels', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Void> toggleActive(@PathVariable Long id) {
        service.toggleActive(id);
        return ResponseEntity.ok().build();
    }

    /**
     * 유통채널 마스터 삭제/복구 (deleteChannel)
     * - 주요 처리 흐름: 유통채널 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "유통채널 마스터 삭제/복구 (deleteChannel)", description = "유통채널 마스터 DELETE 엔드포인트(/{id}) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('salesChannels', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteChannel(@PathVariable Long id) {
        service.deleteChannel(id);
        return ResponseEntity.ok().build();
    }
}
