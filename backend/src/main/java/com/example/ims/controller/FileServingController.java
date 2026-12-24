package com.example.ims.controller;

import com.example.ims.service.FileStorageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.List;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.StoredFileRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [배포 환경 파일/사진 전용 서빙 컨트롤러]
 * 로컬 디스크 캐시 및 Supabase DB 자가 복구(Self-Healing Cache)를 결합하여
 * 컨테이너 재시작 후에도 파일 유실 없이 0ms 고속 서빙을 보장합니다.
 */
/**
 * [기능 정의] 업로드된 품질 문서·성적서·감리 사진(/uploads/**)을 보안 검증 후 고속 서빙하는 컨트롤러입니다.
 * [주요 역할] 로컬 캐시 및 StoredFile DB/S3 자가복구(Self-Healing), ETag 304 캐싱, 비이미지 attachment 강제
 * [접근 권한/격리 정책] 비로그인 401 차단, 제조사 계정은 본인 배정/소유 파일 외 접근 시 403 차단
 * [연관 서비스/화면] FileStorageService, UserRepository, ManufacturerRepository / CommonFilePreviewModal.jsx
 */
@Tag(name = "03-보안 파일 서빙(/uploads)", description = "인증 필수, IDOR 검증, Path Traversal 차단 및 DB/S3 자가복구 파일 서빙 API")
@RestController
@RequiredArgsConstructor
@Slf4j
public class FileServingController {

    private final FileStorageService fileStorageService;
    private final UserRepository userRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final DocumentRequirementRepository requirementRepository;
    private final ClaimRepository claimRepository;
    private final StoredFileRepository storedFileRepository;
    private final com.example.ims.repository.ChannelSpecialNoteRepository channelNoteRepository;
    private final com.example.ims.service.PlanningSetSharing sharing;

