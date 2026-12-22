package com.example.ims.controller;

import com.example.ims.service.FileOwnerBackfillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * [기능 정의] 소유 제조사가 없는 기존 저장 파일을 업무 데이터 기준으로 채우는 관리자 API입니다.
 * [접근 권한] ADMIN 전용. GET 은 미리보기(변경 없음), POST 는 적용(CSRF 필요)입니다.
 */
@Tag(name = "03-보안 파일 서빙(/uploads)")
@RestController
@RequestMapping("/api/admin/system/file-owner-backfill")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Slf4j
public class FileOwnerBackfillController {

    private final FileOwnerBackfillService service;

    /** approvedPaths: 미리보기의 reviewRequired 중 관리자가 파일을 열어 확인한 경로 */
    public record ApplyRequest(List<String> approvedPaths) {}

    @Operation(summary = "파일 소유 제조사 채우기 미리보기", description = "DB를 변경하지 않습니다.")
    @GetMapping
    public ResponseEntity<FileOwnerBackfillService.Report> preview() {
        return ResponseEntity.ok(service.preview());
    }

    @Operation(summary = "파일 소유 제조사 채우기 적용", description = "기존 소유자는 변경하지 않습니다.")
    @PostMapping
    public ResponseEntity<FileOwnerBackfillService.Report> apply(
            @RequestBody(required = false) ApplyRequest request, Authentication authentication) {
        Set<String> approved = request == null || request.approvedPaths() == null
                ? Set.of() : new HashSet<>(request.approvedPaths());
        FileOwnerBackfillService.Report report = service.apply(approved);
        log.info("[FILE-OWNER-BACKFILL] user={}, updated={}, conflicts={}",
                authentication.getName(), report.updated(), report.conflicts().size());
        return ResponseEntity.ok(report);
    }
}
