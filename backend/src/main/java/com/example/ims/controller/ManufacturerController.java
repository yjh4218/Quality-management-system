package com.example.ims.controller;

import com.example.ims.service.ManufacturerScope;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import com.example.ims.service.ManufacturerService;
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
 * [기능 정의] 위탁 제조사 기본정보, 담당자 연락처, 첨부 서류 및 종합 스코어카드를 관리합니다.
 * [주요 역할] 활성 제조사 목록 조회, 신규 등록/수정, Soft Delete, 품목/감사 연계 스코어카드 산출
 * [접근 권한/격리 정책] 사내 관리 권한 전체 관리, 제조사 계정은 본인 회사 정보 조회 범위로 제한
 * [연관 서비스/화면] ManufacturerService, UserRepository / ManufacturerManagementPage.jsx, ManufacturerDrawer.jsx
 */
@Tag(name = "02-제조사 마스터 관리", description = "협력 제조사 등록·조회·수정·첨부파일 및 스코어카드 API")
@RestController
@RequestMapping("/api/manufacturers")
@RequiredArgsConstructor
@Slf4j
public class ManufacturerController {

    private final ManufacturerService manufacturerService;
    private final UserRepository userRepository;
    private final com.example.ims.service.MakerEmailAccess makerEmailAccess;

    /**
     * 제조사 마스터 관리 목록/상세 조회 (getAll)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 목록/상세 조회 (getAll)", description = "제조사 마스터 관리 GET 엔드포인트(/) - 권한: isAuthenticated()")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<Manufacturer>> getAll(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(manufacturerService.getAll(userDetails.getUsername()));
    }

    /**
     * 제조사 마스터 관리 메일/독촉 발송 (getCompanyDepartmentsAndEmails)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 메일/독촉 발송 (getCompanyDepartmentsAndEmails)", description = "제조사 마스터 관리 GET 엔드포인트(/departments) - 권한: isAuthenticated()")
    @GetMapping("/departments")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<java.util.Map<String, List<String>>> getCompanyDepartmentsAndEmails(
            @RequestParam String companyName,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails != null) {
            User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && com.example.ims.service.ManufacturerScope.isManufacturer(user)
                    && !com.example.ims.service.ManufacturerScope.owns(user, companyName)) {
                log.warn("[SECURITY] Manufacturer user '{}' attempted to query departments of another company", user.getUsername());
                return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
            }
        }
        java.util.Map<String, List<String>> emails = manufacturerService.getCompanyDepartmentsAndEmails(companyName);
        if (!com.example.ims.service.ManufacturerScope.isHeadquarters(companyName) && !makerEmailAccess.visible()) {
            emails.replaceAll((department, list) -> list.stream().map(com.example.ims.util.EmailMask::partial).toList());
        }
        return ResponseEntity.ok(emails);
    }

    /**
     * 제조사 마스터 관리 신규 등록/제출 (create)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 신규 등록/제출 (create)", description = "제조사 마스터 관리 POST 엔드포인트(/) - 권한: @perm.can('manufacturers', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('manufacturers', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Manufacturer> create(@jakarta.validation.Valid @RequestBody Manufacturer manufacturer,
            @AuthenticationPrincipal UserDetails userDetails) {
        manufacturer.setId(null); // Mass Assignment 방어
        return ResponseEntity.ok(manufacturerService.save(manufacturer, userDetails.getUsername()));
    }

    /**
     * 제조사 마스터 관리 수정/상태 전이 (update)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 수정/상태 전이 (update)", description = "제조사 마스터 관리 PUT 엔드포인트(/{id}) - 권한: @perm.can('manufacturers', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturers', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Manufacturer> update(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Manufacturer manufacturer,
            @AuthenticationPrincipal UserDetails userDetails) {
        manufacturer.setId(id);
        return ResponseEntity.ok(manufacturerService.save(manufacturer, userDetails.getUsername()));
    }

    /**
     * 제조사 마스터 관리 삭제/복구 (delete)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 삭제/복구 (delete)", description = "제조사 마스터 관리 DELETE 엔드포인트(/{id}) - 권한: @perm.can('manufacturers', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturers', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.delete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제조사 마스터 관리 삭제/복구 (restore)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 삭제/복구 (restore)", description = "제조사 마스터 관리 POST 엔드포인트(/{id}/restore) - 권한: hasRole('ADMIN')")
    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> restore(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.restore(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제조사 마스터 관리 삭제/복구 (hardDelete)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 삭제/복구 (hardDelete)", description = "제조사 마스터 관리 DELETE 엔드포인트(/{id}/hard) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}/hard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> hardDelete(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.hardDelete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제조사 마스터 관리 통계/KPI 조회 (getScorecard)
     * - 주요 처리 흐름: 제조사 마스터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 마스터 관리 통계/KPI 조회 (getScorecard)", description = "제조사 마스터 관리 GET 엔드포인트(/{id}/scorecard) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'MANUFACTURER')")
    @GetMapping("/{id}/scorecard")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'MANUFACTURER')")
    public ResponseEntity<com.example.ims.dto.ManufacturerScorecardDto> getScorecard(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails != null) {
            User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && ManufacturerScope.isManufacturer(user)) {
                Manufacturer mfr;
                try {
                    mfr = manufacturerService.getById(id);
                } catch (RuntimeException e) {
                    return ResponseEntity.notFound().build();
                }
                String userCompany = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim()
                        : (user.getCompanyName() != null ? user.getCompanyName().trim() : "");
                String mfrName = mfr != null && mfr.getName() != null ? mfr.getName().trim() : "";
                if (userCompany.isEmpty() || !userCompany.equalsIgnoreCase(mfrName)) {
                    log.warn("[SECURITY] Manufacturer user '{}' (company: '{}') unauthorized scorecard access attempt for ID: {} ('{}')",
                            user.getUsername(), userCompany, id, mfrName);
                    return ResponseEntity.notFound().build();
                }
            }
        }
        return ResponseEntity.ok(manufacturerService.getScorecard(id));
    }
}
