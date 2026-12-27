package com.example.ims.controller;

import com.example.ims.dto.DepartmentDto;
import com.example.ims.dto.DepartmentRoleDto;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.DepartmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 사내 부서 조직도, 부서별 사용자 목록 및 기본 역할 매핑을 관리하는 컨트롤러입니다.
 * [주요 역할] 부서 생성/수정/삭제, 초기 부서 일괄 세팅, 부서별 기본 권한(DepartmentRole) 매핑
 * [접근 권한/격리 정책] 사내 인증 사용자 조회 허용, 등록·수정·삭제는 ROLE_ADMIN 또는 결재/부서 관리 권한자 전용
 * [연관 서비스/화면] DepartmentService, UserRepository / DepartmentManagementTab.jsx
 */
@Tag(name = "05-부서·조직도 관리", description = "사내 부서 CRUD, 소속 사용자 조회 및 부서-역할 매핑 API")
@RestController
@RequiredArgsConstructor
@Slf4j
public class DepartmentController {

    private final DepartmentService departmentService;
    private final UserRepository userRepository;

    /**
     * 일반 사용자용 활성 부서 목록 조회 (결재선 지정 및 사용자 소속 표시용)
     */
    @Operation(summary = "부서·조직도 관리 목록/상세 조회 (getActiveDepartments)", description = "부서·조직도 관리 GET 엔드포인트(/api/departments) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/api/departments")
    public ResponseEntity<List<DepartmentDto>> getActiveDepartments(
            @RequestParam(required = false) String companyName,
            Principal principal) {
        String effectiveCompany = resolveUserCompany(companyName, principal.getName());
        return ResponseEntity.ok(departmentService.getDepartments(effectiveCompany, true));
    }

    /**
     * 결재선 지정용 같은 회사 소속 사용자 검색 (Ad-hoc 결재자/참조자 및 부서원)
     */
    @Operation(summary = "부서·조직도 관리 목록/상세 조회 (searchCompanyUsers)", description = "부서·조직도 관리 GET 엔드포인트(/api/departments/users) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/api/departments/users")
    public ResponseEntity<List<java.util.Map<String, Object>>> searchCompanyUsers(
            @RequestParam(required = false, defaultValue = "") String keyword,
            @RequestParam(required = false) String companyName,
            Principal principal) {
        String effectiveCompany = resolveUserCompany(companyName, principal.getName());
        List<User> users = userRepository.searchActiveCompanyUsers(
                effectiveCompany, keyword, org.springframework.data.domain.PageRequest.of(0, 50));

        List<java.util.Map<String, Object>> result = users.stream().map(u -> java.util.Map.of(
                "id", (Object) u.getId(),
                "username", u.getUsername(),
                "name", u.getName() != null ? u.getName() : "",
                "email", u.getEmail() != null ? u.getEmail() : "",
                "department", u.getDepartment() != null ? u.getDepartment() : "",
                "position", u.getPosition() != null ? u.getPosition() : "",
                "companyName", u.getCompanyName() != null ? u.getCompanyName() : ""
        )).collect(java.util.stream.Collectors.toList());

        return ResponseEntity.ok(result);
    }

