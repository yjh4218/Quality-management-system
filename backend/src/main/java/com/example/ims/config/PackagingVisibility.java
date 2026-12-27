package com.example.ims.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 제품 포장 정보 조회 권한(PRODUCT_PACKAGING_VIEW). 요청 밖의 내부 처리는 가리지 않는다. */
public final class PackagingVisibility {

    private PackagingVisibility() {
    }

    public static boolean allowed() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth.getAuthorities().stream().anyMatch(a ->
                RoleConstants.ADMIN.equals(a.getAuthority()) || "PRODUCT_PACKAGING_VIEW".equals(a.getAuthority()));
    }
}
