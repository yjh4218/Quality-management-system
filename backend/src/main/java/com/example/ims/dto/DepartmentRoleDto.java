package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 부서별 직책(부서장/파트장 등) 및 담당자 배정 정보 DTO
 * [사용 위치] DepartmentDto.roles 및 DepartmentController (/api/departments/{id}/roles)
 * [주의사항] startedAt/endedAt으로 직책 임기 이력을 관리
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepartmentRoleDto {
    /** 부서 직책 매핑 ID */
    private Long id;
    /** 소속 부서 ID */
    private Long departmentId;
    /** 소속 부서명 */
    private String departmentName;
    /** 소속 회사명 */
    private String companyName;
    /** 직책 코드 (DEPARTMENT_HEAD, TEAM_LEAD 등) */
    private String roleCode;
    /** 직책 표시명 */
    private String roleName;
    /** 배정된 사용자 ID */
    private Long userId;
    /** 배정된 사용자 로그인 아이디 */
    private String username;
    /** 배정된 사용자 성명 */
    private String userName;
    /** 배정된 사용자 이메일 */
    private String userEmail;
    /** 현재 활성 직책 여부 */
    private Boolean isActive;
    /** 직책 시작 일시 */
    private LocalDateTime startedAt;
    /** 직책 종료 일시 */
    private LocalDateTime endedAt;
    /** 생성 일시 */
    private LocalDateTime createdAt;

    // Lombok 은 대소문자만 다른 이름의 접근자를 하나만 만들어 userName 가 응답에서 빠졌다. 둘 다 직접 선언한다.
    public String getUsername() {
        return username;
    }

    public String getUserName() {
        return userName;
    }
}
