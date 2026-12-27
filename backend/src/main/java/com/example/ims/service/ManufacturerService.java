package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.entity.Manufacturer;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import com.example.ims.dto.ManufacturerScorecardDto;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.entity.Claim;
import com.example.ims.repository.ManufacturerAuditRepository;
import com.example.ims.repository.ClaimRepository;
import java.time.LocalDate;
import java.util.List;

/**
 * 제조사 마스터 정보 및 평가 스코어카드 관리 서비스.
 *
 * <p>[기능 정의]
 * 제조사 기본 정보 CRUD, Soft Delete/복구/완전 삭제, 제조사별 평가 스코어카드 산출 및 부서별 담당자 이메일 조회를 제공한다.</p>
 *
 * <p>[주요 역할]
 * - 제조사 실사(Audit) 점수 및 최근 1년 클레임 건수 기반 스코어카드(점수/등급) 산출
 * - 제조사 목록 조회(전체 및 페이징) 시 제조사 계정에 대한 데이터 격리(IDOR 방지) 필터링
 * - 제조사 등록/수정 시 첨부파일 연관관계 설정, 감사 로그 기록 및 기본 부서 시딩
 * - Soft Delete, 복구 및 관리자 전용 Hard Delete 처리</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 조회 메서드에 {@code @Transactional(readOnly = true)} 적용 및 {@code manufacturers} 캐시({@code @Cacheable}/{@code @CacheEvict}) 활용
 * - 제조사(ROLE_MANUFACTURER 또는 부서명 '제조사') 계정은 본인 소속 제조사 데이터만 조회되도록 격리
 * - 완전 삭제(Hard Delete)는 ADMIN 권한 보유자만 수행 가능</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link ManufacturerRepository}, {@link AuditLogService}, {@link UserRepository}, {@link ManufacturerAuditRepository}, {@link ClaimRepository}, {@link DepartmentService}</p>
 */
@Service
@RequiredArgsConstructor
public class ManufacturerService {

    private final ManufacturerRepository manufacturerRepository;
    private final AuditLogService auditLogService;
    private final UserRepository userRepository;
    private final ManufacturerAuditRepository manufacturerAuditRepository;
    private final ClaimRepository claimRepository;
    private final DepartmentService departmentService;
    private final FileStorageService fileStorageService;

    /**
     * 제조사의 실사 점수와 최근 1년 클레임 건수를 종합하여 스코어카드 및 등급(A~D)을 산출한다.
     *
     * @param manufacturerId 평가 대상 제조사 ID
     * @return 감사 평균 점수, 클레임 감점, 최종 점수 및 등급이 포함된 {@link ManufacturerScorecardDto}
     * @throws RuntimeException 제조사를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public ManufacturerScorecardDto getScorecard(Long manufacturerId) {
        Manufacturer mfr = getById(manufacturerId);
        
        // 1. Audit scores
        List<ManufacturerAudit> audits = manufacturerAuditRepository.findByManufacturerId(manufacturerId);
        double avgAuditScore = 100.0;
        if (!audits.isEmpty()) {
            double total = audits.stream().mapToDouble(ManufacturerAudit::getTotalScore).sum();
            avgAuditScore = total / audits.size();
        }

        // 2. Claim counts within 1 year
        LocalDate oneYearAgo = LocalDate.now().minusYears(1);
        List<Claim> claims = claimRepository.findByManufacturer(mfr.getName());
        int recentClaimCount = (int) claims.stream()
                .filter(c -> c.getReceiptDate() != null && c.getReceiptDate().isAfter(oneYearAgo))
                .count();

        // 3. Deductions (2 points per claim, max deduction 30)
        double claimDeduction = Math.min(recentClaimCount * 2.0, 30.0);

        // 4. Final Score & Grade
        double finalScore = Math.max(avgAuditScore - claimDeduction, 0.0);
        String grade = "D";
        if (finalScore >= 90.0) grade = "A";
        else if (finalScore >= 80.0) grade = "B";
        else if (finalScore >= 70.0) grade = "C";

        return ManufacturerScorecardDto.builder()
                .manufacturerId(manufacturerId)
                .manufacturerName(mfr.getName())
                .auditCount(audits.size())
                .averageAuditScore(avgAuditScore)
                .claimCount(recentClaimCount)
                .claimDeduction(claimDeduction)
                .finalScore(finalScore)
                .grade(grade)
                .build();
    }

    /**
     * 활성 상태의 제조사 전체 목록을 조회한다(캐시 적용).
     * 제조사 소속 사용자인 경우 본인 소속 제조사만 반환하여 IDOR을 방지한다.
     *
     * @param username 요청 사용자 계정명
     * @return 활성 제조사 엔티티 목록
     * @throws org.springframework.security.core.userdetails.UsernameNotFoundException 사용자를 찾을 수 없는 경우
     */
    @org.springframework.cache.annotation.Cacheable(value = "manufacturers", key = "#username != null ? #username : 'all'")
    @Transactional(readOnly = true)
    public List<Manufacturer> getAll(String username) {
        com.example.ims.entity.User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException("User not found"));

