package com.example.ims.dto;

import com.example.ims.entity.SignatureMeaning;
import com.example.ims.entity.SignatureReauthMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] 21 CFR Part 11 전자서명 실행(비밀번호 재인증 포함) 요청 DTO
 * [사용 위치] ElectronicSignatureController (/api/eqms/signatures) 및 전자서명 모달
 * [주의사항] password는 재인증 검증 전용 보안 필드이므로 절대 로그/응답에 노출 금지
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ElectronicSignatureRequest {

    /** 서명 대상 모듈/문서 유형 (필수, 예: CONTROLLED_DOCUMENT, CAPA) */
    @NotBlank(message = "대상 문서/모듈 유형은 필수입니다.")
    private String documentType;

    /** 서명 대상 레코드 ID (필수) */
    @NotNull(message = "대상 레코드 ID는 필수입니다.")
    private Long targetId;

    /** 대상 문서/관리 번호 */
    private String targetNumber;
    /** 대상 문서 제목 */
    private String targetTitle;

    /** 서명 시점 문서 핵심 내용(정규화된 페이로드). 미전달 시 메타데이터 기반으로 해시 생성 */
    private String documentContent;

    /** 전자서명 의미/의도 (작성/검토/승인/출하인가 등, 필수) */
    @NotNull(message = "전자서명 의미/의도는 필수입니다.")
    private SignatureMeaning signatureMeaning;

    /** 서명 사유 및 의견 */
    private String signatureReason;

    /** 21 CFR Part 11 본인 재인증 비밀번호 (필수, 보안 필드) */
    @NotBlank(message = "21 CFR Part 11 재인증을 위한 비밀번호는 필수입니다.")
    private String password;

    /** 재인증 수단 (기본값: PASSWORD) */
    @Builder.Default
    private SignatureReauthMethod reauthMethod = SignatureReauthMethod.PASSWORD;
}
