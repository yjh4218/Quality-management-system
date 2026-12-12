package com.example.ims.util;

/**
 * [기능 정의] 파일 업로드 도메인별 저장 하위 디렉터리 및 파일명 규칙을 구분하는 열거형.
 * [주요 역할]
 * - 사진감리(`AUDIT_PHOTO`), 성적서(`TEST_REPORT`), 클레임 첨부(`CLAIM_ATTACHMENT`), 제조사 서류(`MANUFACTURER_DOC`), 원료 성적서(`COA_FILE`), 일반(`GENERAL`) 유형별 폴더명을 정의합니다.
 * [트랜잭션/보안/성능 정책]
 * - 불변 열거형 상수로 업로드 경로 분류 일관성을 유지합니다.
 * [연관 컴포넌트] 파일 업로드 스토리지 서비스 및 컨트롤러
 */
public enum UploadType {
    AUDIT_PHOTO("audit_photo"),               // 사진감리: [품목코드]_사진감리_[일시]_[UUID]
    TEST_REPORT("test_report"),               // 성적서: [품목코드]_LOT_[등록일]_[UUID]
    CLAIM_ATTACHMENT("claim"),                // 클레임 문서: claim_[클레임번호]_[일시]_[UUID]
    MANUFACTURER_DOC("mfr_doc"),              // 제조사 서류: [제조사명]_[서류분류]_[등록일]_[UUID]
    COA_FILE("coa"),                          // 원료 성적서(COA): coa_[품목코드]_[일시]_[UUID]
    GENERAL("upload");

    private final String folder;

    UploadType(String folder) {
        this.folder = folder;
    }

    /**
     * 업로드 유형에 매핑되는 저장 폴더명을 반환합니다.
     *
     * @return 저장 하위 폴더명 문자열
     */
    public String getFolder() {
        return folder;
    }
}
