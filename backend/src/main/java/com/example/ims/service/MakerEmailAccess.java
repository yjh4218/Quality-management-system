package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 제조사 메일 주소를 그대로 받는 계정: 시스템 관리자, 제조사 정보를 고치는 계정, 제조사로 메일을 보내는 계정.
 * 제조사 계정은 자사 범위만 조회하므로 그대로 받는다.
 */
@Component
public class MakerEmailAccess {

    private final PermissionService permissionService;

    public MakerEmailAccess(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    public boolean visible() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()))) {
            return true;
        }
        return permissionService.isManufacturer()
                || permissionService.can("manufacturers", "EDIT")
                || permissionService.canAny("SEND_MAIL", "claims", "qualityPhotoAudit", "quality", "mailTemplates");
    }
}
