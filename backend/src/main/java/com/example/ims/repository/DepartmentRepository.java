package com.example.ims.repository;

import com.example.ims.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 회사별 부서/팀 마스터({@link Department}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Department} (`departments`)
 * [주요 조회 정책] 회사명 기준 활성 부서 표시순서 오름차순 조회, 회사+코드/명칭 단건 조회 및 중복 검증
 */
@Repository
public interface DepartmentRepository extends JpaRepository<Department, Long> {
    /**
     * 회사명에 속한 모든 부서를 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @param companyName 회사명
     * @return 표시순서 오름차순의 회사별 부서 목록
     */
    List<Department> findByCompanyNameOrderByDisplayOrderAsc(String companyName);

    /**
     * 회사명에 속한 활성 상태(`isActive = true`) 부서만 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @param companyName 회사명
     * @return 표시순서 오름차순의 활성 부서 목록
     */
    List<Department> findByCompanyNameAndIsActiveTrueOrderByDisplayOrderAsc(String companyName);

    /**
     * 회사명과 부서 코드 조합으로 부서를 단건 조회합니다.
     *
     * @param companyName 회사명
     * @param code        부서 코드
     * @return 조회된 부서(없으면 빈 Optional)
     */
    Optional<Department> findByCompanyNameAndCode(String companyName, String code);

    /**
     * 회사명과 부서명 조합으로 부서를 단건 조회합니다.
     *
     * @param companyName 회사명
     * @param name        부서명
     * @return 조회된 부서(없으면 빈 Optional)
     */
    Optional<Department> findByCompanyNameAndName(String companyName, String name);

    /**
     * 동일 회사 내에 해당 부서 코드가 이미 존재하는지 확인합니다.
     *
     * @param companyName 회사명
     * @param code        부서 코드
     * @return 중복 존재 여부
     */
    boolean existsByCompanyNameAndCode(String companyName, String code);
}
