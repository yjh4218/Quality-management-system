package com.example.ims.util;

import com.example.ims.entity.ProductType;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.extern.slf4j.Slf4j;

/**
 * [기능 정의] {@link ProductType} 열거형과 DB 문자열 컬럼 간의 자동 적용 JPA AttributeConverter.
 * [주요 역할]
 * - 엔티티의 `ProductType` 열거형을 DB 저장용 문자열(`name()`)로 변환합니다.
 * - DB에 null/공백이거나 레거시/손상된 문자열이 포함된 경우 `ProductType.ETC` 또는 `ProductType.fromString()`으로 안전하게 복구합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@Converter(autoApply = true)` 설정으로 모든 엔티티의 `ProductType` 필드에 전역 자동 적용됩니다.
 * [연관 컴포넌트] {@link com.example.ims.entity.ProductType}
 */
@Converter(autoApply = true)
@Slf4j
public class ProductTypeConverter implements AttributeConverter<ProductType, String> {

    /**
     * ProductType 열거형을 DB 컬럼 문자열로 변환합니다.
     *
     * @param attribute 엔티티의 ProductType 값
     * @return 열거형 상수명 문자열 (null 입력 시 null 반환)
     */
    @Override
    public String convertToDatabaseColumn(ProductType attribute) {
        if (attribute == null) {
            return null;
        }
        return attribute.name();
    }

    /**
     * DB 문자열을 ProductType 열거형으로 변환하며, 빈 값은 {@code ProductType.ETC}로 폴백합니다.
     *
     * @param dbData DB에 저장된 제품 유형 문자열
     * @return 매핑된 {@link ProductType}
     */
    @Override
    public ProductType convertToEntityAttribute(String dbData) {
        // null/공백은 기본 ETC로 폴백하고, 그 외 문자열은 레거시 별칭 포함 파싱 수행
        if (dbData == null || dbData.trim().isEmpty()) {
            return ProductType.ETC;
        }
        return ProductType.fromString(dbData);
    }
}
