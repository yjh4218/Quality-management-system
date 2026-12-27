package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.UserPermissionUpdateRequestDto.Item;
import com.example.ims.entity.User;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.ApprovalStepInstanceRepository;
import com.example.ims.repository.UserPermissionOverrideRepository;
import com.example.ims.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** 계정별 권한 항목의 조회·저장. 판정은 {@link PermissionService} 가 한다. */
@Service
@RequiredArgsConstructor
public class UserPermissionService {

    private final UserRepository userRepository;
    private final UserPermissionOverrideRepository repository;
    private final ApprovalStepInstanceRepository stepRepository;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;
    private final CacheManager cacheManager;

    @Transactional(readOnly = true)
    public Map<String, Object> view(Long userId) {
        User user = target(userId);
        PermissionService.EffectivePermissions effective = permissionService.effectivePermissions(user);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("userId", user.getId());
        view.put("manufacturer", ManufacturerScope.isManufacturer(user));
        view.put("editable", !RoleConstants.isSystemAdmin(user.getRole()));
        view.put("roleMenus", effective.role() == null ? null : effective.role().getAllowedMenus());
        view.put("rolePermissions", effective.role() == null ? null : effective.role().getAllowedPermissions());
        view.put("finalMenus", effective.allowedMenus());
        view.put("finalPermissions", effective.allowedPermissions());
        view.put("items", repository.findByUserIdAndDeletedFalse(userId).stream()
                .map(item -> Map.of("menuKey", item.getMenuKey(), "action", item.getAction(),
                        "effect", item.getEffect(), "reason", item.getReason()))
                .toList());
        view.put("catalog", PermissionCatalog.MENUS);
        view.put("features", PermissionCatalog.FEATURES);
        List<String> makerAllowable = new ArrayList<>();
        PermissionCatalog.MENUS.forEach((menu, actions) -> actions.stream()
                .filter(action -> PermissionCatalog.makerAllowable(menu, action))
                .forEach(action -> makerAllowable.add(menu + ":" + action)));
        PermissionCatalog.FEATURES.stream()
                .filter(key -> PermissionCatalog.makerAllowable(key, PermissionCatalog.FEATURE_ACTION))
                .forEach(key -> makerAllowable.add(key + ":" + PermissionCatalog.FEATURE_ACTION));
        view.put("makerAllowable", makerAllowable);
        view.put("pendingApprovals", stepRepository.findByAssigneeUserIdAndStatus(userId, "PENDING").size());
        return view;
    }

    @Transactional
    public void save(Long userId, List<Item> items, String actor) {
        User user = target(userId);
        if (RoleConstants.isSystemAdmin(user.getRole())) {
            throw new IllegalArgumentException("관리자 계정에는 계정별 권한을 저장할 수 없습니다.");
        }
        if (user.getUsername().equalsIgnoreCase(actor)) {
            throw new IllegalArgumentException("본인 계정의 권한은 바꿀 수 없습니다.");
        }
        boolean maker = ManufacturerScope.isManufacturer(user);
        Map<String, Item> requested = new LinkedHashMap<>();
        for (Item item : items) {
            if (!PermissionCatalog.contains(item.menuKey(), item.action())) {
                throw new IllegalArgumentException("저장할 수 없는 권한입니다: " + item.menuKey() + " " + item.action());
            }
            if (maker && UserPermissionOverride.ALLOW.equals(item.effect())
                    && !PermissionCatalog.makerAllowable(item.menuKey(), item.action())) {
                throw new IllegalArgumentException("제조사 계정에 더할 수 없는 권한입니다: " + item.menuKey() + " " + item.action());
            }
            if (requested.put(item.menuKey() + ":" + item.action(), item) != null) {
                throw new IllegalArgumentException("같은 권한이 두 번 들어 있습니다: " + item.menuKey() + " " + item.action());
            }
        }
        List<String> changes = new ArrayList<>();
        Map<String, String> before = new LinkedHashMap<>();
        List<UserPermissionOverride> removed = new ArrayList<>();
        for (UserPermissionOverride current : repository.findByUserIdAndDeletedFalse(userId)) {
            String key = current.getMenuKey() + ":" + current.getAction();
            Item item = requested.get(key);
            if (item != null && item.effect().equals(current.getEffect())) {
                requested.remove(key);
                continue;
            }
            before.put(key, current.getEffect());
            markDeleted(current, actor);
            removed.add(current);
            if (item == null) {
                changes.add(key + " " + current.getEffect() + " -> 역할 기본");
            }
        }
        // 유일 조건 때문에 삭제 표시를 먼저 반영한다
        repository.saveAllAndFlush(removed);
        requested.forEach((key, item) -> {
            UserPermissionOverride created = new UserPermissionOverride();
            created.setUserId(userId);
            created.setMenuKey(item.menuKey());
            created.setAction(item.action());
            created.setEffect(item.effect());
            created.setReason(item.reason().trim());
            created.setCreatedBy(actor);
            created.setCreatedAt(LocalDateTime.now());
            repository.save(created);
            changes.add(key + " " + before.getOrDefault(key, "역할 기본") + " -> " + item.effect()
                    + " (사유: " + item.reason().trim() + ")");
        });
        applied(user, actor, changes);
    }

    public boolean hasItems(Long userId) {
        return !repository.findByUserIdAndDeletedFalse(userId).isEmpty();
    }

    @Transactional
    public void deleteAll(User user, String actor) {
        remove(user, actor, item -> true);
    }

    /** 역할·부서가 바뀐 뒤 그 계정에 둘 수 없게 된 항목을 지운다. */
    @Transactional
    public void prune(User user, String actor) {
        if (RoleConstants.isSystemAdmin(user.getRole())) {
            remove(user, actor, item -> true);
        } else if (ManufacturerScope.isManufacturer(user)) {
            remove(user, actor, item -> UserPermissionOverride.ALLOW.equals(item.getEffect())
                    && !PermissionCatalog.makerAllowable(item.getMenuKey(), item.getAction()));
        }
    }

    private void remove(User user, String actor, Predicate<UserPermissionOverride> condition) {
        List<UserPermissionOverride> removed = repository.findByUserIdAndDeletedFalse(user.getId()).stream()
                .filter(condition)
                .toList();
        if (removed.isEmpty()) {
            return;
        }
        List<String> changes = new ArrayList<>();
        removed.forEach(item -> {
            markDeleted(item, actor);
            changes.add(item.getMenuKey() + ":" + item.getAction() + " " + item.getEffect() + " -> 역할 기본");
        });
        repository.saveAll(removed);
        applied(user, actor, changes);
    }

    private static void markDeleted(UserPermissionOverride item, String actor) {
        item.setDeleted(true);
        item.setUpdatedBy(actor);
        item.setUpdatedAt(LocalDateTime.now());
    }

    private void applied(User user, String actor, List<String> changes) {
        if (changes.isEmpty()) {
            return;
        }
        permissionService.forgetOverrides(user.getId());
        for (String name : List.of("dashboard", "dashboard_stats")) {
            org.springframework.cache.Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
        auditLogService.logAction(actor, "USER_PERMISSION_UPDATE", "계정별 권한 변경",
                String.format("사용자 ID:%d 계정별 권한 변경: %s", user.getId(), String.join(", ", changes)));
    }

    private User target(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("사용자를 찾을 수 없습니다."));
    }
}
