package dev.local.ai.core.tools.fs;

final class FsText {

    private FsText() {}

    static String normalizeLineEndings(String text) {
        return text.replace("\r\n", "\n").replace("\r", "\n");
    }

    static Truncated truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return new Truncated(text, false);
        }
        return new Truncated(text.substring(0, maxChars), true);
    }

    record Truncated(String text, boolean truncated) {}
}
