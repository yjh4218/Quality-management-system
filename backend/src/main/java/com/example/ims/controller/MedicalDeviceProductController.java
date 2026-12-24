package com.example.ims.controller;

import com.example.ims.entity.MedicalDeviceProduct;
import com.example.ims.service.MedicalDeviceProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 의료기기 품목 마스터 REST 컨트롤러.
 * ISO 13485 및 의료기기법 규제 요건에 맞춘 품목 등록, 조회, 수정, 소프트 삭제 및 요약 통계를 제공합니다.
 */
/**
 * [기능 정의] 의료기기 허가번호, 등급(1~4등급), UDI-DI 코드 등 규제 특화 품목 원장을 관리합니다.
 * [주요 역할] 의료기기 품목 검색, 등록, 수정, 삭제 및 CSV 내보내기
 * [접근 권한/격리 정책] ROLE_ADMIN, ROLE_QUALITY, ROLE_DEVICE 등 인가 역할만 수정 가능(제조사 수평격리 유지)
 * [연관 서비스/화면] MedicalDeviceProductService / MedicalDeviceManagementPage.jsx
 */
@Tag(name = "02-의료기기 품목 마스터", description = "ISO 13485 / 식약처 UDI 및 의료기기 등급별 품목 마스터 관리 API")
@RestController
@RequestMapping("/api/medical-devices")
@RequiredArgsConstructor
@Slf4j
public class MedicalDeviceProductController {

    private final MedicalDeviceProductService service;

    /**
     * 의료기기 품목 목록 페이징 및 검색.
     */
    @Operation(summary = "의료기기 품목 마스터 목록/상세 조회 (getDevices)", description = "의료기기 품목 마스터 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    public ResponseEntity<Page<MedicalDeviceProduct>> getDevices(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String deviceClass,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (userDetails != null && userDetails.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_MANUFACTURER"))) {
            return ResponseEntity.ok(service.getDevicesPaginated(keyword, deviceClass, page, size, userDetails.getUsername()));
        }
        return ResponseEntity.ok(service.getDevicesPaginated(keyword, deviceClass, page, size));
    }

    /**
     * 의료기기 품목 단건 조회.
     */
    @Operation(summary = "의료기기 품목 마스터 목록/상세 조회 (getDeviceById)", description = "의료기기 품목 마스터 GET 엔드포인트(/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/{id}")
    public ResponseEntity<MedicalDeviceProduct> getDeviceById(
            @PathVariable Long id,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (userDetails != null && userDetails.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_MANUFACTURER"))) {
            return service.getDeviceById(id, userDetails.getUsername())
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        }
        return service.getDeviceById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 품목코드 중복 검사.
     */
    @Operation(summary = "의료기기 품목 마스터 조회 (checkDuplicate)", description = "의료기기 품목 마스터 GET 엔드포인트(/check-duplicate/{itemCode}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/check-duplicate/{itemCode}")
    public ResponseEntity<Boolean> checkDuplicate(@PathVariable String itemCode) {
        return ResponseEntity.ok(service.checkItemCodeDuplicate(itemCode));
    }

    /**
     * 품목 요약 통계 (등급별 건수, UDI 등록률 등).
     */
    @Operation(summary = "의료기기 품목 마스터 목록/상세 조회 (getMetrics)", description = "의료기기 품목 마스터 GET 엔드포인트(/metrics) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.getSummaryMetrics(userDetails != null ? userDetails.getUsername() : null));
    }

    /**
     * 의료기기 품목 신규 등록.
     */
    @Operation(summary = "의료기기 품목 마스터 신규 등록/제출 (createDevice)", description = "의료기기 품목 마스터 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_EDIT')")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<MedicalDeviceProduct> createDevice(
            @Valid @RequestBody MedicalDeviceProduct device,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymous";
        return ResponseEntity.ok(service.createDevice(device, username));
    }

    /**
     * 의료기기 품목 정보 수정.
     */
    @Operation(summary = "의료기기 품목 마스터 수정/상태 전이 (updateDevice)", description = "의료기기 품목 마스터 PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_EDIT')")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<MedicalDeviceProduct> updateDevice(
            @PathVariable Long id,
            @Valid @RequestBody MedicalDeviceProduct device,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymous";
        return ResponseEntity.ok(service.updateDevice(id, device, username));
    }

    /**
     * 의료기기 품목 소프트 삭제.
     */
    @Operation(summary = "의료기기 품목 마스터 삭제/복구 (deleteDevice)", description = "의료기기 품목 마스터 DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_DELETE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE') or hasAuthority('MENU_PRODUCTS_DELETE')")
    public ResponseEntity<Void> deleteDevice(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymous";
        service.deleteDevice(id, username);
        return ResponseEntity.ok().build();
    }
}
