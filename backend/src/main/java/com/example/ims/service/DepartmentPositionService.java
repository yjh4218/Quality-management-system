package com.example.ims.service;

import com.example.ims.entity.Department;
import com.example.ims.entity.DepartmentRole;
import com.example.ims.entity.User;
import com.example.ims.repository.DepartmentRepository;
import com.example.ims.repository.DepartmentRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 부서 직책(파트장 → 팀장 → 본부장) 조회. 직책이 비어 있어도 다른 사람으로 대신하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DepartmentPositionService {

    public static final String PART_LEADER = "DEPUTY_HEAD";
    public static final String TEAM_LEADER = "DEPT_HEAD";
    public static final String DIVISION_HEAD = "DIVISION_HEAD";

    private static final Map<String, Integer> RANKS = Map.of(PART_LEADER, 1, TEAM_LEADER, 2, DIVISION_HEAD, 3);
    private static final Map<String, String> LABELS = Map.of(PART_LEADER, "파트장", TEAM_LEADER, "팀장", DIVISION_HEAD, "본부장");

    private final DepartmentRepository departmentRepository;
    private final DepartmentRoleRepository departmentRoleRepository;

    public static int rank(String roleCode) {
        return roleCode == null ? 0 : RANKS.getOrDefault(roleCode, 0);
    }

    public static String label(String roleCode) {
        return LABELS.getOrDefault(roleCode, roleCode);
    }

    /** 회사명과 부서명이 정확히 일치하는 부서만 인정한다. */
    public Optional<Department> departmentOf(User user) {
        if (user == null || user.getDepartment() == null || user.getDepartment().isBlank()) {
            return Optional.empty();
        }
        String company = user.getCompanyName() != null ? user.getCompanyName().trim() : "";
        List<Department> matches = departmentRepository.findByCompanyNameAndName(company, user.getDepartment().trim());
        if (matches.size() > 1) {
            // 어느 부서인지 임의로 고르지 않는다.
            throw new IllegalStateException("같은 이름의 부서가 여러 개입니다. 부서 관리에서 정리하세요");
        }
        return matches.stream().findFirst();
    }

    public Optional<User> head(Long departmentId, String roleCode) {
        if (departmentId == null) {
            return Optional.empty();
        }
        return departmentRoleRepository.findByDepartmentIdAndRoleCodeAndIsActiveTrue(departmentId, roleCode)
                .map(DepartmentRole::getUser)
                .filter(u -> u != null && u.isEnabled() && !isAdmin(u));
    }

    /** 시스템 관리자는 업무 결재자가 아니다. */
    public static boolean isAdmin(User user) {
        return user.getRole() != null
                && Arrays.stream(user.getRole().split(",")).anyMatch(r -> "ROLE_ADMIN".equals(r.trim()));
    }

    /** 해당 부서에서 사용자가 가진 가장 높은 직책 순위. 직책이 없으면 0. */
    public int rankIn(User user, Long departmentId) {
        if (departmentId == null) {
            return 0;
        }
        return departmentRoleRepository.findByUserIdAndIsActiveTrue(user.getId()).stream()
                .filter(r -> r.getDepartment().getId().equals(departmentId))
                .mapToInt(r -> rank(r.getRoleCode()))
                .max()
                .orElse(0);
    }
}