    /**
     * 관리자용 부서 목록 조회
     */
    @Operation(summary = "부서·조직도 관리 목록/상세 조회 (getAllDepartments)", description = "부서·조직도 관리 GET 엔드포인트(/api/admin/departments) - 권한: (hasRole('ADMIN') or @perm.can('users', 'VIEW')) and !@perm.isManufacturer()")
    @GetMapping("/api/admin/departments")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'VIEW')) and !@perm.isManufacturer()")
    public ResponseEntity<List<DepartmentDto>> getAllDepartments(
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false, defaultValue = "false") Boolean activeOnly,
            Principal principal) {
        String effectiveCompany = resolveUserCompany(companyName, principal.getName());
        return ResponseEntity.ok(departmentService.getDepartments(effectiveCompany, activeOnly));
    }

    /**
     * 부서 단건 조회
     */
    @Operation(summary = "부서·조직도 관리 목록/상세 조회 (getDepartment)", description = "부서·조직도 관리 GET 엔드포인트(/api/admin/departments/{id}) - 권한: (hasRole('ADMIN') or @perm.can('users', 'VIEW')) and !@perm.isManufacturer()")
    @GetMapping("/api/admin/departments/{id}")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'VIEW')) and !@perm.isManufacturer()")
    public ResponseEntity<DepartmentDto> getDepartment(@PathVariable Long id, Principal principal) {
        requireOwnDepartment(id, principal);
        return ResponseEntity.ok(departmentService.getDepartment(id));
    }

    /**
     * 부서 등록
     */
    @Operation(summary = "부서·조직도 관리 신규 등록/제출 (createDepartment)", description = "부서·조직도 관리 POST 엔드포인트(/api/admin/departments) - 권한: (hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    @PostMapping("/api/admin/departments")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<DepartmentDto> createDepartment(
            @RequestBody DepartmentDto dto,
            Principal principal) {
        User user = getUser(principal.getName());
        if (!isAdmin(user) && (dto.getCompanyName() == null || !dto.getCompanyName().equalsIgnoreCase(ownCompany(user)))) {
            dto.setCompanyName(ownCompany(user));
        }
        dto.setId(null); // 생성 요청의 id 로 기존(타사) 부서를 덮어쓰지 못하게 한다
        requireAdminForHead(dto, user);
        return ResponseEntity.ok(departmentService.saveDepartment(dto, principal.getName()));
    }

    /**
     * 부서 수정
     */
    @Operation(summary = "부서·조직도 관리 수정/상태 전이 (updateDepartment)", description = "부서·조직도 관리 PUT 엔드포인트(/api/admin/departments/{id}) - 권한: (hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    @PutMapping("/api/admin/departments/{id}")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<DepartmentDto> updateDepartment(
            @PathVariable Long id,
            @RequestBody DepartmentDto dto,
            Principal principal) {
        requireOwnDepartment(id, principal);
        User caller = getUser(principal.getName());
        if (!isAdmin(caller)) {
            // [보안] 사용자는 부서 이름으로 연결되므로 이름을 바꾸면 직책 적용 대상이 달라진다.
            if (dto.getName() == null
                    || !dto.getName().trim().equals(departmentService.getDepartment(id).getName())) {
                throw new org.springframework.security.access.AccessDeniedException("부서 이름은 시스템 관리자만 변경할 수 있습니다.");
            }
            dto.setCompanyName(ownCompany(caller));
        }
        dto.setId(id);
        requireAdminForHead(dto, caller);
        return ResponseEntity.ok(departmentService.saveDepartment(dto, principal.getName()));
    }

    /**
     * 부서 비활성화
     */
    @Operation(summary = "부서·조직도 관리 삭제/복구 (deleteDepartment)", description = "부서·조직도 관리 DELETE 엔드포인트(/api/admin/departments/{id}) - 권한: (hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    @DeleteMapping("/api/admin/departments/{id}")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteDepartment(
            @PathVariable Long id,
            Principal principal) {
        requireOwnDepartment(id, principal);
        departmentService.deleteDepartment(id, principal.getName());
        return ResponseEntity.ok().build();
    }

    /**
     * 부서 일괄 초기화/생성 (관리자용: 특정 제조원 또는 전체 제조원 대상 표준 6개 부서 생성)
     */
    @Operation(summary = "부서·조직도 관리 등록/처리 (initBatchDepartments)", description = "부서·조직도 관리 POST 엔드포인트(/api/admin/departments/batch-init) - 권한: hasRole('ADMIN')")
    @PostMapping("/api/admin/departments/batch-init")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DepartmentDto>> initBatchDepartments(
            @RequestParam(required = false) String companyName,
            Principal principal) {
        return ResponseEntity.ok(departmentService.initBatchDepartments(companyName, principal.getName()));
    }

    /**
     * 부서 역할 지정 (부서장/부부서장/팀장 등)
     */
    @Operation(summary = "부서·조직도 관리 등록/처리 (assignRole)", description = "부서·조직도 관리 POST 엔드포인트(/api/admin/departments/{id}/roles) - 권한: hasRole('ADMIN') or @perm.can('users', 'EDIT')")
    @PostMapping("/api/admin/departments/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DepartmentRoleDto> assignRole(
            @PathVariable Long id,
            @RequestBody DepartmentRoleDto roleDto,
            Principal principal) {
        if (roleDto.getRoleCode() == null || roleDto.getUserId() == null) {
            throw new IllegalArgumentException("역할 코드(roleCode)와 대상 사용자(userId)는 필수입니다.");
        }
        return ResponseEntity.ok(departmentService.assignRole(
                id, roleDto.getRoleCode(), roleDto.getUserId(), principal.getName()));
    }

    /**
     * 부서 역할 해제
     */
    @Operation(summary = "부서·조직도 관리 삭제/복구 (removeRole)", description = "부서·조직도 관리 DELETE 엔드포인트(/api/admin/departments/{id}/roles/{roleCode}) - 권한: hasRole('ADMIN') or @perm.can('users', 'EDIT')")
    @DeleteMapping("/api/admin/departments/{id}/roles/{roleCode}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> removeRole(
            @PathVariable Long id,
            @PathVariable String roleCode,
            Principal principal) {
        requireOwnDepartment(id, principal);
        departmentService.removeRole(id, roleCode, principal.getName());
        return ResponseEntity.ok().build();
    }

    /**
     * 부서 역할 이력 조회
     */
    @Operation(summary = "부서·조직도 관리 목록/상세 조회 (getRoleHistory)", description = "부서·조직도 관리 GET 엔드포인트(/api/admin/departments/{id}/roles) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/api/admin/departments/{id}/roles")
    @PreAuthorize("(hasRole('ADMIN') or @perm.can('users', 'VIEW')) and !@perm.isManufacturer()")
    public ResponseEntity<List<DepartmentRoleDto>> getRoleHistory(@PathVariable Long id, Principal principal) {
        requireOwnDepartment(id, principal);
        return ResponseEntity.ok(departmentService.getRoleHistory(id));
    }

    private String resolveUserCompany(String requestedCompany, String username) {
        User user = getUser(username);
        if (isAdmin(user)) {
            return (requestedCompany != null && !requestedCompany.isBlank()) ? requestedCompany : ownCompany(user);
        }
        String company = ownCompany(user);
        if (company == null || company.isBlank()) {
            // 회사가 없으면 전체 회사가 조회되므로 거부한다
            throw new org.springframework.security.access.AccessDeniedException("소속 회사가 지정되지 않은 계정입니다.");
        }
        return company;
    }

    private void requireOwnDepartment(Long departmentId, Principal principal) {
        User user = getUser(principal.getName());
        if (!isAdmin(user)
                && !sameCompany(departmentService.getDepartment(departmentId).getCompanyName(), ownCompany(user))) {
            throw new org.springframework.security.access.AccessDeniedException("다른 회사의 부서에는 접근할 수 없습니다.");
        }
    }

    /** 부서장 지정은 직책 지정이므로 시스템 관리자만 한다. */
    private void requireAdminForHead(DepartmentDto dto, User caller) {
        if (!isAdmin(caller) && dto.getDepartmentHeadUserId() != null) {
            throw new org.springframework.security.access.AccessDeniedException("직책은 시스템 관리자만 지정할 수 있습니다.");
        }
    }

    /** 연결된 제조사가 있으면 그 이름이 소속 회사다. */
    private String ownCompany(User user) {
        return com.example.ims.service.ManufacturerScope.companyName(user);
    }

    private boolean sameCompany(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private User getUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
    }

    private boolean isAdmin(User user) {
        return com.example.ims.service.DepartmentPositionService.isAdmin(user);
    }
}
