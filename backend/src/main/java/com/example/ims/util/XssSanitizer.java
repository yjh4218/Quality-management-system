package com.example.ims.util;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * [기능 정의] 저장형 XSS(Cross-Site Scripting) 공격 코드를 사전에 제거하는 HTML 새니타이저 유틸리티.
 * [주요 역할]
 * - 리치 텍스트 입력값에 대해 스크립트, iframe, 이벤트 핸들러 등 위험 요소를 제거하고 허용된 안전 태그만 유지합니다({@link #sanitize(String)}).
 * - 일반 텍스트 입력값에 대해 모든 HTML 태그를 전면 제거합니다({@link #stripAll(String)}).
 * [트랜잭션/보안/성능 정책]
 * - Jsoup {@link Safelist#relaxed()} 기반 화이트리스트 정책에 `span`, `hr` 태그 및 `style`, `class` 속성을 추가 허용합니다.
 * - 인스턴스화를 방지한 정적 유틸리티 클래스입니다.
 * [연관 컴포넌트] {@link org.jsoup.Jsoup}, {@link org.jsoup.safety.Safelist}
 */
public final class XssSanitizer {

    private static final Safelist RELAXED_SAFELIST = Safelist.relaxed()
            .addTags("span", "hr")
            .addAttributes(":all", "style", "class");

    private XssSanitizer() {
        // utility class
    }

    /**
     * 리치 텍스트 필드용 HTML을 새니타이즈하여 스크립트/iframe/이벤트 핸들러를 제거하고 안전한 태그만 허용합니다.
     *
     * @param html 정제할 원본 HTML 문자열
     * @return 새니타이즈된 HTML 문자열 (null 또는 공백 문자열인 경우 입력값 그대로 반환)
     */
    public static String sanitize(String html) {
        // null 또는 공백은 그대로 반환하고, HTML 본문만 화이트리스트 기반 XSS 정제
        if (html == null || html.trim().isEmpty()) {
            return html;
        }
        return Jsoup.clean(html, RELAXED_SAFELIST);
    }

    /**
     * 순수 텍스트 필드용으로 모든 HTML 태그를 전면 제거합니다.
     *
     * @param text 정제할 원본 텍스트 문자열
     * @return HTML 태그가 모두 제거된 순수 문자열 (null 또는 공백 문자열인 경우 입력값 그대로 반환)
     */
    public static String stripAll(String text) {
        // null 또는 공백은 그대로 반환하고, 모든 HTML 태그를 제거해 순수 텍스트만 유지
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        return Jsoup.clean(text, Safelist.none());
    }
}
