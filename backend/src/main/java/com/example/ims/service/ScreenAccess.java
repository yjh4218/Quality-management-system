package com.example.ims.service;

import com.example.ims.entity.DynamicScreen;
import com.example.ims.entity.User;
import com.example.ims.repository.DynamicScreenRepository;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** 직접 만든 화면의 조회 판정. 화면마다 조회 칸 하나를 두고, 제조사에는 열지 않는다. */
@Component("screenAccess")
@RequiredArgsConstructor
public class ScreenAccess {

    private final PermissionService permissionService;
    private final UserRepository userRepository;
    private final DynamicScreenRepository screenRepository;

    /** 메뉴에서 화면을 여는 권한: 그 화면의 조회 칸 */
    public boolean canOpen(User user, DynamicScreen screen) {
        return user != null && Boolean.TRUE.equals(screen.getIsActive()) && !ManufacturerScope.isManufacturer(user)
                && permissionService.userCan(user, PermissionCatalog.screenKey(screen.getScreenCode()), "VIEW");
    }

    /** 목록·구성 조회: 화면 조회 칸이 있거나 화면 만들기 담당 */
    public boolean canRead(User user, DynamicScreen screen) {
        return canOpen(user, screen) || canManage(user);
    }

    private boolean canManage(User user) {
        return user != null && !ManufacturerScope.isManufacturer(user)
                && permissionService.userCan(user, "screenPositionManagement", "VIEW");
    }

    public User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : userRepository.findByUsername(auth.getName()).orElse(null);
    }

    public boolean byId(Long screenId) {
        User user = currentUser();
        return screenRepository.findById(screenId).map(screen -> canRead(user, screen))
                .orElseGet(() -> canManage(user));
    }

    public boolean byCode(String screenCode) {
        User user = currentUser();
        return screenRepository.findByScreenCode(screenCode).map(screen -> canRead(user, screen))
                .orElseGet(() -> canManage(user));
    }
}
