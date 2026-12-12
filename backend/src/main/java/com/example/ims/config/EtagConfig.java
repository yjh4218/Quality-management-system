package com.example.ims.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import java.io.InputStream;

/**
 * [기능 정의] HTTP ETag 기반 조건부 캐싱(304 Not Modified) 필터를 등록하는 설정 클래스입니다.
 *
 * [주요 역할]
 * - `ShallowEtagHeaderFilter`를 커스터마이징하여 기준정보, 품목, 클레임, 제조사, OpenAPI 스펙 등 주요 조회 API에 ETag를 적용합니다.
 * - 변경되지 않은 응답에 대해 304 Not Modified를 반환하여 네트워크 대역폭과 클라이언트 파싱 비용을 절감합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - GET/HEAD 요청만 ETag 계산 대상으로 허용하여 쓰기 요청의 응답 버퍼링 오버헤드를 차단합니다.
 * - `/export`, `/download`, `/files/`, `/template` 경로는 바이너리 스트리밍 메모리 버퍼링 방지를 위해 제외합니다.
 * - 필터 순서는 `order=20`으로 지정되어 보안 및 전처리 필터 이후에 동작합니다.
 *
 * [연관 컴포넌트]
 * - `org.springframework.web.filter.ShallowEtagHeaderFilter`
 */
@Configuration
public class EtagConfig {

    /**
     * GET/HEAD 조회 및 비-바이너리 경로에만 ETag를 생성하도록 필터링하는 `FilterRegistrationBean`을 생성합니다.
     *
     * @return 대상 URL 패턴과 순서(20)가 설정된 `ShallowEtagHeaderFilter` 등록 빈
     */
    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> shallowEtagHeaderFilter() {
        ShallowEtagHeaderFilter filter = new ShallowEtagHeaderFilter() {
            @Override
            protected boolean isEligibleForEtag(HttpServletRequest request, HttpServletResponse response, int responseStatusCode, InputStream inputStream) {
                // 1. GET / HEAD 조회 요청만 ETag 대상 (쓰기 요청 버퍼링 방지)
                String method = request.getMethod();
                if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
                    return false;
                }
                // 2. 파일 다운로드, 엑셀/PDF 내보내기, 바이너리 스트리밍 경로는 메모리 버퍼링 제외
                String uri = request.getRequestURI();
                if (uri != null && (uri.contains("/export") || uri.contains("/download") || uri.contains("/files/") || uri.contains("/template"))) {
                    return false;
                }
                return super.isEligibleForEtag(request, response, responseStatusCode, inputStream);
            }
        };

        FilterRegistrationBean<ShallowEtagHeaderFilter> filterRegistrationBean = new FilterRegistrationBean<>(filter);
        filterRegistrationBean.addUrlPatterns(
                "/api/master/*", 
                "/api/regulatory-ingredients/*", 
                "/api/packaging-templates/*",
                "/api/products/*",
                "/api/claims/*",
                "/api/manufacturers/*",
                "/v3/api-docs/*"
        );
        filterRegistrationBean.setName("etagFilter");
        filterRegistrationBean.setOrder(20);
        return filterRegistrationBean;
    }
}
