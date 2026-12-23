package com.example.ims.service;

import com.example.ims.dto.DepartmentDto;
import com.example.ims.dto.DepartmentRoleDto;
import com.example.ims.entity.Department;
import com.example.ims.entity.DepartmentRole;
import com.example.ims.entity.User;
import com.example.ims.repository.DepartmentRepository;
import com.example.ims.repository.DepartmentRoleRepository;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * <p>부서(Department) 및 부서 내 역할(DepartmentRole) 관리 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 회사별 부서 정보 조회/등록/수정/비활성화 및 부서장/팀장 등 역할 이력 관리, 기본 부서 일괄 초기화 기능을 제공합니다.</li>
 *   <li>[주요 역할] 부서 CRUD, N+1 방지 일괄 역할 매핑, 역할 변경 시 기존 활성 역할 종료(Soft Transition) 및 AuditLog 감사 추적 기록을 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 조회 메서드는 {@code @Transactional(readOnly = true)}, 변경 메서드는 {@code @Transactional}로 동작하며, 다중 부서 조회 시 역할 목록을 일괄 조회(Batch Fetch) 후 메모리 매핑하여 N+1 문제를 방지합니다.</li>
 *   <li>[연관 컴포넌트] {@link DepartmentRepository}, {@link DepartmentRoleRepository}, {@link UserRepository}, {@link AuditLogService}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final DepartmentRoleRepository departmentRoleRepository;
    private final UserRepository userRepository;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;
    private final AuditLogService auditLogService;

    /**
     * 회사명 및 활성 여부에 따라 부서 목록과 각 부서의 활성 역할/부서장 정보를 조회합니다.
     *
     * @param companyName 조회할 회사명 (null 또는 공백 시 전체 부서 조회)
     * @param activeOnly  true인 경우 활성 부서만 조회
     * @return 부서 및 역할 정보가 포함된 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<DepartmentDto> getDepartments(String companyName, Boolean activeOnly) {
        List<Department> list;
        if (companyName != null && !companyName.isBlank()) {
            list = Boolean.TRUE.equals(activeOnly)
                    ? departmentRepository.findByCompanyNameAndIsActiveTrueOrderByDisplayOrderAsc(companyName)
                    : departmentRepository.findByCompanyNameOrderByDisplayOrderAsc(companyName);
        } else {
            list = departmentRepository.findAll();
        }

        // Batch fetch active roles for all departments to avoid N+1
        List<DepartmentRole> activeRoles = departmentRoleRepository.findAll().stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .collect(Collectors.toList());

        Map<Long, List<DepartmentRole>> rolesByDeptId = activeRoles.stream()
                .collect(Collectors.groupingBy(r -> r.getDepartment().getId()));

        return list.stream().map(dept -> {
            List<DepartmentRole> deptRoles = rolesByDeptId.getOrDefault(dept.getId(), List.of());
            List<DepartmentRoleDto> roleDtos = deptRoles.stream()
                    .map(this::toRoleDto)
                    .collect(Collectors.toList());

            DepartmentRole headRole = deptRoles.stream()
                    .filter(r -> "DEPT_HEAD".equalsIgnoreCase(r.getRoleCode()))
                    .findFirst()
                    .orElse(null);

            return DepartmentDto.builder()
                    .id(dept.getId())
                    .companyName(dept.getCompanyName())
                    .code(dept.getCode())
                    .name(dept.getName())
                    .isActive(dept.getIsActive())
                    .displayOrder(dept.getDisplayOrder())
                    .createdAt(dept.getCreatedAt())
                    .roles(roleDtos)
                    .departmentHeadName(headRole != null && headRole.getUser() != null ? headRole.getUser().getName() : null)
                    .departmentHeadUserId(headRole != null && headRole.getUser() != null ? headRole.getUser().getId() : null)
                    .build();
        }).collect(Collectors.toList());
    }

    /**
     * 특정 부서 ID에 해당하는 부서 상세 정보 및 활성 역할 목록을 조회합니다.
     *
     * @param id 부서 ID
     * @return 부서 상세 DTO
     * @throws IllegalArgumentException 부서가 존재하지 않는 경우
     */
    @Transactional(readOnly = true)
    public DepartmentDto getDepartment(Long id) {
        Department dept = departmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부서를 찾을 수 없습니다. ID: " + id));

        List<DepartmentRole> activeRoles = departmentRoleRepository.findByDepartmentIdAndIsActiveTrue(id);
        List<DepartmentRoleDto> roleDtos = activeRoles.stream().map(this::toRoleDto).collect(Collectors.toList());

        DepartmentRole headRole = activeRoles.stream()
                .filter(r -> "DEPT_HEAD".equalsIgnoreCase(r.getRoleCode()))
                .findFirst()
                .orElse(null);

        return DepartmentDto.builder()
                .id(dept.getId())
                .companyName(dept.getCompanyName())
                .code(dept.getCode())
                .name(dept.getName())
                .isActive(dept.getIsActive())
                .displayOrder(dept.getDisplayOrder())
                .createdAt(dept.getCreatedAt())
                .roles(roleDtos)
                .departmentHeadName(headRole != null && headRole.getUser() != null ? headRole.getUser().getName() : null)
                .departmentHeadUserId(headRole != null && headRole.getUser() != null ? headRole.getUser().getId() : null)
                .build();
    }

    /**
     * 부서를 신규 등록하거나 기존 부서 정보를 수정하고, 부서장 지정 시 역할을 함께 할당합니다.
     *
     * @param dto      저장할 부서 정보 DTO
     * @param username 작업 수행자 계정명 (감사 로그 기록용)
     * @return 저장 완료된 부서 상세 DTO
     * @throws IllegalArgumentException 중복 부서 코드이거나 수정 대상 부서가 없는 경우
     */
    @Transactional
    public DepartmentDto saveDepartment(DepartmentDto dto, String username) {
        boolean isNew = dto.getId() == null;
        Department dept;
        if (isNew) {
            if (departmentRepository.existsByCompanyNameAndCode(dto.getCompanyName(), dto.getCode())) {
                throw new IllegalArgumentException("해당 회사에 이미 존재하는 부서 코드입니다: " + dto.getCode());
            }
            requireUniqueName(dto.getCompanyName(), dto.getName(), null);
            dept = Department.builder()
                    .companyName(dto.getCompanyName())
                    .code(dto.getCode().trim().toUpperCase())
                    .name(dto.getName().trim())
                    .isActive(dto.getIsActive() != null ? dto.getIsActive() : true)
                    .displayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0)
                    .build();
        } else {
            dept = departmentRepository.findById(dto.getId())
                    .orElseThrow(() -> new IllegalArgumentException("부서를 찾을 수 없습니다. ID: " + dto.getId()));
            // 이름이 그대로면 검사하지 않는다(이미 중복인 부서도 다른 항목은 고칠 수 있다).
            if (!dto.getName().trim().equals(dept.getName().trim())) {
                requireUniqueName(dept.getCompanyName(), dto.getName(), dept.getId());
            }
            dept.setName(dto.getName().trim());
            if (dto.getIsActive() != null) {
                dept.setIsActive(dto.getIsActive());
            }
            if (dto.getDisplayOrder() != null) {
                dept.setDisplayOrder(dto.getDisplayOrder());
            }
        }

        Department saved = departmentRepository.save(dept);

        auditLogService.logEntityChange("DEPARTMENT", saved.getId(), isNew ? "CREATE" : "UPDATE",
                username, null, username, null, null,
                "부서 " + (isNew ? "신규 등록: " : "수정: ") + saved.getName() + " (" + saved.getCompanyName() + ")",
                null, saved);

        // 부서장(DEPT_HEAD) 지정이 함께 들어온 경우
        if (dto.getDepartmentHeadUserId() != null) {
            assignRole(saved.getId(), "DEPT_HEAD", dto.getDepartmentHeadUserId(), username);
        }

        return getDepartment(saved.getId());
    }

    /** 사용자는 부서 이름으로 연결되므로 같은 회사에 같은 이름(비활성 포함)을 둘 수 없다. */
    private void requireUniqueName(String companyName, String name, Long selfId) {
        String cleaned = name.trim();
        if (departmentRepository.findByCompanyNameOrderByDisplayOrderAsc(companyName).stream()
                .anyMatch(d -> !d.getId().equals(selfId) && d.getName().trim().equals(cleaned))) {
            throw new IllegalArgumentException("해당 회사에 이미 같은 이름의 부서가 있습니다: " + cleaned);
        }
    }

    /**
     * 부서를 논리 삭제(비활성화) 처리하고 감사 로그를 기록합니다.
     *
     * @param id       비활성화할 부서 ID
     * @param username 작업 수행자 계정명
     * @throws IllegalArgumentException 부서가 존재하지 않는 경우
     */
    @Transactional
    public void deleteDepartment(Long id, String username) {
        Department dept = departmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부서를 찾을 수 없습니다. ID: " + id));
        dept.setIsActive(false);
        departmentRepository.save(dept);

        auditLogService.logEntityChange("DEPARTMENT", id, "DEACTIVATE",
                username, null, username, null, null,
                "부서 비활성화: " + dept.getName() + " (" + dept.getCompanyName() + ")", null, null);
    }

    /**
     * 부서에 특정 역할(예: DEPT_HEAD)을 사용자에게 지정하며, 기존 활성 역할은 종료 처리합니다.
     *
     * @param departmentId 대상 부서 ID
     * @param roleCode     역할 코드
     * @param userId       지정할 사용자 ID
     * @param username     작업 수행자 계정명
     * @return 생성된 부서 역할 DTO
     * @throws IllegalArgumentException 부서 또는 사용자가 존재하지 않는 경우
     */
    @Transactional
    public DepartmentRoleDto assignRole(Long departmentId, String roleCode, Long userId, String username) {
        Department dept = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new IllegalArgumentException("부서를 찾을 수 없습니다. ID: " + departmentId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다. ID: " + userId));

        if (!java.util.Set.of("DEPUTY_HEAD", "DEPT_HEAD", "DIVISION_HEAD", "TEAM_LEAD").contains(roleCode)) {
            throw new IllegalArgumentException("지원하지 않는 직책입니다: " + roleCode);
        }
        // 결재 권한이 되는 직책을 스스로 부여하지 못한다.
        userRepository.findByUsername(username)
                .filter(actor -> actor.getId().equals(userId) && !DepartmentPositionService.isAdmin(actor))
                .ifPresent(actor -> {
                    throw new org.springframework.security.access.AccessDeniedException("본인에게 직책을 지정할 수 없습니다.");
                });

        // 1. 기존 활성 역할 비활성화 및 종료일시 갱신 (Soft Transition)
        departmentRoleRepository.findByDepartmentIdAndRoleCodeAndIsActiveTrue(departmentId, roleCode)
                .ifPresent(existing -> {
                    existing.setIsActive(false);
                    existing.setEndedAt(LocalDateTime.now());
                    departmentRoleRepository.save(existing);
                });

        // 2. 새 역할 레코드 생성
        DepartmentRole newRole = DepartmentRole.builder()
                .department(dept)
                .roleCode(roleCode)
                .user(user)
                .isActive(true)
                .startedAt(LocalDateTime.now())
                .build();

        DepartmentRole saved = departmentRoleRepository.save(newRole);

        auditLogService.logEntityChange("DEPARTMENT_ROLE", saved.getId(), "ASSIGN_ROLE",
                username, null, username, null, null,
                dept.getName() + " 부서 역할 지정: " + roleCode + " -> " + user.getName(), null, saved);

        return toRoleDto(saved);
    }

    /**
     * 부서의 특정 활성 역할을 해제(종료)하고 감사 로그를 기록합니다.
     *
     * @param departmentId 대상 부서 ID
     * @param roleCode     해제할 역할 코드
     * @param username     작업 수행자 계정명
     */
    @Transactional
    public void removeRole(Long departmentId, String roleCode, String username) {
        departmentRoleRepository.findByDepartmentIdAndRoleCodeAndIsActiveTrue(departmentId, roleCode)
                .ifPresent(existing -> {
                    existing.setIsActive(false);
                    existing.setEndedAt(LocalDateTime.now());
                    departmentRoleRepository.save(existing);

                    auditLogService.logEntityChange("DEPARTMENT_ROLE", existing.getId(), "REMOVE_ROLE",
                            username, null, username, null, null,
                            existing.getDepartment().getName() + " 부서 역할 해제: " + roleCode + " (이전 담당자: " +
                            (existing.getUser() != null ? existing.getUser().getName() : "") + ")", null, null);
                });
    }

    /**
     * 특정 부서의 역할 변경 전체 이력을 시작일시 내림차순으로 조회합니다.
     *
     * @param departmentId 부서 ID
     * @return 부서 역할 이력 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<DepartmentRoleDto> getRoleHistory(Long departmentId) {
        return departmentRoleRepository.findByDepartmentIdOrderByStartedAtDesc(departmentId)
                .stream()
                .map(this::toRoleDto)
                .collect(Collectors.toList());
    }

    /**
     * 특정 회사에 대해 기본 부서 5종(영업/생산관리/생산/구매/품질)이 없으면 자동 생성합니다.
     *
     * @param companyName 대상 회사명
     */
    @Transactional
    public void seedDefaultDepartments(String companyName) {
        if (companyName == null || companyName.isBlank()) {
            return;
        }

        String[][] defaultDepts = {
                {"SALES", "영업팀", "1"},
                {"PROD_MGMT", "생산관리", "2"},
                {"PROD", "생산팀", "3"},
                {"PURCHASE", "구매팀", "4"},
                {"QC", "품질팀", "5"}
        };

        for (String[] deptInfo : defaultDepts) {
            String code = deptInfo[0];
            String name = deptInfo[1];
            int order = Integer.parseInt(deptInfo[2]);

            if (!departmentRepository.existsByCompanyNameAndCode(companyName, code)) {
                Department dept = Department.builder()
                        .companyName(companyName)
                        .code(code)
                        .name(name)
                        .displayOrder(order)
                        .isActive(true)
                        .build();
                departmentRepository.save(dept);
            }
        }
    }

    /**
     * 지정 회사 또는 전체 활성 제조사를 대상으로 표준 6개 부서를 일괄 초기화합니다.
     *
     * @param companyName 대상 회사명 (null/공백 시 활성 제조사 전체 대상)
     * @param operator    작업 수행자 계정명
     * @return 초기화 후 조회된 부서 목록 DTO
     */
    @Transactional
    public List<DepartmentDto> initBatchDepartments(String companyName, String operator) {
        java.util.Set<String> targetCompanies = new java.util.LinkedHashSet<>();
        if (companyName != null && !companyName.isBlank()) {
            targetCompanies.add(companyName.trim());
        } else {
            List<com.example.ims.entity.Manufacturer> manufacturers = manufacturerRepository.findByActiveTrueAndDeletedFalse();
            for (com.example.ims.entity.Manufacturer m : manufacturers) {
                if (m.getName() != null && !m.getName().isBlank()) {
                    targetCompanies.add(m.getName().trim());
                }
            }
        }

        String[][] defaultDepts = {
            {"SALES", "영업팀", "1"},
            {"PROD_MGMT", "생산관리팀", "2"},
            {"QC", "품질관리(QC)팀", "3"},
            {"PURCHASE", "구매/SCM팀", "4"},
            {"RND", "연구개발(R&D)팀", "5"},
            {"MGMT", "경영지원팀", "6"}
        };

        List<Department> createdDepartments = new ArrayList<>();

        for (String comp : targetCompanies) {
            for (String[] deptInfo : defaultDepts) {
                String code = deptInfo[0];
                String name = deptInfo[1];
                int order = Integer.parseInt(deptInfo[2]);

                if (!departmentRepository.existsByCompanyNameAndCode(comp, code)
                        && departmentRepository.findByCompanyNameAndName(comp, name).isEmpty()) {
                    Department newDept = Department.builder()
                            .companyName(comp)
                            .code(code)
                            .name(name)
                            .displayOrder(order)
                            .isActive(true)
                            .createdAt(LocalDateTime.now())
                            .build();
                    createdDepartments.add(newDept);
                }
            }
        }

        if (!createdDepartments.isEmpty()) {
            departmentRepository.saveAll(createdDepartments);
            log.info("[BATCH_INIT_DEPARTMENTS] Operator={}, created {} departments for {} companies",
                    operator, createdDepartments.size(), targetCompanies.size());
        }

        return getDepartments(companyName, false);
    }

    /**
     * DepartmentRole 엔티티를 역할 코드별 한글명이 포함된 DTO로 변환합니다.
     *
     * @param role 부서 역할 엔티티
     * @return 변환된 부서 역할 DTO
     */
    private DepartmentRoleDto toRoleDto(DepartmentRole role) {
        String roleName = switch (role.getRoleCode()) {
            case "DEPUTY_HEAD" -> "파트장";
            case "DEPT_HEAD" -> "팀장";
            case "DIVISION_HEAD" -> "본부장";
            case "TEAM_LEAD" -> "팀 리더";
            default -> role.getRoleCode();
        };

        return DepartmentRoleDto.builder()
                .id(role.getId())
                .departmentId(role.getDepartment() != null ? role.getDepartment().getId() : null)
                .departmentName(role.getDepartment() != null ? role.getDepartment().getName() : null)
                .companyName(role.getDepartment() != null ? role.getDepartment().getCompanyName() : null)
                .roleCode(role.getRoleCode())
                .roleName(roleName)
                .userId(role.getUser() != null ? role.getUser().getId() : null)
                .username(role.getUser() != null ? role.getUser().getUsername() : null)
                .userName(role.getUser() != null ? role.getUser().getName() : null)
                .userEmail(role.getUser() != null ? role.getUser().getEmail() : null)
                .isActive(role.getIsActive())
                .startedAt(role.getStartedAt())
                .endedAt(role.getEndedAt())
                .createdAt(role.getCreatedAt())
                .build();
    }
}