    /**
     * 보안 파일 서빙(/uploads) 파일 업로드/서빙 (serveUploadFile)
     * - 주요 처리 흐름: 보안 파일 서빙(/uploads) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "보안 파일 서빙(/uploads) 파일 업로드/서빙 (serveUploadFile)", description = "보안 파일 서빙(/uploads) GET 엔드포인트(/uploads/**) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/uploads/**")
    public ResponseEntity<Resource> serveUploadFile(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String decodedUri;
        try {
            decodedUri = URLDecoder.decode(requestUri, StandardCharsets.UTF_8);
        } catch (Exception e) {
            decodedUri = requestUri;
        }

        String relativePath = decodedUri;
        int uploadsIdx = decodedUri.indexOf("/uploads/");
        if (uploadsIdx != -1) {
            relativePath = decodedUri.substring(uploadsIdx + "/uploads/".length());
        } else if (decodedUri.startsWith("uploads/")) {
            relativePath = decodedUri.substring("uploads/".length());
        }

        // 역방향 프록시(Cloudflare/HuggingFace) 또는 브라우저 이중 인코딩 대비 보정
        if (relativePath.contains("%")) {
            try {
                relativePath = URLDecoder.decode(relativePath, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
        }

        // 보안: Path Traversal 및 비인가 경로 이탈 엄격 차단
        Path normalizedCheck = Paths.get(relativePath).normalize();
        if (relativePath.contains("..") || normalizedCheck.startsWith("..") || normalizedCheck.isAbsolute()) {
            log.warn("[SECURITY] Path traversal blocked: {}", relativePath);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        // [Phase 1 보안 강화] 모든 /uploads/** 요청은 최소 인증 필수 (비로그인 직접 열람 401 차단)
        // 제조사 계정은 본인 배정 데이터/허용 경로만 접근 가능 (타사·내부·피드백 경로 403 차단)
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAuthenticated = auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
        if (!isAuthenticated) {
            log.warn("[SECURITY] Unauthenticated attempt to access upload resource: {}", relativePath);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (isManufacturerAccount(auth.getName())) {
            if (!canManufacturerAccessFile(auth.getName(), relativePath)) {
                log.warn("[SECURITY] Manufacturer {} attempted to access unauthorized file: {}", auth.getName(), relativePath);
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }

        Resource resource = fileStorageService.loadResourceOrRestore(relativePath);
        if (resource == null || !resource.exists()) {
            log.debug("[FILE-NOT-FOUND] Resource not found: {}", relativePath);
            return ResponseEntity.notFound().build();
        }

        try {
            long contentLength = resource.contentLength();
            long lastModified = resource.lastModified();
            String etag = "\"" + lastModified + "_" + contentLength + "\"";

            String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
            if (ifNoneMatch != null && ifNoneMatch.equals(etag)) {
                return ResponseEntity.status(HttpStatus.NOT_MODIFIED).build();
            }

            // MIME 타입 판별
            String contentType = null;
            try {
                Path filePath = Paths.get(resource.getURI());
                contentType = Files.probeContentType(filePath);
            } catch (Exception ignored) {}

            if (contentType == null) {
                contentType = request.getServletContext().getMimeType(relativePath);
            }
            if (contentType == null) {
                String lower = relativePath.toLowerCase();
                if (lower.endsWith(".png")) contentType = "image/png";
                else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) contentType = "image/jpeg";
                else if (lower.endsWith(".webp")) contentType = "image/webp";
                else if (lower.endsWith(".gif")) contentType = "image/gif";
                else if (lower.endsWith(".pdf")) contentType = "application/pdf";
                else if (lower.endsWith(".xlsx")) contentType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
                else contentType = "application/octet-stream";
            }

            // Content-Disposition 결정
            boolean isInlineMedia = contentType.startsWith("image/") || contentType.equals("application/pdf");
            java.util.Optional<String> originalName = fileStorageService.originalFileName(relativePath);
            String disposition;
            if (isInlineMedia && originalName.isEmpty()) {
                disposition = "inline";
            } else {
                String rawFileName = originalName.orElse(Paths.get(relativePath).getFileName().toString())
                        .replaceAll("[\\p{Cntrl}\"\\\\]", "");
                String encodedFileName = URLEncoder.encode(rawFileName, StandardCharsets.UTF_8).replace("+", "%20");
                String safeAsciiName = rawFileName.replaceAll("[^a-zA-Z0-9._-]", "_");
                disposition = (isInlineMedia ? "inline" : "attachment")
                        + "; filename=\"" + safeAsciiName + "\"; filename*=UTF-8''" + encodedFileName;
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(contentType));
            headers.setContentLength(contentLength);
            headers.set(HttpHeaders.CONTENT_DISPOSITION, disposition);
            if (isSensitiveDocument(relativePath)) {
                headers.set(HttpHeaders.CACHE_CONTROL, "private, max-age=3600, must-revalidate");
            } else {
                headers.set(HttpHeaders.CACHE_CONTROL, "private, max-age=3600");
            }
            headers.set(HttpHeaders.ETAG, etag);
            headers.set("X-Content-Type-Options", "nosniff");
            headers.set("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
            headers.set("Access-Control-Allow-Origin", "*");
            headers.set("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS");

            return new ResponseEntity<>(resource, headers, HttpStatus.OK);
        } catch (IOException e) {
            log.error("[FILE-SERVE-ERROR] Error serving file {}: {}", relativePath, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /** 원래 이름 조회 한 번에 받는 주소 수 */
    private static final int MAX_NAME_URLS = 100;

    public record FileNamesRequest(List<String> urls) {}

    @Operation(summary = "올린 파일의 원래 이름 조회 (findFileNames)", description = "POST /api/attachments/names - 권한: isAuthenticated(). 제조사는 열람할 수 있는 파일만 받는다. 응답 키는 요청한 주소이며 이름이 없는 주소는 빠진다.")
    @PostMapping("/api/attachments/names")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, String>> findFileNames(@RequestBody FileNamesRequest body, Authentication auth) {
        List<String> urls = body.urls() == null ? List.of() : body.urls();
        if (urls.size() > MAX_NAME_URLS) {
            return ResponseEntity.badRequest().build();
        }
        boolean isManufacturer = isManufacturerAccount(auth.getName());
        Map<String, String> names = new java.util.LinkedHashMap<>();
        for (String url : urls) {
            String path = FileStorageService.storedPath(url);
            if (path == null || (isManufacturer && !canManufacturerAccessFile(auth.getName(), path))) continue;
            fileStorageService.originalFileName(url).ifPresent(name -> names.put(url, name));
        }
        return ResponseEntity.ok(names);
    }

