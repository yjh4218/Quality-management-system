package com.example.ims.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import java.io.InputStream;

/**
 * [HTTP ETag 기반 무비용 캐싱 설정]
 * - 변경되지 않은 API 응답에 대해 304 Not Modified를 반환하여 대역폭 및 클라이언트 파싱 비용 0바이트 처리
 * - 특히 마스터 데이터(BOM, 제조사, 규제 성분 등) 반복 조회 시 네트워크 전송 시간 획기적 단축
 * - 파일 다운로드/스트리밍 및 쓰기 요청 메모리 버퍼링 오버헤드 원천 배제
 */
@Configuration
public class EtagConfig {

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
