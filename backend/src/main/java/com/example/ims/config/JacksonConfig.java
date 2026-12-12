package com.example.ims.config;

import com.fasterxml.jackson.datatype.hibernate6.Hibernate6Module;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * [기능 정의] Jackson JSON 직렬화/역직렬화 시 Hibernate 6 프록시 및 지연 로딩(Lazy Loading) 처리를 설정하는 클래스입니다.
 *
 * [주요 역할]
 * - `Hibernate6Module` 빈을 등록하여 미초기화된 JPA 지연 로딩 연관관계가 JSON 직렬화 과정에서 오류(`LazyInitializationException`)를 일으키지 않도록 제어합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `FORCE_LAZY_LOADING` 기본값(`false`)을 유지하여 직렬화만을 위한 불필요한 추가 DB 쿼리(N+1) 발생을 방지합니다.
 *
 * [연관 컴포넌트]
 * - Spring Boot 기본 `ObjectMapper` 및 JPA/Hibernate 6 엔티티 계층
 */
@Configuration
public class JacksonConfig {

    /**
     * Hibernate 6 프록시 및 지연 로딩 컬렉션 직렬화를 안전하게 처리하는 `Hibernate6Module` 빈을 생성합니다.
     *
     * @return 기본 설정(`FORCE_LAZY_LOADING = false`)이 적용된 `Hibernate6Module`
     */
    @Bean
    public Hibernate6Module hibernate6Module() {
        Hibernate6Module module = new Hibernate6Module();
        // FORCE_LAZY_LOADING = false (default) prevents initializing collections just for serialization
        return module;
    }
}
