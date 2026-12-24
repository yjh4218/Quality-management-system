package com.example.ims.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 부자재 업체명 표시 권한(PRODUCT_VENDOR_VIEW). 요청 밖의 내부 처리는 가리지 않는다. */
public final class VendorVisibility {

    private VendorVisibility() {
    }

    public static boolean allowed() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth.getAuthorities().stream().anyMatch(a ->
                RoleConstants.ADMIN.equals(a.getAuthority()) || "PRODUCT_VENDOR_VIEW".equals(a.getAuthority()));
    }
}
