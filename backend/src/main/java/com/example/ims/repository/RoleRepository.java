package com.example.ims.repository;

import com.example.ims.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] RBAC 역할 정의 및 동적 메뉴/액션 권한({@link Role}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Role} (`roles`)
 * [주요 조회 정책] `@Cacheable(value = "roles")` 기반 역할 키(`roleKey`) 단건 조회 및 존재 여부 확인
 */
public interface RoleRepository extends JpaRepository<Role, Long> {
    /**
     * 역할 키(`roleKey`)로 RBAC 역할 정보를 단건 조회하며 결과를 `"roles"` 캐시에 저장합니다(null 제외).
     *
     * @param roleKey 역할 식별 키
     * @return 일치하는 역할 Optional
     */
    @org.springframework.cache.annotation.Cacheable(value = "roles", key = "#roleKey", unless = "#result == null")
    Optional<Role> findByRoleKey(String roleKey);

    /**
     * 특정 역할 키(`roleKey`)의 존재 여부를 확인합니다.
     *
     * @param roleKey 역할 식별 키
     * @return 존재 여부
     */
    boolean existsByRoleKey(String roleKey);
}
