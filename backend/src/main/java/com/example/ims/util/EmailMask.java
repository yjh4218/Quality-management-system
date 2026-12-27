package com.example.ims.util;

import java.util.regex.Pattern;

/** 로그·버그리포트·알림에 남는 문자열 속 메일 주소를 가린다. 예: abcd@example.com -> ab***@example.com */
public final class EmailMask {

    private static final Pattern ADDRESS =
            Pattern.compile("([\\p{L}\\p{N}._%+-]+)@([\\p{L}\\p{N}.-]+\\.\\p{L}{2,})");

    private EmailMask() {
    }

    private static final Pattern SHOWN =
            Pattern.compile("([^\\s,;<>@]+)@([^\\s,;<>]+)");

    /** 화면에 보내는 값의 주소를 가린다. 여러 주소가 섞여 있어도 각각 가린다. 예: honggildong@example.com -> hon***@example.com */
    public static String partial(String text) {
        if (text == null) return null;
        return SHOWN.matcher(text).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                m.group(1).substring(0, Math.min(3, m.group(1).length() / 2)) + "***@" + m.group(2)));
    }

    public static String mask(Object text) {
        if (text == null) return null;
        return ADDRESS.matcher(text.toString()).replaceAll(m -> {
            String id = m.group(1);
            return id.substring(0, id.length() <= 2 ? 1 : 2) + "***@" + m.group(2);
        });
    }
}
