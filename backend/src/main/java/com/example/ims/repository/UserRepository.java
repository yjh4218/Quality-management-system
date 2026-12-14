package com.example.ims.repository;

import com.example.ims.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 시스템 사용자 계정 및 수신자 주소록({@link User}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link User} (`users`)
 * [주요 조회 패턴] 계정명/이메일/토큰 조회, 승인대기·회사별 활성 사용자 조회, 사내/전체 수신자 자동완성 검색(`CAST(:kw AS string)`으로 PostgreSQL `lower(bytea)` 회피)
 */
public interface UserRepository extends JpaRepository<User, Long> {
        Optional<User> findByUsername(String username);
        Optional<User> findByVerificationToken(String token);
        Optional<User> findByEmail(String email);

        List<User> findByEnabledFalse();
        List<User> findByCompanyName(String companyName);
        List<User> findByEnabledTrueAndCompanyNameIgnoreCaseAndDepartmentIgnoreCase(String companyName, String department);

        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND LOWER(u.companyName) = LOWER(CAST(:companyName AS string)) AND u.role LIKE '%ROLE_ADMIN%' ORDER BY u.id ASC")
        List<User> findActiveAdminsByCompany(@org.springframework.data.repository.query.Param("companyName") String companyName);

        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND u.role LIKE '%ROLE_ADMIN%' ORDER BY u.id ASC")
        List<User> findActiveAdmins();

        List<User> findByEnabledTrueAndEmailIsNotNull();
        List<User> findByEnabledTrueAndEmailIsNotNullAndCompanyName(String companyName);
        List<User> findByEnabledTrueAndEmailIsNotNullAndCompanyNameIn(java.util.Collection<String> companyNames);

        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE " +
                        "(CAST(:name AS string) IS NULL OR LOWER(u.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%'))) AND " +
                        "(CAST(:companyName AS string) IS NULL OR LOWER(u.companyName) LIKE LOWER(CONCAT('%', CAST(:companyName AS string), '%'))) AND " +
                        "(CAST(:department AS string) IS NULL OR LOWER(u.department) LIKE LOWER(CONCAT('%', CAST(:department AS string), '%'))) AND " +
                        "(:role IS NULL OR u.role = :role)")
        List<User> searchUsers(
                        @org.springframework.data.repository.query.Param("name") String name,
                        @org.springframework.data.repository.query.Param("companyName") String companyName,
                        @org.springframework.data.repository.query.Param("department") String department,
                        @org.springframework.data.repository.query.Param("role") String role);

        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND u.email IS NOT NULL AND TRIM(u.email) != '' AND (" +
                        "LOWER(u.name) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.companyName) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.department) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')))")
        List<User> searchActiveRecipients(@org.springframework.data.repository.query.Param("kw") String kw, org.springframework.data.domain.Pageable pageable);

        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND " +
                        "u.manufacturer IS NULL AND " +
                        "(u.role IS NULL OR (NOT LOWER(u.role) LIKE '%manufacturer%')) AND " +
                        "(CAST(:companyName AS string) IS NULL OR u.companyName = :companyName) AND (" +
                        ":kw IS NULL OR CAST(:kw AS string) = '' OR " +
                        "LOWER(u.name) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.department) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')))")
        List<User> searchActiveCompanyUsers(
                        @org.springframework.data.repository.query.Param("companyName") String companyName,
                        @org.springframework.data.repository.query.Param("kw") String kw,
                        org.springframework.data.domain.Pageable pageable);
}
