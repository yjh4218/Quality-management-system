package com.example.ims.service;

import java.util.Set;
import com.example.ims.config.RoleConstants;
import com.example.ims.entity.Role;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.RoleRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 시스템 역할(Role) 및 메뉴·세부 권한 관리 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * Spring Security 기반 역할({@code ROLE_*})의 생성, 수정, 삭제, 권한 보유 여부 확인 및 변경 이력 조회를 담당합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>전체 역할 목록 캐싱 조회({@link #getAllRoles}) 및 단건 조회({@link #getRoleById})</li>
 *   <li>역할 생성/수정/삭제 및 {@code roles}, {@code dynamicMenusTree} 캐시·{@link PermissionService} 권한 캐시 무효화</li>
 *   <li>시스템 역할({@code isSystemRole}) 키 변경/삭제 방어 및 {@code ROLE_ADMIN} 메뉴 권한 누락 차단</li>
 *   <li>세부 권한 키 보유 여부 판별({@link #hasPermission})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 및 {@code roles} 캐시를 사용합니다.</li>
 *   <li>역할 변경 시 {@code EntityChangeEvent} 발행 및 {@link AuditLogService}에 변경 전/후 Diff를 기록합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link RoleRepository}, {@link PermissionService}, {@link AuditLogService}, {@link ApplicationEventPublisher}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RoleService {

    private static final ObjectReader PERMISSION_READER =
            new ObjectMapper().reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private final RoleRepository roleRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;
    private final PermissionService permissionService;

    /**
     * 등록된 모든 역할 목록을 캐시에서 조회합니다.
     *
     * @return 전체 역할 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "roles", key = "'all'")
    @Transactional(readOnly = true)
    public List<Role> getAllRoles() {
        return roleRepository.findAll();
    }

    /**
     * ID로 단일 역할을 조회합니다.
     *
     * @param id 역할 ID
     * @return 역할 엔티티 Optional
     */
    public Optional<Role> getRoleById(Long id) {
        return roleRepository.findById(id);
    }

    /**
     * 신규 역할을 생성하고 {@code ROLE_} 접두사 정규화 및 캐시 무효화를 수행합니다.
     *
     * @param role     생성할 역할 엔티티
     * @param modifier 생성자 사용자명
     * @return 저장된 역할 엔티티
     * @throws IllegalArgumentException 동일한 역할 키가 이미 존재하는 경우
     */
    @org.springframework.cache.annotation.CacheEvict(value = { "roles", "dynamicMenusTree" }, allEntries = true)
    @Transactional
    public Role createRole(Role role, String modifier) {
        // Automatically prefix with ROLE_ if missing for Spring Security consistency
        if (!role.getRoleKey().startsWith("ROLE_")) {
            role.setRoleKey("ROLE_" + role.getRoleKey().toUpperCase());
        } else {
            role.setRoleKey(role.getRoleKey().toUpperCase());
        }

        validateStorablePermissions(role.getRoleKey(), role.getAllowedMenus(), role.getAllowedPermissions(), null);

        if (roleRepository.existsByRoleKey(role.getRoleKey())) {
            throw new IllegalArgumentException("Role key already exists: " + role.getRoleKey());
        }

        Role saved = roleRepository.save(role);
        permissionService.invalidateCache();
        
        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ROLE")
                .entityId(saved.getId())
                .action("CREATE")
                .modifier(modifier)
                .description("Created new role: " + saved.getDisplayName())
                .newEntity(saved)
                .build());
        
        return saved;
    }

    /**
     * 기존 역할의 표시명, 설명, 메뉴 권한 및 세부 권한을 수정합니다.
     * 시스템 역할 불변성 및 {@code ROLE_ADMIN} 필수 메뉴 권한을 검증하며 변경 Diff를 감사 로그에 기록합니다.
     *
     * @param id          수정할 역할 ID
     * @param roleDetails 수정할 역할 정보
     * @param modifier    수정자 사용자명
     * @return 수정된 역할 엔티티
     * @throws IllegalArgumentException 역할 미존재 또는 {@code ROLE_ADMIN} 메뉴 권한 누락 시
     */
    @org.springframework.cache.annotation.CacheEvict(value = { "roles", "dynamicMenusTree" }, allEntries = true)
    @Transactional
    public Role updateRole(Long id, Role roleDetails, String modifier) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Role not found with id: " + id));

        Role oldSnapshot = Role.builder()
                .roleKey(role.getRoleKey())
                .displayName(role.getDisplayName())
                .description(role.getDescription())
                .isSystemRole(role.isSystemRole())
                .allowedMenus(role.getAllowedMenus())
                .allowedPermissions(role.getAllowedPermissions())
                .build();

        // System roles cannot have their key changed
        if (!role.isSystemRole()) {
            if (!roleDetails.getRoleKey().startsWith("ROLE_")) {
                role.setRoleKey("ROLE_" + roleDetails.getRoleKey().toUpperCase());
            } else {
                role.setRoleKey(roleDetails.getRoleKey().toUpperCase());
            }
        }
        
        role.setDisplayName(roleDetails.getDisplayName());
        role.setDescription(roleDetails.getDescription());
        // [SEC-09] 시스템 역할 플래그 불변성 보장 (기존 시스템 역할을 일반 역할로 강등 방지)
        if (role.isSystemRole()) {
            role.setSystemRole(true);
        } else {
            role.setSystemRole(roleDetails.isSystemRole());
        }

        // [SEC-09] ROLE_ADMIN의 경우 핵심 관리 권한 누락 방어
        if ("ROLE_ADMIN".equalsIgnoreCase(role.getRoleKey())) {
            if (roleDetails.getAllowedMenus() == null || roleDetails.getAllowedMenus().trim().isEmpty() || "{}".equals(roleDetails.getAllowedMenus().trim())) {
                throw new IllegalArgumentException("시스템 최고 관리자(ROLE_ADMIN)의 메뉴 권한은 비워둘 수 없습니다.");
            }
        }
        validateStorablePermissions(role.getRoleKey(), roleDetails.getAllowedMenus(),
                roleDetails.getAllowedPermissions(), oldSnapshot.getAllowedPermissions());
        role.setAllowedMenus(roleDetails.getAllowedMenus());
        role.setAllowedPermissions(roleDetails.getAllowedPermissions());
        
        Role updated = roleRepository.save(role);

        // AuditLog에 변경 전/후 권한 목록 Diff 명시적 적재
        try {
            String oldMenus = oldSnapshot.getAllowedMenus() != null ? String.join(",", oldSnapshot.getAllowedMenus()) : "";
            String newMenus = updated.getAllowedMenus() != null ? String.join(",", updated.getAllowedMenus()) : "";
            String oldPerms = oldSnapshot.getAllowedPermissions() != null ? String.join(",", oldSnapshot.getAllowedPermissions()) : "";
            String newPerms = updated.getAllowedPermissions() != null ? String.join(",", updated.getAllowedPermissions()) : "";

            String details = String.format(
                "역할 [%s](ID:%d) 권한 변경 완료 | [메뉴] 이전:(%s) -> 신규:(%s) | [세부권한] 이전:(%s) -> 신규:(%s)",
                updated.getDisplayName(), updated.getId(), oldMenus, newMenus, oldPerms, newPerms
            );

            auditLogService.logAction(
                modifier != null ? modifier : "SYSTEM",
                "ROLE_PERMISSIONS_UPDATE",
                "역할 권한 변경",
                details
            );
        } catch (Exception auditEx) {
            log.error("Failed to log audit for role permissions update", auditEx);
        }

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ROLE")
                .entityId(updated.getId())
                .action("UPDATE")
                .modifier(modifier)
                .description("Updated role: " + updated.getDisplayName())
                .oldEntity(oldSnapshot)
                .newEntity(updated)
                .build());

        permissionService.invalidateCache();
        return updated;
    }

    /** 역할에 저장할 수 있는 세부 권한. 화면의 목록과 서버가 검사하는 이름만 둔다. */
    private static final Set<String> STORABLE_PERMISSIONS = Set.of(
            "VIEW_CHANGE_HISTORY", "GRID_SYSTEM_LEGEND_VIEW", "GRID_SYSTEM_LEGEND_MANAGE", "AUDIT_DISCLOSE_MANAGE",
            "PRODUCT_DISCLOSE_MANAGE", "PRODUCT_MASTER_MANAGE", "DASHBOARD_QUALITY_VIEW", "DASHBOARD_SALES_VIEW",
            "PRODUCT_PACKAGING_VIEW", "PRODUCT_VENDOR_VIEW", "AUDIT_EDIT_APPROVED", "ANNOUNCEMENT_ALL_VIEW",
            "APPROVAL_PROD_AUDIT_ENABLE", "APPROVAL_CLAIM_ENABLE", "APPROVAL_MFG_AUDIT_ENABLE",
            "APPROVAL_MARKET_RELEASE_ENABLE", "INGREDIENT_SAFETY_VIEW", "INGREDIENT_SAFETY_SYNC", "MANUFACTURER_SCORECARD_VIEW",
            "AUDIT_VIEW", "AUDIT_MANAGE", "FACILITY_VIEW", "FACILITY_MANAGE", "VIEW_CAPA", "MANAGE_CAPA",
            "VIEW_COMPLAINT_SAFETY", "MANAGE_COMPLAINT_SAFETY", "VIEW_VIGILANCE", "MANAGE_VIGILANCE",
            "POLICY_VIEW", "POLICY_MANAGE");

    /**
     * 저장하기 전에 권한 값을 확인한다. 이미 저장돼 있던 값은 그대로 둘 수 있지만 {@code ROLE_} 값은 항상 거부한다.
     * 제조사 역할에는 제품 수정·삭제 권한을 저장하지 않는다.
     */
    private void validateStorablePermissions(String roleKey, String menusJson, String permsJson, String storedPermsJson) {
        List<String> requested = readList(permsJson);
        boolean unchanged = permsJson != null && permsJson.equals(storedPermsJson);
        if (requested == null && !unchanged) {
            throw new IllegalArgumentException("세부 권한은 목록 형식이어야 합니다.");
        }
        List<String> stored = readList(storedPermsJson);
        if (requested != null) {
            for (String key : requested) {
                if (key.toUpperCase(java.util.Locale.ROOT).startsWith("ROLE_")
                        || (!STORABLE_PERMISSIONS.contains(key) && (stored == null || !stored.contains(key)))) {
                    throw new IllegalArgumentException("저장할 수 없는 권한 키입니다: " + key);
                }
            }
        }
        if (roleKey.contains("MANUFACTURER") && (hasProductWrite(menusJson)
                || (requested != null && requested.contains("PRODUCT_MASTER_MANAGE")))) {
            throw new IllegalArgumentException("제조사 역할에는 제품 수정·삭제 권한을 저장할 수 없습니다.");
        }
    }

    /** 비어 있으면 빈 목록, 문자열 배열이 아니면 null. */
    private static List<String> readList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode items = PERMISSION_READER.readTree(json);
            if (!items.isArray()) return null;
            List<String> values = new java.util.ArrayList<>();
            for (JsonNode item : items) {
                if (!item.isTextual()) return null;
                values.add(item.textValue());
            }
            return values;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private static boolean hasProductWrite(String menusJson) {
        if (menusJson == null || !menusJson.trim().startsWith("{")) return false;
        try {
            JsonNode menus = PERMISSION_READER.readTree(menusJson);
            for (String menu : List.of("products", "medicalDevices")) {
                for (JsonNode action : menus.path(menu)) {
                    if (Set.of("EDIT", "DELETE", "CREATE").contains(action.asText().toUpperCase(java.util.Locale.ROOT))) return true;
                }
            }
            return false;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("메뉴 권한 형식이 올바르지 않습니다.");
        }
    }

    /**
     * 사용자 정의 역할을 삭제하고 관련 캐시를 무효화합니다. 시스템 기본 역할은 삭제할 수 없습니다.
     *
     * @param id       삭제할 역할 ID
     * @param modifier 삭제자 사용자명
     * @throws IllegalArgumentException 역할을 찾을 수 없는 경우
     * @throws IllegalStateException    시스템 기본 역할 삭제 시도 시
     */
    @org.springframework.cache.annotation.CacheEvict(value = { "roles", "dynamicMenusTree" }, allEntries = true)
    @Transactional
    public void deleteRole(Long id, String modifier) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Role not found with id: " + id));

        if (role.isSystemRole()) {
            throw new IllegalStateException("System roles cannot be deleted.");
        }

        // Check if any user is currently using this role
        // This is a simplified check assuming role is a string in User entity
        // If we move to a Many-to-Many, this check would be different.
        // For now, let's just warn or prevent if possible.
        // Since it's a string, we'll allow but log warning.
        
        roleRepository.delete(role);
        permissionService.invalidateCache();

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ROLE")
                .entityId(id)
                .action("DELETE")
                .modifier(modifier)
                .description("Deleted role: " + role.getDisplayName() + " (" + role.getRoleKey() + ")")
                .oldEntity(role)
                .build());
    }

    /**
     * 주어진 역할 키가 DB에 존재하는 유효한 역할인지 확인합니다.
     *
     * @param roleKey 역할 키 (예: {@code ROLE_QUALITY})
     * @return 존재 여부
     */
    public boolean isValidRole(String roleKey) {
        return roleRepository.existsByRoleKey(roleKey);
    }

    /**
     * 특정 역할의 감사 로그 이력을 조회합니다.
     *
     * @param id 역할 ID
     * @return 감사 로그 목록
     */
    public List<com.example.ims.entity.AuditLog> getRoleLogs(Long id) {
        return auditLogService.getLogsForEntity("ROLE", id);
    }

    /**
     * 지정된 역할 키가 특정 세부 권한 키({@code allowedPermissions})를 보유하고 있는지 확인합니다.
     *
     * @param roleKey       역할 키
     * @param permissionKey 세부 권한 키
     * @return 권한 보유 여부
     */
    @Transactional(readOnly = true)
    public boolean hasPermission(String roleKey, String permissionKey) {
        if (roleKey == null || permissionKey == null) return false;
        if (RoleConstants.isSystemAdmin(roleKey)) return true;
        
        Optional<Role> roleOpt = roleRepository.findByRoleKey(roleKey);
        if (roleOpt.isEmpty()) return false;
        
        String permissionsJson = roleOpt.get().getAllowedPermissions();
        if (permissionsJson == null || permissionsJson.isEmpty()) return false;
        if ("ALL".equalsIgnoreCase(permissionsJson)) return true;

        // JSON 문자열 배열의 항목이 정확히 같을 때만 허용한다. 읽을 수 없는 값은 거부.
        try {
            JsonNode items = PERMISSION_READER.readTree(permissionsJson);
            if (items.isArray()) {
                for (JsonNode item : items) {
                    String value = item.textValue();
                    if ("ALL".equals(value) || permissionKey.equals(value)) return true;
                }
                return false;
            }
        } catch (JsonProcessingException e) {
            // 아래에서 로그를 남기고 거부
        }
        log.warn("역할의 세부 권한 값을 JSON 배열로 읽을 수 없어 거부합니다. roleId={}", roleOpt.get().getId());
        return false;
    }
}
