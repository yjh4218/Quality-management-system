package com.example.ims.repository;

import com.example.ims.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] RBAC 역할 정의 및 동적 메뉴/액션 권한({@link Role}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Role} (`roles`)
 * [주요 조회 패턴] `@Cacheable(value = "roles")` 기반 역할 키(`roleKey`) 단건 조회 및 존재 여부 확인
 */
public interface RoleRepository extends JpaRepository<Role, Long> {
    @org.springframework.cache.annotation.Cacheable(value = "roles", key = "#roleKey", unless = "#result == null")
    Optional<Role> findByRoleKey(String roleKey);
    boolean existsByRoleKey(String roleKey);
}
