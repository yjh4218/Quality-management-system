package com.example.ims.controller;

import com.example.ims.entity.AccessLog;
import com.example.ims.service.AccessLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.example.ims.repository.UserRepository;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/logs/access")
@RequiredArgsConstructor
public class AccessLogController {

    private final AccessLogService accessLogService;
    private final UserRepository userRepository;

    @GetMapping
    @PreAuthorize("@perm.can('accessLogs', 'VIEW')")
    public ResponseEntity<?> getAllLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        if (page != null || size != null || keyword != null || startDate != null || endDate != null) {
            return ResponseEntity.ok(accessLogService.searchLogs(keyword, startDate, endDate, com.example.ims.util.PageableUtils.clamp(pageable)));
        }
        return ResponseEntity.ok(accessLogService.getAllLogs());
    }

    @PostMapping("/page-move")
    public ResponseEntity<Void> logPageMove(@RequestBody Map<String, String> payload, 
                                          Authentication authentication, 
                                          HttpServletRequest request) {
        if (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName())) {
            String username = authentication.getName();
            String pageKey = payload.get("pageKey");
            String pageTitle = payload.get("pageTitle");
            
            accessLogService.log(username, username, "PAGE_MOVE", pageKey, pageTitle, request);
        }
        return ResponseEntity.ok().build();
    }
}
