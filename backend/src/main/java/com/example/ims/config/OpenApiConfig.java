package com.example.ims.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * [기능 정의] OpenAPI 3 / Swagger UI 문서화 및 도메인별 API 그룹화를 제공하는 중앙 설정 클래스입니다.
 *
 * [주요 역할]
 * - QMS/IMS API 메타데이터와 `QMS_SESSION_V2` 세션 쿠키 기반 인증 스키마(`sessionCookieAuth`)를 정의합니다.
 * - JPA/Hibernate 프록시 내부 메타 필드(`hibernateLazyInitializer`, `handler`, `fieldHandler`)를 스키마에서 제거합니다.
 * - 전체 API 및 5개 업무 도메인(`01-인증·관리자` ~ `05-전자결재·동적화면·공통`)별 `GroupedOpenApi` 빈을 등록합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `SecurityConfig` 정책에 따라 `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**` 경로는 `ROLE_ADMIN` 권한 인증 후에만 접근 가능합니다.
 * - 스키마 커스터마이저로 불필요한 Hibernate 메타 필드를 제거해 OpenAPI JSON 페이로드 크기를 경량화합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig`, `WebConfig` (`/v3/api-docs/**` 캐시 헤더)
 */
@Configuration
public class OpenApiConfig {

    private static final String SESSION_COOKIE_SCHEME = "sessionCookieAuth";

