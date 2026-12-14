package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 부서·팀 정보 및 부서장·직책 매핑 응답/요청 DTO
 * [사용 위치] DepartmentController (/api/departments) 및 부서 관리 탭·회원가입 회사 코드 검증 응답
 * [주의사항] roles 리스트에 부서 내 활성 직책(DepartmentRoleDto) 정보 포함
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepartmentDto {
    /** 부서 ID */
    private Long id;
    /** 소속 회사명 (본사 또는 제조사명) */
    private String companyName;
    /** 부서 코드 */
    private String code;
    /** 부서/팀 명칭 */
    private String name;
    /** 사용 활성 여부 */
    private Boolean isActive;
    /** 화면 표시 정렬 순서 */
    private Integer displayOrder;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 부서 내 직책 배정 목록 */
    private List<DepartmentRoleDto> roles;
    /** 부서장 성명 */
    private String departmentHeadName;
    /** 부서장 사용자 ID */
    private Long departmentHeadUserId;
}
