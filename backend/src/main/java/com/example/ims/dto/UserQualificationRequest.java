package com.example.ims.dto;

import com.example.ims.entity.QualificationStatus;
import com.example.ims.entity.QualificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 임직원 직무 자격(법정/사내/심사원/특수공정) 부여 및 갱신 요청 DTO
 * [사용 위치] TrainingController (/api/eqms/training/qualifications) 및 직무 자격 모달
 * [주의사항] username, employeeName, qualificationName, qualificationType, certifiedDate 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserQualificationRequest {

    /** 대상 사용자 ID */
    private Long userId;

    /** 사용자 로그인 아이디 (필수) */
    @NotBlank(message = "사용자 아이디는 필수입니다.")
    private String username;

    /** 임직원 성명 (필수) */
    @NotBlank(message = "임직원 성명은 필수입니다.")
    private String employeeName;

    /**
     * 사용자 로그인 아이디를 반환합니다.
     * @return 로그인 아이디
     */
    public String getUsername() {
        return username;
    }

    /**
     * 사용자 로그인 아이디를 설정합니다.
     * @param username 로그인 아이디
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 임직원 성명을 반환합니다.
     * @return 임직원 성명
     */
    public String getEmployeeName() {
        return employeeName;
    }

    /**
     * 임직원 성명을 설정합니다.
     * @param employeeName 임직원 성명
     */
    public void setEmployeeName(String employeeName) {
        this.employeeName = employeeName;
    }

    /** 소속 부서 */
    private String department;

    /** 직위/직책 */
    private String position;

    /** 직무 자격 명칭 (필수) */
    @NotBlank(message = "자격 명칭은 필수입니다.")
    private String qualificationName;

    /** 자격 구분 열거형 (필수) */
    @NotNull(message = "자격 구분은 필수입니다.")
    private QualificationType qualificationType;

    /** 자격 유효 상태 */
    private QualificationStatus qualificationStatus;

    /** 자격 취득/부여 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "자격 취득/부여일은 필수입니다.")
    private LocalDate certifiedDate;

    /** 자격 만료 일자 (YYYY-MM-DD) */
    private LocalDate expiryDate;

    /** 연계 필수 교육과정 코드 */
    private String requiredCourseCode;

    /** 자격증 번호 */
    private String certificateNumber;

    /** 자격 승인권자 성명 */
    private String authorizerName;

    /** 비고 */
    private String remarks;
}
