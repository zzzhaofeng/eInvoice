package com.zhaofeng.einvoice.core.support;

/**
 * 轻量文本归一化工具。
 * 用字符扫描替代高频正则，减少 remark/版式/比对热路径中的额外开销。
 */
public final class TextNormalizationSupport {

    private TextNormalizationSupport() {
    }

    public static String collapseWhitespace(String value) {
        return normalizeWhitespace(value, true);
    }

    public static String removeWhitespace(String value) {
        return normalizeWhitespace(value, false);
    }

    private static String normalizeWhitespace(String value, boolean keepSingleSpaces) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        int start = 0;
        int end = value.length() - 1;
        while (start <= end && isWhitespace(value.charAt(start))) {
            start++;
        }
        while (end >= start && isWhitespace(value.charAt(end))) {
            end--;
        }
        if (start > end) {
            return "";
        }

        StringBuilder builder = new StringBuilder(end - start + 1);
        boolean previousWhitespace = false;
        for (int index = start; index <= end; index++) {
            char current = value.charAt(index);
            if (isWhitespace(current)) {
                if (keepSingleSpaces) {
                    previousWhitespace = true;
                }
                continue;
            }
            if (keepSingleSpaces && previousWhitespace && builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(current);
            previousWhitespace = false;
        }
        return builder.toString();
    }

    private static boolean isWhitespace(char value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value);
    }
}
