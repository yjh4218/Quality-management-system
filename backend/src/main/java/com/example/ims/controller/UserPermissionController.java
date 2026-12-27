package com.example.ims.controller;

import com.example.ims.dto.UserPermissionUpdateRequestDto;
import com.example.ims.service.UserPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "01-관리자 계정별 권한", description = "계정별 권한 추가·차단 API")
@RestController
@RequestMapping("/api/admin/users/{id}/permissions")
@RequiredArgsConstructor
public class UserPermissionController {

    private final UserPermissionService service;

    @Operation(summary = "계정별 권한 조회", description = "권한: 관리자")
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> get(@PathVariable Long id) {
        return service.view(id);
    }

    @Operation(summary = "계정별 권한 저장", description = "권한: 관리자")
    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> put(@PathVariable Long id, @Valid @RequestBody UserPermissionUpdateRequestDto request,
            Authentication authentication) {
        service.save(id, request.items(), request.reason(), authentication.getName());
        return service.view(id);
    }
}
