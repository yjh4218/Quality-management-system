package com.example.ims.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 신제품 포장 요청 시 부위별(뚜껑/몸체/라벨/기타) 희망 재질 임베디드 값 객체입니다.
 * [매핑 테이블명] `@Embeddable` (`products` 테이블 내 임베디드 컬럼)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 포장사양서 초안 연동용 요청 재질 보관
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PackagingRequest {
    private String lidMaterial;
    private String bodyMaterial;
    private String labelMaterial;
    private String otherMaterial;
}
