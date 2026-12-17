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
 * [주요 조회 정책] `@EntityGraph` 기반 부서·사용자 로딩, 부서/사용자/회사별 활성 역할 조회
 */
@Repository
public interface DepartmentRoleRepository extends JpaRepository<DepartmentRole, Long> {

    /**
     * 부서 ID와 역할 코드로 현재 활성화된 부서 역할 매핑을 단건 조회합니다.
     *
     * @param departmentId 부서 ID
     * @param roleCode 역할 코드
     * @return 활성 상태인 부서 역할 매핑 (Optional)
     */
    @EntityGraph(attributePaths = {"department", "user"})
    Optional<DepartmentRole> findByDepartmentIdAndRoleCodeAndIsActiveTrue(Long departmentId, String roleCode);

    /**
     * 특정 부서에 속한 모든 활성 역할 매핑 목록을 조회합니다.
     *
     * @param departmentId 부서 ID
     * @return 활성 부서 역할 목록
     */
    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentIdAndIsActiveTrue(Long departmentId);

    /**
     * 특정 부서의 전체 역할 매핑 이력을 시작일시 최신순으로 조회합니다.
     *
     * @param departmentId 부서 ID
     * @return 시작일시 내림차순 부서 역할 목록
     */
    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentIdOrderByStartedAtDesc(Long departmentId);

    /**
     * 특정 사용자에게 부여된 모든 활성 부서 역할 목록을 조회합니다.
     *
     * @param userId 사용자 ID
     * @return 사용자의 활성 부서 역할 목록
     */
    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByUserIdAndIsActiveTrue(Long userId);

    /**
     * 회사명을 기준으로 소속 부서들의 활성 역할 매핑 목록을 조회합니다.
     *
     * @param companyName 회사명
     * @return 해당 회사의 활성 부서 역할 목록
     */
    @EntityGraph(attributePaths = {"department", "user"})
    List<DepartmentRole> findByDepartmentCompanyNameAndIsActiveTrue(String companyName);
}
