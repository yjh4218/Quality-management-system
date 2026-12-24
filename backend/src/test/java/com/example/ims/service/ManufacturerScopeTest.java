package com.example.ims.service;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link ManufacturerScope} 의 자사 판정. */
class ManufacturerScopeTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "가나        | 가나           | true",
            "가나        | (주)가나       | true",
            "㈜가나      | 가나 주식회사  | true",
            "Gana  Lab   | ganalab        | true",
            "가나        | 가나코스       | false",
            "가나코스    | 가나           | false",
            "``          | 가나           | false",
            "가나        | ``             | false",
            "``          | ``             | false",
            "(주)        | 주식회사       | false",
            "가나 • 품질팀 | 가나         | true",
            "가나 • 품질팀 | 가나코스     | false",
            "• 품질팀    | 가나           | false",
    })
    @DisplayName("회사명은 법인 표기·공백·대소문자만 정리하고 전체가 같아야 한다")
    void byName(String userCompany, String dataCompany, boolean expected) {
        User user = User.builder().companyName(userCompany).build();

        assertThat(ManufacturerScope.owns(user, WmsInbound.builder().manufacturer(dataCompany).build())).isEqualTo(expected);
        assertThat(ManufacturerScope.owns(user, Product.builder().manufacturer(dataCompany).build())).isEqualTo(expected);
    }

    @Test
    @DisplayName("양쪽에 연결된 제조사가 있으면 id 로 판정한다")
    void byIdWhenBothLinked() {
        User user = User.builder().manufacturer(Manufacturer.builder().id(1L).name("가나").build()).build();

        assertThat(ManufacturerScope.owns(user, Product.builder()
                .manufacturerInfo(Manufacturer.builder().id(1L).name("다른 표기").build()).build())).isTrue();
        assertThat(ManufacturerScope.owns(user, Product.builder()
                .manufacturerInfo(Manufacturer.builder().id(2L).name("가나").build()).build())).isFalse();
    }
}
