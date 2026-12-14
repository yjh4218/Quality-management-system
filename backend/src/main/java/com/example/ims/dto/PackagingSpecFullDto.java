package com.example.ims.dto;

import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.PackagingSpecRevision;
import com.example.ims.entity.PackagingSpecComponent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

/**
 * [기능 정의] 포장사양서 및 하위 목록(개정 이력, 구성품, 공정 이미지, 채널 정보) 통합 전송 DTO
 * [사용 위치] PackagingSpecificationController (/api/packaging-specs) 및 포장사양서 상세·저장 모달
 * [주의사항] spec 필드에 Bean Validation(@Valid) 적용, 저장 시 낙관적 락(version) 동시성 주의
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingSpecFullDto {
    /** 포장사양서 마스터 엔티티 */
    @jakarta.validation.Valid
    private PackagingSpecification spec;
    /** 개정 이력 목록 */
    private List<PackagingSpecRevision> revisions;
    /** 구성품 리스트 */
    private List<PackagingSpecComponent> components;
    /** 포장공정 이미지 목록 */
    private List<com.example.ims.entity.PackagingMethodImage> methodImages;
    /** 선택된 유통 채널 목록 */
    private List<com.example.ims.entity.SalesChannel> selectedChannels;

    /**
     * 채널 목록을 제외한 4개 핵심 요소로 통합 DTO를 생성하는 호환용 생성자입니다.
     * @param spec 포장사양서 마스터
     * @param revisions 개정 이력 목록
     * @param components 구성품 목록
     * @param methodImages 포장공정 이미지 목록
     */
    public PackagingSpecFullDto(PackagingSpecification spec, List<PackagingSpecRevision> revisions, List<PackagingSpecComponent> components, List<com.example.ims.entity.PackagingMethodImage> methodImages) {
        // 기존 4인자 호출 호환성 유지를 위한 필드 매핑
        this.spec = spec;
        this.revisions = revisions;
        this.components = components;
        this.methodImages = methodImages;
    }
}
