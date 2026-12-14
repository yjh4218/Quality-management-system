package com.example.ims.dto;

import com.example.ims.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 메일 발송·결재선 지정 시 수신자 자동완성용 사용자 주소록 응답 DTO
 * [사용 위치] UserController/RecipientController 및 ManufacturerRecipientAutocomplete.jsx
 * [주의사항] ROLE_MANUFACTURER 계정은 타사 오발송 방지를 위해 본인 소속 회사 수신자만 노출
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserRecipientDto {
    /** 사용자 ID */
    private Long id;
    /** 로그인 아이디 */
    private String username;
    /** 성명 */
    private String name;
    /** 이메일 주소 */
    private String email;
    /** 소속 회사명 (제조사명 또는 본사) */
    private String companyName;
    /** 소속 부서 */
    private String department;
    /** 직위/직책 */
    private String position;
    /** 역할 키 */
    private String role;

    /**
     * User 엔티티를 수신자 자동완성 DTO로 변환합니다.
     * @param user 사용자 엔티티
     * @return 변환된 수신자 DTO (입력이 null이면 null 반환)
     */
    public static UserRecipientDto fromEntity(User user) {
        if (user == null) return null;
        // 비밀번호 등 민감 필드를 제외하고 연락·소속 정보만 매핑
        return UserRecipientDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .email(user.getEmail())
                .companyName(user.getCompanyName())
                .department(user.getDepartment())
                .position(user.getPosition())
                .role(user.getRole())
                .build();
    }
}
