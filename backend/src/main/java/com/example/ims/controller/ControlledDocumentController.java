package com.example.ims.controller;

import com.example.ims.dto.ControlledDocumentMetricsResponse;
import com.example.ims.dto.ControlledDocumentRequest;
import com.example.ims.dto.ControlledDocumentRevisionRequest;
import com.example.ims.dto.ControlledDocumentStatusRequest;
import com.example.ims.entity.ControlledDocStatus;
import com.example.ims.entity.ControlledDocType;
import com.example.ims.entity.ControlledDocument;
import com.example.ims.entity.ProductFamily;
import com.example.ims.service.ControlledDocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 📂 통제문서 및 개정관리(DMS) REST 컨트롤러.
 * RBAC 기반 세부 권한 제어(@PreAuthorize) 및 규제 표준 가이드라인 연동.
 */
/**
 * [기능 정의] 표준운영절차서(SOP) 등 통제문서의 작성·검토·승인·배포·개정·폐기 수명주기를 관리합니다.
 * [주요 역할] 문서 번호 채번, 개정 시 기존 유효본 OBSOLETE 자동 전환, 배포/열람 이력 관리
 * [접근 권한/격리 정책] @perm.can('controlledDocuments', ...) 기반 통제
 * [연관 서비스/화면] ControlledDocumentService / ControlledDocumentManagementPage.jsx
 */
@Tag(name = "04-통제문서 개정(DMS)", description = "ISO 13485 §4.2.4 기반 문서 6단계 수명주기 및 개정 자동대체 API")
@RestController
@RequestMapping("/api/controlled-documents")
@RequiredArgsConstructor
public class ControlledDocumentController {

    private final ControlledDocumentService service;

    /**
     * 통제문서 개정(DMS) 목록/상세 조회 (getDocuments)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 목록/상세 조회 (getDocuments)", description = "통제문서 개정(DMS) GET 엔드포인트(/) - 권한: @perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<Page<ControlledDocument>> getDocuments(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ControlledDocType docType,
            @RequestParam(required = false) ControlledDocStatus status,
            @RequestParam(required = false) ProductFamily targetFamily,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(service.getDocuments(keyword, docType, status, targetFamily, pageable));
    }

    /**
     * 통제문서 개정(DMS) 목록/상세 조회 (getDocumentById)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 목록/상세 조회 (getDocumentById)", description = "통제문서 개정(DMS) GET 엔드포인트(/{id}) - 권한: @perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}")
    @PreAuthorize("@perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocument> getDocumentById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getDocumentById(id));
    }

    /**
     * 통제문서 개정(DMS) 목록/상세 조회 (getRevisionHistory)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 목록/상세 조회 (getRevisionHistory)", description = "통제문서 개정(DMS) GET 엔드포인트(/history/{docNo}) - 권한: @perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/history/{docNo}")
    @PreAuthorize("@perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<ControlledDocument>> getRevisionHistory(@PathVariable String docNo) {
        return ResponseEntity.ok(service.getDocumentRevisionHistory(docNo));
    }

    /**
     * 통제문서 개정(DMS) 목록/상세 조회 (getMetrics)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 목록/상세 조회 (getMetrics)", description = "통제문서 개정(DMS) GET 엔드포인트(/metrics) - 권한: @perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/metrics")
    @PreAuthorize("@perm.can('controlledDocuments', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocumentMetricsResponse> getMetrics() {
        return ResponseEntity.ok(service.getMetrics());
    }

    /**
     * 통제문서 개정(DMS) 신규 등록/제출 (createDocument)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'CREATE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 신규 등록/제출 (createDocument)", description = "통제문서 개정(DMS) POST 엔드포인트(/) - 권한: @perm.can('controlledDocuments', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('controlledDocuments', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocument> createDocument(
            @Valid @RequestBody ControlledDocumentRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createDocument(request, username));
    }

    /**
     * 통제문서 개정(DMS) 수정/상태 전이 (updateDocument)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 수정/상태 전이 (updateDocument)", description = "통제문서 개정(DMS) PUT 엔드포인트(/{id}) - 권한: @perm.can('controlledDocuments', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('controlledDocuments', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocument> updateDocument(
            @PathVariable Long id,
            @Valid @RequestBody ControlledDocumentRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(service.updateDocument(id, request, username));
    }

    /**
     * 통제문서 개정(DMS) 신규 등록/제출 (createRevision)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'CREATE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 신규 등록/제출 (createRevision)", description = "통제문서 개정(DMS) POST 엔드포인트(/{id}/revision) - 권한: @perm.can('controlledDocuments', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/{id}/revision")
    @PreAuthorize("@perm.can('controlledDocuments', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocument> createRevision(
            @PathVariable Long id,
            @Valid @RequestBody ControlledDocumentRevisionRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRevision(id, request, username));
    }

    /**
     * 통제문서 개정(DMS) 통계/KPI 부분 수정 (changeStatus)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 통계/KPI 부분 수정 (changeStatus)", description = "통제문서 개정(DMS) PATCH 엔드포인트(/{id}/status) - 권한: @perm.can('controlledDocuments', 'EDIT') and !@perm.isManufacturer()")
    @PatchMapping("/{id}/status")
    @PreAuthorize("@perm.can('controlledDocuments', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ControlledDocument> changeStatus(
            @PathVariable Long id,
            @Valid @RequestBody ControlledDocumentStatusRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        return ResponseEntity.ok(service.changeStatus(id, request.getStatus(), request.getReason(), username));
    }

    /**
     * 통제문서 개정(DMS) 삭제/복구 (deleteDocument)
     * - 주요 처리 흐름: 통제문서 개정(DMS) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('controlledDocuments', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "통제문서 개정(DMS) 삭제/복구 (deleteDocument)", description = "통제문서 개정(DMS) DELETE 엔드포인트(/{id}) - 권한: @perm.can('controlledDocuments', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('controlledDocuments', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        service.softDeleteDocument(id, username);
        return ResponseEntity.noContent().build();
    }
}
