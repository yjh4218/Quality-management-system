package com.example.ims.repository;

import com.example.ims.entity.DepartmentRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 부서별 역할·결재권자 매핑({@link DepartmentRole}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DepartmentRole} (`department_roles`)
 * [주요 조회 패턴] `@EntityGraph` 기반 부서·사용자 로딩, 부서/사용자/회사별 활성 역할 조회
 */
@Repository
public interface DepartmentRoleRepository extends JpaRepository<DepartmentRole, Long> {

    @EntityGraph(attributePaths = {"department", "user"})
    Optional<DepartmentRole> findByDepartmentIdAndRoleCodeAndIsActiveTrue(Long departmentId, String roleCode);

    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentIdAndIsActiveTrue(Long departmentId);

    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentIdOrderByStartedAtDesc(Long departmentId);

    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByUserIdAndIsActiveTrue(Long userId);

    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentCompanyNameAndIsActiveTrue(String companyName);
}