        boolean isManufacturer = com.example.ims.service.ManufacturerScope.isManufacturer(user);
        
        if (isManufacturer) {
            String mfrName = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                    ? user.getManufacturer().getName().trim()
                    : (user.getCompanyName() != null ? user.getCompanyName().trim() : null);
            if (mfrName != null && !mfrName.isBlank()) {
                return manufacturerRepository.findByActiveTrueAndDeletedFalseAndName(mfrName);
            }
            return java.util.Collections.emptyList();
        }
        return manufacturerRepository.findByActiveTrueAndDeletedFalse();
    }

    /**
     * 활성 상태의 제조사 목록을 페이징 조회한다.
     * 제조사 소속 사용자인 경우 본인 소속 제조사만 필터링한다.
     *
     * @param username 요청 사용자 계정명 (null 가능)
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 제조사 목록
     */
    public org.springframework.data.domain.Page<Manufacturer> getAllPaged(String username, org.springframework.data.domain.Pageable pageable) {
        if (username != null) {
            com.example.ims.entity.User user = userRepository.findByUsername(username).orElse(null);
            if (user != null) {
                boolean isManufacturer = com.example.ims.service.ManufacturerScope.isManufacturer(user);
                if (isManufacturer) {
                    String mfrName = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                            ? user.getManufacturer().getName().trim()
                            : (user.getCompanyName() != null ? user.getCompanyName().trim() : null);
                    if (mfrName != null && !mfrName.isBlank()) {
                        return manufacturerRepository.findByActiveTrueAndDeletedFalseAndName(mfrName, pageable);
                    }
                    return new org.springframework.data.domain.PageImpl<>(java.util.Collections.emptyList(), pageable, 0);
                }
            }
        }
        return manufacturerRepository.findByActiveTrueAndIsDeletedFalse(pageable);
    }

    /**
     * 제조사 정보를 신규 등록하거나 수정하고 감사 로그를 기록한다.
     * 신규 등록 시 해당 제조사의 기본 부서 데이터를 시딩하며 {@code manufacturers} 캐시를 무효화한다.
     *
     * @param manufacturer 저장할 제조사 엔티티
     * @param username     작업 수행자 계정명
     * @return 저장된 제조사 엔티티
     */
    @org.springframework.cache.annotation.CacheEvict(value = "manufacturers", allEntries = true)
    @Transactional
    public Manufacturer save(Manufacturer manufacturer, String username) {
        if (manufacturer.getFiles() != null) {
            manufacturer.getFiles().forEach(file -> {
                file.setManufacturer(manufacturer);
                fileStorageService.originalFileName(file.getFilePath()).ifPresent(file::setFileName);
            });
        }
        
        boolean isNew = manufacturer.getId() == null;
        Manufacturer oldManufacturer = isNew ? null : getById(manufacturer.getId());
        // 당사 이름의 제조사에 연결된 계정은 사내로 판정되므로, 그 이름은 시스템 관리자만 붙일 수 있다.
        if (ManufacturerScope.isHeadquarters(manufacturer.getName())
                && (oldManufacturer == null || !ManufacturerScope.isHeadquarters(oldManufacturer.getName()))
                && userRepository.findByUsername(username)
                        .map(user -> !RoleConstants.isSystemAdmin(user.getRole())).orElse(true)) {
            throw new org.springframework.security.access.AccessDeniedException("당사 이름의 제조사는 시스템 관리자만 등록할 수 있습니다.");
        }
        // 삭제 표시는 본문에서 받지 않는다(삭제는 삭제 API 로만).
        manufacturer.setDeleted(oldManufacturer != null && Boolean.TRUE.equals(oldManufacturer.getDeleted()));
        manufacturer.setDeletedAt(oldManufacturer != null ? oldManufacturer.getDeletedAt() : null);
        // 가려진 주소가 그대로 돌아오면 저장된 주소를 유지한다.
        if (oldManufacturer != null && manufacturer.getEmail() != null && manufacturer.getEmail().contains("***@")) {
            manufacturer.setEmail(oldManufacturer.getEmail());
        }
        ChildIds.keepOwn(manufacturer.getFiles(), oldManufacturer != null ? oldManufacturer.getFiles() : null,
                com.example.ims.entity.ManufacturerFile::getId, com.example.ims.entity.ManufacturerFile::setId);
        Manufacturer saved = manufacturerRepository.save(manufacturer);
        
        String action = isNew ? "CREATE" : "UPDATE";
        String description = (isNew ? "신규 제조사 등록: " : "제조사 정보 수정: ") + saved.getName();
        
        auditLogService.logEntityChange("MANUFACTURER", saved.getId(), action, username, 
                null, username, null, null,
                description, oldManufacturer, saved);

        if (isNew && saved.getName() != null && !saved.getName().isBlank()) {
            departmentService.seedDefaultDepartments(saved.getName());
        }
        return saved;
    }

    /**
     * 제조사를 논리 삭제(비활성화 및 삭제 일시 기록) 처리하고 감사 로그를 남긴다.
     *
     * @param id       삭제할 제조사 ID
     * @param username 작업 수행자 계정명
     * @throws RuntimeException 제조사를 찾을 수 없는 경우
     */
    @org.springframework.cache.annotation.CacheEvict(value = "manufacturers", allEntries = true)
    @Transactional
    public void delete(Long id, String username) {
        Manufacturer manufacturer = getById(id);
        String oldJson = auditLogService.toCompactJson(manufacturer);
        manufacturer.setActive(false);
        manufacturer.setDeleted(true);
        manufacturer.setDeletedAt(java.time.LocalDateTime.now());
        Manufacturer saved = manufacturerRepository.save(manufacturer);
        auditLogService.logEntityChange("MANUFACTURER", id, "DELETE", username, 
                null, username, null, null,
                "제조사 삭제(비활성화): " + manufacturer.getName(), oldJson, saved);
    }

    /**
     * 논리 삭제된 제조사를 복구하고 감사 로그를 기록한다.
     *
     * @param id       복구할 제조사 ID
     * @param username 작업 수행자 계정명
     * @throws RuntimeException 제조사를 찾을 수 없는 경우
     */
    @org.springframework.cache.annotation.CacheEvict(value = "manufacturers", allEntries = true)
    @Transactional
    public void restore(Long id, String username) {
        Manufacturer manufacturer = getById(id);
        manufacturer.setDeleted(false);
        manufacturer.setDeletedAt(null);
        Manufacturer saved = manufacturerRepository.save(manufacturer);
        auditLogService.logEntityChange("MANUFACTURER", id, "RESTORE", username, 
                null, username, null, null,
                "제조사 복구: " + manufacturer.getName(), manufacturer, saved);
    }

    /**
     * 제조사를 데이터베이스에서 영구 삭제한다(관리자 전용).
     *
     * @param id       영구 삭제할 제조사 ID
     * @param username 작업 수행자 계정명
     * @throws org.springframework.security.core.userdetails.UsernameNotFoundException 사용자를 찾을 수 없는 경우
     * @throws RuntimeException ADMIN 권한이 없거나 제조사를 찾을 수 없는 경우
     */
    @org.springframework.cache.annotation.CacheEvict(value = "manufacturers", allEntries = true)
    @Transactional
    public void hardDelete(Long id, String username) {
        com.example.ims.entity.User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException(
                         "User not found"));
        if (!RoleConstants.isSystemAdmin(user.getRole())) {
            throw new RuntimeException("완전 삭제 권한이 없습니다. (관리자 전용)");
        }
        Manufacturer manufacturer = getById(id);
        manufacturerRepository.delete(manufacturer);
        auditLogService.logEntityChange("MANUFACTURER", id, "HARD_DELETE", username, 
                null, username, null, null,
                "제조사 완전 삭제: " + manufacturer.getName(), manufacturer, null);
    }

    /**
     * ID로 제조사 단건을 조회한다.
     *
     * @param id 제조사 ID
     * @return 조회된 제조사 엔티티
     * @throws RuntimeException 제조사를 찾을 수 없는 경우
     */
    public Manufacturer getById(Long id) {
        return manufacturerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Manufacturer not found"));
    }

    /**
     * 특정 회사(제조사)에 소속된 활성 사용자들의 부서별 이메일 목록을 그룹핑하여 반환한다.
     *
     * @param companyName 조회할 회사명
     * @return 부서명을 키로, 소속 활성 사용자 이메일 목록을 값으로 갖는 맵
     */
    public java.util.Map<String, List<String>> getCompanyDepartmentsAndEmails(String companyName) {
        java.util.Map<String, List<String>> deptMap = new java.util.HashMap<>();
        if (companyName == null || companyName.isBlank()) {
            return deptMap;
        }
        List<com.example.ims.entity.User> users = userRepository.findByCompanyName(companyName);
        for (com.example.ims.entity.User u : users) {
            if (u.isEnabled()) {
                String dept = u.getDepartment();
                if (dept == null || dept.isBlank()) {
                    dept = "기타";
                }
                String email = u.getEmail();
                if (email != null && !email.isBlank()) {
                    deptMap.computeIfAbsent(dept, k -> new java.util.ArrayList<>()).add(email);
                }
            }
        }
        return deptMap;
    }
}
