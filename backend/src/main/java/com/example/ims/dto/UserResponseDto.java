package com.example.ims.dto;

import com.example.ims.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 사용자 계정 정보 조회 응답 DTO (비밀번호·토큰 제외)
 * [사용 위치] AdminUserController, AuthController 및 사용자 관리 화면
 * [주의사항] password, verificationToken 등 민감 보안 필드는 절대 포함하지 않음
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponseDto {
    /** 사용자 ID */
    private Long id;
    /** 로그인 아이디 */
    private String username;
    /** 사용자 성명 */
    private String name;
    /** 소속 회사명 */
    private String companyName;
    /** 소속 부서 */
    private String department;
    /** 직위/직책 */
    private String position;
    /** 연락처 전화번호 */
    private String phone;
    /** 이메일 주소 */
    private String email;
    /** 역할 키 (ROLE_ADMIN 등) */
    private String role;
    /** 계정 활성화(관리자 승인) 여부 */
    private boolean enabled;
    /** 계정 잠금 여부 */
    private boolean locked;
    /** 이메일 인증 완료 여부 */
    private boolean emailVerified;
    /** 연속 로그인 실패 횟수 */
    private Integer failedAttempts;
    /** 최근 로그인 일시 */
    private LocalDateTime lastLogin;
    /** 계정 생성 일시 */
    private LocalDateTime createdAt;

    /**
     * User 엔티티를 보안 필드가 제외된 사용자 응답 DTO로 변환합니다.
     * @param user 사용자 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static UserResponseDto fromEntity(User user) {
        if (user == null) return null;
        // 비밀번호·토큰을 제외한 기본 프로필 및 계정 상태 매핑
        return UserResponseDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .companyName(user.getCompanyName())
                .department(user.getDepartment())
                .position(user.getPosition())
                .phone(user.getPhone())
                .email(user.getEmail())
                .role(user.getRole())
                .enabled(user.isEnabled())
                .locked(user.isLocked())
                .emailVerified(user.isEmailVerified())
                .failedAttempts(user.getFailedAttempts())
                .lastLogin(user.getLastLogin())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
