package com.example.ims.service;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.entity.Role;
import com.example.ims.repository.RoleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.example.ims.config.RoleConstants;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.UserPermissionOverrideRepository;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * SpEL 기반 세밀한 메뉴·액션 권한 검증 서비스 (빈 이름: {@code perm})
 *
 * <p><b>[기능 정의]</b><br>
 * Spring Security {@code @PreAuthorize("@perm.can(...)")} 표현식에서 호출되어 현재 인증 사용자의 메뉴별 액션 권한을 판별합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>단일 메뉴·액션 권한 확인({@link #can}) 및 복수 메뉴 OR 조건 권한 확인({@link #canAny})</li>
 *   <li>역할(Role)의 {@code allowedMenus} JSON 파싱 및 {@code CREATE} 요청 시 {@code EDIT} 권한 호환 처리</li>
 *   <li>역할 변경 시 권한 캐시 즉시 무효화({@link #invalidateCache})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>관리자({@code ROLE_ADMIN} / {@code ADMIN})는 별도 메뉴 검사 없이 즉시 허용합니다.</li>
 *   <li>Caffeine 캐시({@code roleKey:menuKey:action})를 통해 권한 조회 결과를 5분간 캐싱하여 DB 부하를 최소화합니다.</li>
 *   <li>역할 정보 수정/삭제 시 {@link #invalidateCache()} 호출로 캐시 정합성을 유지합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link UserRepository}, {@link RoleRepository}, {@link RoleConstants}, {@link ObjectMapper}
 */
@Service("perm")
@RequiredArgsConstructor
public class PermissionService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ObjectMapper objectMapper;
    private final CacheManager cacheManager;
    private final UserPermissionOverrideRepository overrideRepository;

    private static final String OVERRIDES_ATTRIBUTE = PermissionService.class.getName() + ".overrides.";

    // roleKey + ":" + menuKey + ":" + action 결과를 5분간 캐싱
    private final Cache<String, Boolean> permCache = Caffeine.newBuilder()
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .maximumSize(5000)
            .build();

    /**
     * 지정된 메뉴 키 목록 중 하나라도 해당 액션 권한이 있는지 확인합니다.
     *
     * @param action   요청 액션 (예: {@code VIEW}, {@code CREATE}, {@code EDIT}, {@code DELETE})
     * @param menuKeys 확인할 메뉴 키 가변 인자
     * @return 하나 이상의 메뉴에 권한이 있으면 {@code true}
     */
    public boolean canAny(String action, String... menuKeys) {
        if (menuKeys == null) return false;
        for (String menuKey : menuKeys) {
            if (can(menuKey, action)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 현재 로그인한 사용자가 특정 메뉴에 대해 지정된 액션을 수행할 권한이 있는지 확인합니다.
     *
     * @param menuKey 메뉴 식별 키
     * @param action  요청 액션 (예: {@code VIEW}, {@code CREATE}, {@code EDIT}, {@code DELETE})
     * @return 권한 보유 여부
     */
    public boolean can(String menuKey, String action) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return false;
        
        String username = auth.getName();
        if ("anonymousUser".equals(username)) return false;

        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null || !user.isEnabled() || user.getRole() == null) return false;

        // Admin checks using Authorities exact match or User.role string
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()) || RoleConstants.ADMIN_NAME.equals(a.getAuthority()));
        if (isAdmin || user.getRole().equals(RoleConstants.ADMIN_NAME) || user.getRole().equals(RoleConstants.ADMIN)) return true;

        return userCan(user, menuKey, action);
    }

    /** 로그인 사용자가 아닌 특정 계정의 칸을 확인합니다. 계정 단위 판정은 여기 한곳에서 합니다. */
    public boolean userCan(User user, String menuKey, String action) {
        if (user == null || !user.isEnabled()) return false;
        return cellCan(user, menuKey, action);
    }

    /** 활성 여부를 따로 확인한 계정의 칸(역할과 계정별 항목). */
    public boolean cellCan(User user, String menuKey, String action) {
        if (user == null || user.getRole() == null) return false;
        if (RoleConstants.isSystemAdmin(user.getRole())) return true;
        Overrides overrides = overridesOf(user);
        if (overrides.denied(menuKey, action)) return false;
        return overrides.allowed(menuKey, action) || roleCan(ManufacturerScope.effectiveRole(user), menuKey, action);
    }

    /** 계정의 추가·차단 항목. 키는 "메뉴:동작". */
    private record Overrides(Set<String> allow, Set<String> deny) {
        static final Overrides NONE = new Overrides(Set.of(), Set.of());

        boolean isEmpty() {
            return allow.isEmpty() && deny.isEmpty();
        }

        /** 조회를 차단하면 그 메뉴 전체가, 수정을 차단하면 등록도 닫힌다. */
        boolean denied(String menuKey, String action) {
            return deny.contains(menuKey + ":VIEW") || deny.contains(menuKey + ":" + action)
                    || ("CREATE".equals(action) && deny.contains(menuKey + ":EDIT"));
        }

        boolean allowed(String menuKey, String action) {
            return allow.contains(menuKey + ":" + action)
                    || ("CREATE".equals(action) && allow.contains(menuKey + ":EDIT"));
        }
    }

    /** 요청마다 한 번만 읽는다. */
    private Overrides overridesOf(User user) {
        if (user.getId() == null || user.getRole() == null || RoleConstants.isSystemAdmin(user.getRole())) {
            return Overrides.NONE;
        }
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        String name = OVERRIDES_ATTRIBUTE + user.getId();
        if (request != null && request.getAttribute(name, RequestAttributes.SCOPE_REQUEST) instanceof Overrides cached) {
            return cached;
        }
        boolean maker = ManufacturerScope.isManufacturer(user);
        Set<String> allow = new HashSet<>();
        Set<String> deny = new HashSet<>();
        for (UserPermissionOverride item : overrideRepository.findByUserIdAndDeletedFalse(user.getId())) {
            String key = item.getMenuKey() + ":" + item.getAction();
            if (UserPermissionOverride.DENY.equals(item.getEffect())) {
                deny.add(key);
            } else if ((PermissionCatalog.contains(item.getMenuKey(), item.getAction())
                    || PermissionCatalog.isScreenCell(item.getMenuKey(), item.getAction()))
                    && (!maker || PermissionCatalog.makerAllowable(item.getMenuKey(), item.getAction()))) {
                allow.add(key);
            }
        }
        Overrides overrides = new Overrides(allow, deny);
        if (request != null) {
            request.setAttribute(name, overrides, RequestAttributes.SCOPE_REQUEST);
        }
        return overrides;
    }

    /** 기능 권한의 계정 항목: 추가면 참, 차단이면 거짓, 없으면 null(역할을 따른다). */
    public Boolean featureOverride(User user, String permissionKey) {
        if (user == null) return null;
        Overrides overrides = overridesOf(user);
        if (overrides.denied(permissionKey, PermissionCatalog.FEATURE_ACTION)) return false;
        return overrides.allowed(permissionKey, PermissionCatalog.FEATURE_ACTION) ? true : null;
    }

    /** 계정 항목을 바꾼 요청에서 다시 읽게 한다. */
    public void forgetOverrides(Long userId) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.removeAttribute(OVERRIDES_ATTRIBUTE + userId, RequestAttributes.SCOPE_REQUEST);
        }
    }

    /** 역할(쉼표 구분) 중 하나라도 메뉴의 해당 칸이 켜져 있는지 확인합니다. */
    public boolean roleCan(String roles, String menuKey, String action) {
        if (roles == null) return false;
        if (RoleConstants.isSystemAdmin(roles)) return true;
        for (String key : roles.split(",")) {
            String roleKey = key.trim();
            if (!roleKey.startsWith("ROLE_")) {
                roleKey = "ROLE_" + roleKey;
            }

            String cacheKey = roleKey + ":" + menuKey + ":" + action;
            Boolean cached = permCache.getIfPresent(cacheKey);
            if (cached != null) {
                if (cached) return true;
                continue;
            }
            
            final String finalRoleKey = roleKey;
            Role role = roleRepository.findByRoleKey(finalRoleKey).orElse(null);
            if (role == null) {
                permCache.put(cacheKey, false);
                continue;
            }

            boolean hasPerm = checkRolePermission(role, menuKey, action);
            permCache.put(cacheKey, hasPerm);
            if (hasPerm) return true;
        }

        return false;
    }

    private boolean checkRolePermission(Role role, String menuKey, String action) {
        if (role.getAllowedMenus() == null) return false;
        try {
            String json = role.getAllowedMenus().trim();
            if (json.startsWith("{")) {
                Map<String, Object> map = objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
                Object val = map.get(menuKey);
                if (val instanceof List) {
                    List<?> list = (List<?>) val;
                    if (list.contains(action)) {
                        return true;
                    }
                    // [SEC-01] CREATE 액션 요청 시 EDIT 권한이 부여되어 있다면 생성 권한 허용 (표준 CRUD 호환)
                    if ("CREATE".equalsIgnoreCase(action) && list.contains("EDIT")) {
                        return true;
                    }
                    return false;
                }
            } else if (json.contains(menuKey) && "VIEW".equals(action)) {
                return true;
            }
        } catch (Exception e) {
            // Fallback for parsing errors
        }
        return false;
    }

    /** 적용 역할에 기능 권한 키가 있는지 저장된 값으로 확인한다. 시스템 관리자는 항상 참. */
    public boolean has(String permissionKey) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return false;
        if (auth.getAuthorities().stream().anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()))) return true;
        return userRepository.findByUsername(auth.getName())
                .map(user -> effectivePermissions(user).allowedPermissions())
                .map(json -> json.contains("\"" + permissionKey + "\""))
                .orElse(false);
    }

    /** 제품 조회 칸. 제조사는 칸을 꺼도 생산감리·품질·클레임 화면에서 자사 품목을 읽는다. */
    public boolean canReadProducts() {
        return can("products", "VIEW")
                || (isManufacturer() && canAny("VIEW", "qualityPhotoAudit", "quality", "claims"));
    }

    /** 역할 권한과 별개로, 전사 공통 기준처럼 제조사 계정에 열지 않는 작업에 쓴다. */
    public boolean isManufacturer() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        if (auth.getAuthorities().stream().anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()))) return false;
        if (auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().startsWith("ROLE_") && a.getAuthority().contains("MANUFACTURER"))) return true;
        return userRepository.findByUsername(auth.getName()).map(ManufacturerScope::isManufacturer).orElse(false);
    }

    /** 계정에 실제로 적용되는 역할과 그 역할 정의. 로그인 권한 목록과 /api/auth/me 가 함께 쓴다. */
    public record EffectivePermissions(String roleKey, Role role, String allowedMenus, String allowedPermissions) {
    }

    public EffectivePermissions effectivePermissions(User user) {
        String roleKey = ManufacturerScope.effectiveRole(user);
        Role role = roleKey == null ? null : roleRepository.findByRoleKey(roleKey).orElse(null);
        String menus = role == null ? null : role.getAllowedMenus();
        String permissions = role == null ? null : role.getAllowedPermissions();
        Overrides overrides = overridesOf(user);
        if (!overrides.isEmpty()) {
            menus = mergeMenus(menus, overrides);
            permissions = mergePermissions(permissions, overrides);
        }
        return new EffectivePermissions(roleKey, role, menus, permissions);
    }

    /** 역할 칸에 추가를 합치고 마지막에 차단을 뺀다. */
    private String mergeMenus(String roleMenus, Overrides overrides) {
        Map<String, Set<String>> menus = new LinkedHashMap<>();
        String json = roleMenus == null ? "" : roleMenus.trim();
        try {
            if (json.startsWith("{")) {
                Map<String, Object> map = objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, Object>>() {});
                map.forEach((menu, actions) -> {
                    if (actions instanceof List<?> list) {
                        menus.put(menu, list.stream().map(String::valueOf).collect(Collectors.toCollection(LinkedHashSet::new)));
                    }
                });
            } else {
                for (String menu : json.split(",")) {
                    if (!menu.isBlank()) menus.put(menu.trim(), new LinkedHashSet<>(List.of("VIEW")));
                }
            }
            for (String key : overrides.allow()) {
                String[] part = key.split(":", 2);
                if (!PermissionCatalog.FEATURE_ACTION.equals(part[1])) {
                    menus.computeIfAbsent(part[0], k -> new LinkedHashSet<>()).add(part[1]);
                }
            }
            menus.forEach((menu, actions) -> actions.removeIf(action -> overrides.denied(menu, action)));
            menus.values().removeIf(Set::isEmpty);
            return objectMapper.writeValueAsString(menus);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            // 읽을 수 없는 값은 열지 않는다
            return "{}";
        }
    }

    private String mergePermissions(String rolePermissions, Overrides overrides) {
        Set<String> permissions = new LinkedHashSet<>();
        try {
            if (rolePermissions != null && !rolePermissions.isBlank()) {
                objectMapper.readTree(rolePermissions).forEach(node -> permissions.add(node.asText()));
            }
            for (String key : overrides.allow()) {
                String[] part = key.split(":", 2);
                if (PermissionCatalog.FEATURE_ACTION.equals(part[1])) permissions.add(part[0]);
            }
            permissions.removeIf(key -> overrides.denied(key, PermissionCatalog.FEATURE_ACTION));
            return objectMapper.writeValueAsString(permissions);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return "[]";
        }
    }

    /**
     * 역할 수정 또는 삭제 시 캐시된 모든 권한 판별 결과를 즉시 무효화합니다.
     */
    public void invalidateCache() {
        evictRoleCaches();
        // 커밋 전에 다른 요청이 이전 값을 다시 담을 수 있으므로 커밋 뒤에 한 번 더 비운다
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictRoleCaches();
                }
            });
        }
    }

    // 판별 결과는 "roles" 값으로 만들므로 "roles" 를 먼저 비운다
    private void evictRoleCaches() {
        org.springframework.cache.Cache roles = cacheManager.getCache("roles");
        if (roles != null) {
            roles.clear();
        }
        permCache.invalidateAll();
    }
}
