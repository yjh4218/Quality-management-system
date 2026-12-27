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
import org.springframework.context.ApplicationContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.Predicate;

/** 계정별 권한 항목의 조회·저장. 판정은 {@link PermissionService} 가 한다. */
@Service
@RequiredArgsConstructor
public class UserPermissionService {

    private static final Pattern CAN_ANY = Pattern.compile("canAny\\('(\\w+)'((?:\\s*,\\s*'\\w+')+)\\)");
    private static final Pattern CAN = Pattern.compile("can\\('(\\w+)',\\s*'(\\w+)'\\)");
    private static final Pattern QUOTED = Pattern.compile("'(\\w+)'");

    private final UserRepository userRepository;
    private final UserPermissionOverrideRepository repository;
    private final com.example.ims.repository.DynamicScreenRepository screenRepository;
    private final ApprovalStepInstanceRepository stepRepository;
    private final PermissionService permissionService;
    private final AuditLogService auditLogService;
    private final CacheManager cacheManager;
    private final ApplicationContext context;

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
        Map<String, String> screens = screenCells();
        view.put("items", repository.findByUserIdAndDeletedFalse(userId).stream()
                .filter(item -> known(screens, item.getMenuKey(), item.getAction()))
                .map(item -> Map.of("menuKey", item.getMenuKey(), "action", item.getAction(),
                        "effect", item.getEffect(), "reason", item.getReason()))
                .toList());
        Map<String, Set<String>> catalog = new LinkedHashMap<>(PermissionCatalog.MENUS);
        screens.keySet().forEach(key -> catalog.put(key, Set.of("VIEW")));
        view.put("catalog", catalog);
        view.put("screenLabels", screens);
        view.put("features", PermissionCatalog.FEATURES);
        List<String> makerAllowable = new ArrayList<>();
        PermissionCatalog.MENUS.forEach((menu, actions) -> actions.stream()
                .filter(action -> PermissionCatalog.makerAllowable(menu, action))
                .forEach(action -> makerAllowable.add(menu + ":" + action)));
        PermissionCatalog.FEATURES.stream()
                .filter(key -> PermissionCatalog.makerAllowable(key, PermissionCatalog.FEATURE_ACTION))
                .forEach(key -> makerAllowable.add(key + ":" + PermissionCatalog.FEATURE_ACTION));
        view.put("makerAllowable", makerAllowable);
        view.put("screenOnly", PermissionCatalog.SCREEN_ONLY);
        view.put("shared", sharedCells());
        view.put("pendingApprovals", stepRepository.findByAssigneeUserIdAndStatus(userId, "PENDING").size());
        return view;
    }

    @Transactional
    public void save(Long userId, List<Item> items, String removalReason, String actor) {
        User user = target(userId);
        if (RoleConstants.isSystemAdmin(user.getRole())) {
            throw new IllegalArgumentException("관리자 계정에는 계정별 권한을 저장할 수 없습니다.");
        }
        if (user.getUsername().equalsIgnoreCase(actor)) {
            throw new IllegalArgumentException("본인 계정의 권한은 바꿀 수 없습니다.");
        }
        boolean maker = ManufacturerScope.isManufacturer(user);
        Map<String, String> screens = screenCells();
        Map<String, Item> requested = new LinkedHashMap<>();
        for (Item item : items) {
            if (!known(screens, item.menuKey(), item.action())) {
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
            if (!known(screens, current.getMenuKey(), current.getAction())) {
                markDeleted(current, actor);
                removed.add(current);
                changes.add(key + " " + current.getEffect() + " -> 삭제 (사유: 없어진 권한 칸)");
                continue;
            }
            Item item = requested.get(key);
            if (item != null && item.effect().equals(current.getEffect())) {
                requested.remove(key);
                continue;
            }
            if (item == null && (removalReason == null || removalReason.isBlank())) {
                throw new IllegalArgumentException("되돌리는 사유를 입력해 주세요.");
            }
            before.put(key, current.getEffect());
            markDeleted(current, actor);
            removed.add(current);
            if (item == null) {
                changes.add(key + " " + current.getEffect() + " -> 역할 기본 (사유: " + removalReason.trim() + ")");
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

    /** 사용 중인 직접 만든 화면의 조회 칸과 화면 이름 */
    private Map<String, String> screenCells() {
        Map<String, String> cells = new LinkedHashMap<>();
        screenRepository.findByIsActiveTrue().forEach(screen -> {
            String key = PermissionCatalog.screenKey(screen.getScreenCode());
            if (PermissionCatalog.isScreenCell(key, "VIEW")) {
                cells.put(key, screen.getScreenName());
            }
        });
        return cells;
    }

    private static boolean known(Map<String, String> screens, String menuKey, String action) {
        return PermissionCatalog.contains(menuKey, action)
                || ("VIEW".equals(action) && screens.containsKey(menuKey));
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

    /**
     * 한 API 를 여러 메뉴가 함께 여는 칸. "메뉴:동작" 마다 같이 여는 다른 메뉴를 돌려준다.
     * 컨트롤러의 권한 조건에서 읽으므로 조건이 바뀌면 함께 바뀐다.
     */
    private Map<String, Set<String>> sharedCells() {
        Map<String, Set<String>> shared = new TreeMap<>();
        for (Object bean : context.getBeansWithAnnotation(RestController.class).values()) {
            for (Method method : ClassUtils.getUserClass(bean).getDeclaredMethods()) {
                PreAuthorize rule = method.getAnnotation(PreAuthorize.class);
                if (rule == null) {
                    continue;
                }
                Map<String, Set<String>> opened = new LinkedHashMap<>();
                Matcher any = CAN_ANY.matcher(rule.value());
                while (any.find()) {
                    Matcher menu = QUOTED.matcher(any.group(2));
                    while (menu.find()) {
                        opened.computeIfAbsent(any.group(1), k -> new LinkedHashSet<>()).add(menu.group(1));
                    }
                }
                Matcher one = CAN.matcher(rule.value());
                while (one.find()) {
                    opened.computeIfAbsent(one.group(2), k -> new LinkedHashSet<>()).add(one.group(1));
                }
                opened.forEach((action, menus) -> menus.forEach(menu -> menus.stream()
                        .filter(other -> !other.equals(menu))
                        .forEach(other -> shared.computeIfAbsent(menu + ":" + action, k -> new TreeSet<>()).add(other))));
            }
        }
        return shared;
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
            changes.add(item.getMenuKey() + ":" + item.getAction() + " " + item.getEffect()
                    + " -> 역할 기본 (사유: 역할·부서 변경)");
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