    /**
     * QMS/IMS OpenAPI 3 기본 명세 및 세션 쿠키(`QMS_SESSION_V2`) 보안 스키마를 구성합니다.
     *
     * @return API 정보와 보안 요구사항이 포함된 `OpenAPI` 빈
     */
    @Bean
    public OpenAPI qmsOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("QMS/IMS 통합 품질관리시스템 API 명세서")
                        .version("v1.0.0")
                        .description(
                                "### 인증 및 세션 정책\n" +
                                "- 로그인 API(`POST /api/auth/login`)를 통해 발급되는 Spring Session JDBC 쿠키(`QMS_SESSION_V2`) 기반 인증을 사용합니다.\n" +
                                "- 상태 변경(POST/PUT/PATCH/DELETE) 요청 시 `X-XSRF-TOKEN` 헤더 및 허용된 `Origin`/`Referer` 검증이 적용됩니다.\n" +
                                "- 프록시 환경(Cloudflare/Hugging Face)에서는 `PreflightBypassFilter`가 `POST + _method` 및 `text/plain` 요청을 투명하게 복원합니다.\n\n" +
                                "### 역할(RBAC) 및 데이터 격리 정책\n" +
                                "- **사내 역할**: `ROLE_ADMIN`, `ROLE_QUALITY`, `ROLE_QUALITY_TEAM`, `ROLE_RESPONSIBLE_SALES`, `ROLE_SALES`, `ROLE_DEVICE`, `ROLE_USER`\n" +
                                "- **동적 권한**: `@perm.can(menuKey, action)` 및 DB `roles.allowed_menus` 기반 실시간 통제\n" +
                                "- **제조사 수평 격리(IDOR 차단)**: `ROLE_MANUFACTURER` 계정은 본인 소속 제조사에 배정된 품목·입고·감리·공유 클레임·첨부파일(`/uploads/**`)·연락처만 접근 가능하며 사내 전자결재(`/api/approvals/**`) 접근이 차단됩니다."
                        )
                        .contact(new Contact().name("QMS/IMS Architecture Team")))
                .addSecurityItem(new SecurityRequirement().addList(SESSION_COOKIE_SCHEME))
                .components(new Components().addSecuritySchemes(
                        SESSION_COOKIE_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("QMS_SESSION_V2")
                                .description("Spring Session JDBC 인증 세션 쿠키 (관리자 로그인 후 자동 전송)")
                ));
    }

    /**
     * JPA/Hibernate 프록시 내부 메타 필드가 OpenAPI 스키마에 불필요하게 노출되지 않도록 안전 정리합니다.
     * 기존 API 경로·파라미터·DTO $ref 구조는 100% 보존합니다.
     *
     * @return OpenAPI 스키마 컴포넌트를 정제하는 `OpenApiCustomizer`
     */
    @Bean
    public OpenApiCustomizer lightweightSchemaCustomizer() {
        return openApi -> {
            // 1. 스키마 컴포넌트가 비어 있으면 조기 반환
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            // 2. 모든 DTO/엔티티 스키마에서 Hibernate 프록시 내부 메타 필드 일괄 제거
            openApi.getComponents().getSchemas().values().forEach(this::stripHibernateProxyProperties);
        };
    }

    /**
     * 단일 OpenAPI 스키마에서 Hibernate 프록시 내부 속성을 제거합니다.
     *
     * @param schema 정제 대상 OpenAPI `Schema` 객체
     */
    private void stripHibernateProxyProperties(Schema<?> schema) {
        if (schema == null) {
            return;
        }
        Map<String, Schema> props = schema.getProperties();
        if (props != null) {
            // 직렬화/프록시 내부 필드 제거로 OpenAPI JSON 용량 및 렌더링 부하 축소
            props.remove("hibernateLazyInitializer");
            props.remove("handler");
            props.remove("fieldHandler");
        }
    }

    /**
     * 전체 API(`/api/**`, `/uploads/**`, `/`)를 포함하는 OpenAPI 그룹을 생성합니다.
     *
     * @return `00-전체-API` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi allApiGroup() {
        return GroupedOpenApi.builder()
                .group("00-전체-API")
                .pathsToMatch("/api/**", "/uploads/**", "/")
                .build();
    }

    /**
     * 인증, 사용자/역할 관리, 로그, 시스템 설정 및 디버그 경로를 묶은 OpenAPI 그룹을 생성합니다.
     *
     * @return `01-인증·관리자` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi authAndAdminGroup() {
        return GroupedOpenApi.builder()
                .group("01-인증·관리자")
                .pathsToMatch(
                        "/api/auth/**",
                        "/api/admin/users/**",
                        "/api/admin/roles/**",
                        "/api/admin/logs/**",
                        "/api/admin/system/**",
                        "/api/admin/trash/**",
                        "/api/logs/**",
                        "/api/bug-reports/**",
                        "/api/system-settings/**",
                        "/api/guides/**",
                        "/api/debug/**",
                        "/api/internal/**"
                )
                .build();
    }

    /**
     * 품목, 브랜드, 제조사, 포장사양, BOM 및 컴플라이언스 경로를 묶은 OpenAPI 그룹을 생성합니다.
     *
     * @return `02-품목·포장사양` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi productAndPackagingGroup() {
        return GroupedOpenApi.builder()
                .group("02-품목·포장사양")
                .pathsToMatch(
                        "/api/products/**",
                        "/api/brands/**",
                        "/api/manufacturers/**",
                        "/api/manufacturer-categories/**",
                        "/api/packaging-specs/**",
                        "/api/space-ratio/**",
                        "/api/admin/bom-categories/**",
                        "/api/admin/master-data/**",
                        "/api/channel-note-categories/**",
                        "/api/sales-channels/**",
                        "/api/quality/ingredients/**",
                        "/api/compliance/**",
                        "/api/medical-devices/**"
                )
                .build();
    }

    /**
     * 입고품질, COA 요청, 생산감리, 업체 서류 제출 및 업로드 경로를 묶은 OpenAPI 그룹을 생성합니다.
     *
     * @return `03-입고품질·생산감리` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi inboundQualityAndAuditGroup() {
        return GroupedOpenApi.builder()
                .group("03-입고품질·생산감리")
                .pathsToMatch(
                        "/api/quality/*",
                        "/api/quality/inbound/**",
                        "/api/quality/request-coa/**",
                        "/api/quality/coa-requests/**",
                        "/api/quality/non-conforming-stats",
                        "/api/quality-reports/**",
                        "/api/quality-analytics/**",
                        "/api/quality/suppliers/**",
                        "/api/production-audits/**",
                        "/api/manufacturer-audits/**",
                        "/api/audit-templates/**",
                        "/api/document-requests/**",
                        "/api/vendor-upload/**",
                        "/uploads/**"
                )
                .build();
    }

    /**
     * 클레임, NCR, CAPA, 문서관리, 내부감사 및 리스크/변경관리 경로를 묶은 OpenAPI 그룹을 생성합니다.
     *
     * @return `04-클레임·NCR·CAPA·감사` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi claimCapaAndEqmsGroup() {
        return GroupedOpenApi.builder()
                .group("04-클레임·NCR·CAPA·감사")
                .pathsToMatch(
                        "/api/claims/**",
                        "/api/complaints/**",
                        "/api/capa/**",
                        "/api/ncr/**",
                        "/api/controlled-documents/**",
                        "/api/training/**",
                        "/api/traceability/**",
                        "/api/internal-audits/**",
                        "/api/facilities/**",
                        "/api/quality/risks/**",
                        "/api/quality/design-controls/**",
                        "/api/quality/change-controls/**",
                        "/api/vigilance-recall/**",
                        "/api/vigilance/**",
                        "/api/recalls/**",
                        "/api/official-records/**",
                        "/api/csv-validation/**"
                )
                .build();
    }

    /**
     * 전자결재, 부서, 공지/알림, 메일, 대시보드 및 동적 화면 경로를 묶은 OpenAPI 그룹을 생성합니다.
     *
     * @return `05-전자결재·동적화면·공통` `GroupedOpenApi` 빈
     */
    @Bean
    public GroupedOpenApi approvalDynamicAndCommonGroup() {
        return GroupedOpenApi.builder()
                .group("05-전자결재·동적화면·공통")
                .pathsToMatch(
                        "/api/approvals/**",
                        "/api/approval-doc-types/**",
                        "/api/approval-templates/**",
                        "/api/admin/approval-doc-types/**",
                        "/api/admin/approval-templates/**",
                        "/api/admin/notification-rules/**",
                        "/api/departments/**",
                        "/api/admin/departments/**",
                        "/api/announcements/**",
                        "/api/notifications/**",
                        "/api/mail-categories/**",
                        "/api/mail-histories/**",
                        "/api/mail-templates/**",
                        "/api/dashboard/**",
                        "/api/dashboard-layouts/**",
                        "/api/dynamic/**",
                        "/"
                )
                .build();
    }
}
