package com.example.ims.service;

import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Spring Security 인증 과정에서 사용자 정보와 동적 RBAC 권한을 로드하는 {@link UserDetailsService} 구현체입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 사용자 계정명(username)으로 {@link User}와 매핑된 {@link Role}을 조회하여
 * 기본 역할, 메뉴별 접근 권한({@code MENU_<KEY>_<ACTION>}), 세부 기능 권한을 {@link UserDetails}로 변환합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>사용자 계정 조회 및 잠금/활성화 상태 반영</li>
 *   <li>{@code Role.allowedMenus} JSON 파싱을 통한 메뉴 권한 부여</li>
 *   <li>{@code Role.allowedPermissions} JSON 파싱을 통한 기능 권한 부여</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>계정 미존재 시 {@link UsernameNotFoundException} 발생</li>
 *   <li>JSON 권한 파싱 실패 시 인증 전체를 중단하지 않고 에러 로그만 기록하여 안전하게 기본 역할 유지</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link UserRepository}, {@link PermissionService}, {@link ObjectMapper}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PermissionService permissionService;
    private final ObjectMapper objectMapper;

    /**
     * 사용자명으로 계정 정보 및 동적 RBAC 권한 목록을 로드합니다.
     *
     * @param username 로그인 사용자 계정명
     * @return Spring Security {@link UserDetails} 객체
     * @throws UsernameNotFoundException 해당 계정명을 찾을 수 없는 경우
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with username: " + username));

        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        
        // 1. Add Primary Role (e.g. ROLE_ADMIN, ROLE_USER)
        PermissionService.EffectivePermissions effective = permissionService.effectivePermissions(user);
        String roleKey = effective.roleKey();
        if (roleKey != null) {
            log.debug("[RBAC] User '{}' has primary role: {}", username, roleKey);
            authorities.add(new SimpleGrantedAuthority(roleKey));
            
            // 2. Add Dynamic Authorities from Role JSON Mapping
            java.util.Optional.ofNullable(effective.role()).ifPresentOrElse(roleEntity -> {
                log.debug("[RBAC] Found Role entity for '{}'. Parsing dynamic permissions...", roleKey);
                addDynamicAuthorities(authorities, roleEntity);
            }, () -> {
                log.warn("[RBAC] Role entity NOT found for '{}' in database.", roleKey);
            });
        }
        
        log.debug("[RBAC] Final Authorities for '{}': {}", username, authorities);

        return org.springframework.security.core.userdetails.User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .accountLocked(user.isLocked())
                .disabled(!user.isEnabled())
                .authorities(authorities)
                .build();
    }

    /**
     * {@link Role} 엔티티의 JSON 필드({@code allowedMenus}, {@code allowedPermissions})를 파싱하여 권한 목록에 추가합니다.
     *
     * @param authorities 누적할 GrantedAuthority 목록
     * @param role        사용자 역할 엔티티
     */
    private void addDynamicAuthorities(List<SimpleGrantedAuthority> authorities, Role role) {
        try {
            // Parse Menus: {"dashboard":["VIEW"],"users":["VIEW","EDIT"]...}
            if (role.getAllowedMenus() != null && !role.getAllowedMenus().isEmpty()) {
                JsonNode menuNodes = objectMapper.readTree(role.getAllowedMenus());
                menuNodes.fields().forEachRemaining(entry -> {
                    String menuKey = entry.getKey().toUpperCase();
                    JsonNode permissions = entry.getValue();
                    if (permissions.isArray()) {
                        permissions.forEach(p -> {
                            String action = p.asText().toUpperCase();
                            String authority = "MENU_" + menuKey + "_" + action;
                            authorities.add(new SimpleGrantedAuthority(authority));
                        });
                    }
                });
            }

            // Parse Permissions: ["PERM1", "PERM2"...]
            if (role.getAllowedPermissions() != null && !role.getAllowedPermissions().isEmpty()) {
                JsonNode permNodes = objectMapper.readTree(role.getAllowedPermissions());
                if (permNodes.isArray()) {
                    permNodes.forEach(p -> {
                        authorities.add(new SimpleGrantedAuthority(p.asText().toUpperCase()));
                    });
                }
            }
        } catch (Exception e) {
            log.error("Failed to parse dynamic authorities for role: {}", role.getRoleKey(), e);
        }
    }
}
