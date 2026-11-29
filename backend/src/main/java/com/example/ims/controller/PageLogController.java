package com.example.ims.controller;

import com.example.ims.service.AuditLogService;
import com.example.ims.service.AccessLogService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class PageLogController {

    private final AuditLogService auditLogService;
    private final AccessLogService accessLogService;

    @GetMapping
    @PreAuthorize("@perm.can('accessLogs', 'VIEW')")
    public ResponseEntity<?> getLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime endDate,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        return ResponseEntity.ok(accessLogService.searchLogs(keyword, startDate, endDate, com.example.ims.util.PageableUtils.clamp(pageable)));
    }

    @PostMapping("/page-view")
    public ResponseEntity<Void> logPageView(@RequestBody PageViewRequest request, Authentication authentication) {
        if (authentication != null && authentication.getName() != null) {
            auditLogService.logPageView(authentication.getName(), request.getPageKey(), request.getPageTitle());
        }
        return ResponseEntity.ok().build();
    }

    @Data
    public static class PageViewRequest {
        private String pageKey;
        private String pageTitle;
    }
}
