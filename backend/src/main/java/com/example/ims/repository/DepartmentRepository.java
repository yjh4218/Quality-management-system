package com.example.ims.repository;

import com.example.ims.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 회사별 부서/팀 마스터({@link Department}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Department} (`departments`)
 * [주요 조회 패턴] 회사명 기준 활성 부서 표시순서 오름차순 조회, 회사+코드/명칭 단건 조회 및 중복 검증
 */
@Repository
public interface DepartmentRepository extends JpaRepository<Department, Long> {
    List<Department> findByCompanyNameOrderByDisplayOrderAsc(String companyName);
    List<Department> findByCompanyNameAndIsActiveTrueOrderByDisplayOrderAsc(String companyName);
    Optional<Department> findByCompanyNameAndCode(String companyName, String code);
    Optional<Department> findByCompanyNameAndName(String companyName, String name);
    boolean existsByCompanyNameAndCode(String companyName, String code);
}
