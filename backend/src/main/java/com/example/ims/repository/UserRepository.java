package com.example.ims.repository;

import com.example.ims.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 시스템 사용자 계정 및 수신자 주소록({@link User}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link User} (`users`)
 * [주요 조회 정책] 계정명/이메일/인증토큰 단건 조회, 승인대기·회사별 활성 사용자/관리자 조회, 사내/전체 수신자 자동완성 검색(`CAST(... AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피)
 */
public interface UserRepository extends JpaRepository<User, Long> {

        /**
         * 사용자 계정명(`username`)으로 사용자를 단건 조회합니다.
         *
         * @param username 사용자 계정명
         * @return 사용자 엔티티(Optional)
         */
        Optional<User> findByUsername(String username);

        /**
         * 이메일 인증 토큰(`verificationToken`)으로 사용자를 단건 조회합니다.
         *
         * @param token 이메일 인증 토큰
         * @return 사용자 엔티티(Optional)
         */
        Optional<User> findByVerificationToken(String token);

        /**
         * 이메일 주소(`email`)로 사용자를 단건 조회합니다.
         *
         * @param email 이메일 주소
         * @return 사용자 엔티티(Optional)
         */
        Optional<User> findByEmail(String email);

        /**
         * 비활성화(`enabled = false`, 승인 대기 등) 상태인 사용자 목록을 조회합니다.
         *
         * @return 비활성 사용자 목록
         */
        List<User> findByEnabledFalse();

        /**
         * 특정 회사명(`companyName`)에 소속된 전체 사용자 목록을 조회합니다.
         *
         * @param companyName 회사명
         * @return 해당 회사의 사용자 목록
         */
        List<User> findByCompanyName(String companyName);

        /**
         * 대소문자 구분 없이 회사명과 부서명이 일치하는 활성(`enabled = true`) 사용자 목록을 조회합니다.
         *
         * @param companyName 회사명
         * @param department  부서명
         * @return 활성 사용자 목록
         */
        List<User> findByEnabledTrueAndCompanyNameIgnoreCaseAndDepartmentIgnoreCase(String companyName, String department);

        /**
         * 특정 회사에 소속된 활성 관리자(`ROLE_ADMIN`) 목록을 ID 오름차순으로 조회합니다.
         * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:companyName AS string)`을 적용합니다.
         *
         * @param companyName 회사명
         * @return ID 오름차순으로 정렬된 해당 회사 활성 관리자 목록
         */
        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND LOWER(u.companyName) = LOWER(CAST(:companyName AS string)) AND u.role LIKE '%ROLE_ADMIN%' ORDER BY u.id ASC")
        List<User> findActiveAdminsByCompany(@org.springframework.data.repository.query.Param("companyName") String companyName);

        /**
         * 시스템 전체의 활성 관리자(`ROLE_ADMIN`) 목록을 ID 오름차순으로 조회합니다.
         *
         * @return ID 오름차순으로 정렬된 전체 활성 관리자 목록
         */
        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND u.role LIKE '%ROLE_ADMIN%' ORDER BY u.id ASC")
        List<User> findActiveAdmins();

        /**
         * 이메일이 등록되어 있는 모든 활성(`enabled = true`) 사용자 목록을 조회합니다.
         *
         * @return 이메일 발송 가능한 활성 사용자 목록
         */
        List<User> findByEnabledTrueAndEmailIsNotNull();

        /**
         * 특정 회사 소속 중 이메일이 등록되어 있는 활성 사용자 목록을 조회합니다.
         *
         * @param companyName 회사명
         * @return 해당 회사의 이메일 발송 가능 활성 사용자 목록
         */
        List<User> findByEnabledTrueAndEmailIsNotNullAndCompanyName(String companyName);

        /**
         * 여러 회사명 목록에 속하며 이메일이 등록되어 있는 활성 사용자 목록을 일괄(IN) 조회합니다.
         *
         * @param companyNames 회사명 컬렉션
         * @return 이메일 발송 가능한 활성 사용자 목록
         */
        List<User> findByEnabledTrueAndEmailIsNotNullAndCompanyNameIn(java.util.Collection<String> companyNames);

        /**
         * 이름, 회사명, 부서명, 역할 조건으로 사용자를 다중 조건 검색합니다.
         * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 문자열 파라미터에 `CAST(... AS string)`을 적용합니다.
         *
         * @param name        이름 검색어 (선택)
         * @param companyName 회사명 검색어 (선택)
         * @param department  부서명 검색어 (선택)
         * @param role        역할 문자열 (선택)
         * @return 검색 조건에 부합하는 사용자 목록
         */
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

        /**
         * 이메일이 유효한 활성 사용자를 대상으로 수신자 자동완성 검색을 수행합니다.
         * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:kw AS string)`을 적용합니다.
         *
         * @param kw       이름/회사명/부서/계정명/이메일 검색 키워드
         * @param pageable 페이징 및 건수 제한 정보
         * @return 수신자 후보 사용자 목록
         */
        @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.enabled = true AND u.email IS NOT NULL AND TRIM(u.email) != '' AND (" +
                        "LOWER(u.name) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.companyName) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.department) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')) OR " +
                        "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:kw AS string), '%')))")
        List<User> searchActiveRecipients(@org.springframework.data.repository.query.Param("kw") String kw, org.springframework.data.domain.Pageable pageable);

        /**
         * 제조사 계정(`manufacturer IS NOT NULL` 또는 `ROLE_MANUFACTURER`)을 제외한 사내 활성 사용자를 회사명 및 키워드로 검색합니다.
         * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:companyName AS string)`, `CAST(:kw AS string)`을 적용합니다.
         *
         * @param companyName 회사명 필터 (선택)
         * @param kw          이름/부서/계정명/이메일 검색 키워드 (선택)
         * @param pageable    페이징 및 건수 제한 정보
         * @return 사내 활성 사용자 목록
         */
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