    /**
     * [관리자 전용] 영구 저장소(Supabase DB) 사용 현황 조회
     */
    @Operation(summary = "보안 파일 서빙(/uploads) 통계/KPI 조회 (getStorageStats)", description = "보안 파일 서빙(/uploads) GET 엔드포인트(/api/admin/system/storage-stats) - 권한: hasRole('ADMIN')")
    @GetMapping("/api/admin/system/storage-stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getStorageStats() {
        return ResponseEntity.ok(fileStorageService.getStorageStats());
    }

    /**
     * [D-2] 기밀 품질 문서/성적서/클레임 보고서 식별 로직
     */
    private boolean isSensitiveDocument(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase();

        // 1. 기밀 문서 확장자 (PDF, Excel, Word 등)
        if (lower.endsWith(".pdf") || lower.endsWith(".xlsx") || lower.endsWith(".xls") ||
            lower.endsWith(".docx") || lower.endsWith(".doc") || lower.endsWith(".zip") || lower.endsWith(".csv")) {
            return true;
        }

        // 2. 기밀 품질 도메인 디렉토리 (COA 성적서, 사양서 문서, 클레임 보고서, 감사 보고서, DMS 문서 등)
        return lower.contains("/coa/") || lower.contains("/claims/") ||
               lower.contains("/specs/") || lower.contains("/documents/") ||
               lower.contains("/audits/") || lower.contains("/reports/") || lower.contains("/dms/");
    }

    /** 제조사 판정은 ManufacturerScope 를 따른다. 계정을 찾지 못하면 거부한다. */
    private boolean isManufacturerAccount(String username) {
        return com.example.ims.service.ManufacturerScope.manufacturerOf(userRepository.findByUsername(username)) != null;
    }

    /**
     * 제조사 계정의 파일 접근 권한 검증 (P1-11: DB 소유 회사 ID 기준 Fail-Closed 기본 차단)
     */
    private boolean canManufacturerAccessFile(String username, String relativePath) {
        if (username == null || relativePath == null) return false;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return false;

        Long userMfrId = com.example.ims.service.ManufacturerScope.manufacturerId(user, manufacturerRepository::findAll);

        String lowerPath = relativePath.toLowerCase();
        String normKey = relativePath.replace('\\', '/').replaceAll("^/+", "");
        String normPath = "/" + lowerPath.replace('\\', '/').replaceAll("^/+", "");

        // 1. 사내 전용 관리/감사/DMS/피드백 문서는 제조사 열람 불가
        if (normPath.contains("/dms/") || normPath.contains("/audits/internal/") || normPath.contains("/internal/")
                || normPath.contains("/users/") || normPath.contains("/feedback/") || normPath.contains("/bug-reports/")) {
            return false;
        }

        // 회사 id 를 알 수 없는 계정은 공유 세트의 이미지(회사명 일치)만 볼 수 있다.
        if (userMfrId == null) {
            return sharing.isSharedImage(user, normKey);
        }

        // 채널 특이사항에 등록된 첨부는 모든 제조사가 지켜야 할 기준이라 열람할 수 있다.
        if (normKey.startsWith("channel_stickers/") && channelNoteRepository.existsByFileUrl("/uploads/" + normKey)) {
            return true;
        }

        // 2. DB 소유 회사 ID 기준 판정 (소유자 미매핑 또는 메타데이터 부재 시 기본 차단 Fail-Closed)
        // 3. 공동 제조사는 공유 세트의 이미지를 볼 수 있다.
        return userMfrId.equals(storedFileRepository.findOwnerId(normKey))
                || sharing.isSharedImage(user, normKey);
    }

}
