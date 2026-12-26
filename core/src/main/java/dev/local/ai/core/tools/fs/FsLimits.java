package dev.local.ai.core.tools.fs;

final class FsLimits {

    static final int MAX_READ_CHARS = 100_000;
    static final int MAX_LIST_ENTRIES = 500;
    static final int MAX_SEARCH_RESULTS = 200;
    static final int MAX_GREP_RESULTS = 100;
    static final int MAX_GREP_LINE_CHARS = 500;
    static final int MAX_GREP_SCAN_LINE_CHARS = 8_000;
    static final int EDIT_PREVIEW_CHARS = 1_000;
    static final int MAX_EDIT_FILE_BYTES = 2_097_152;
    static final int MAX_EDIT_TEXT_CHARS = 100_000;
    static final int DEFAULT_GREP_MAX_RESULTS = 50;

    private FsLimits() {}
}
