package com.example.ims.util;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 문서 번호의 다음 순번 계산. 이미 쓴 번호(삭제 자료 포함) 가운데 가장 큰 순번의 다음이다. */
public final class DocumentNumbers {

    private DocumentNumbers() {
    }

    /**
     * @param used     이미 쓴 번호
     * @param sequence 첫 번째 그룹이 순번인 정규식. 맞지 않는 번호는 건너뛴다.
     */
    public static long nextSequence(Collection<String> used, String sequence) {
        Pattern pattern = Pattern.compile(sequence);
        long max = 0;
        for (String number : used) {
            Matcher m = number == null ? null : pattern.matcher(number);
            if (m != null && m.matches()) {
                max = Math.max(max, Long.parseLong(m.group(1)));
            }
        }
        return max + 1;
    }

    /** prefix 바로 뒤의 숫자를 순번으로 본다. */
    public static String next(String prefix, Collection<String> used, int width) {
        return prefix + String.format("%0" + width + "d", nextSequence(used, Pattern.quote(prefix) + "(\\d{1,12})"));
    }
}
