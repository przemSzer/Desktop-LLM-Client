package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class GrepFilesToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_grep_files_for_content_with_line_numbers() throws Exception {
        Path one = tempDir.resolve("one.txt");
        Path two = tempDir.resolve("two.txt");
        Files.writeString(one, "hello\nworld");
        Files.writeString(two, "say hello again");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Grep under " + tempDir + " for pattern 'hello'")
                .contains("Matches: 2")
                .contains(one + ":1:hello")
                .contains(two + ":1:say hello again")
                .doesNotContain("world")
                .doesNotContain("truncated");
    }

    @Test
    void should_grep_nested_files() throws Exception {
        Path nested = tempDir.resolve("pkg");
        Files.createDirectories(nested);
        Path nestedFile = nested.resolve("notes.txt");
        Files.writeString(nestedFile, "nested hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(nestedFile + ":1:nested hello");
    }

    @Test
    void should_return_zero_matches_when_nothing_matches() throws Exception {
        Files.writeString(tempDir.resolve("notes.txt"), "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "missing")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 0")
                .doesNotContain("truncated");
        assertThat(matchLines(result.text()))
                .isEmpty();
    }

    @Test
    void should_match_regex_pattern() throws Exception {
        Path file = tempDir.resolve("ids.txt");
        Files.writeString(file, "id-12\nid-xx\nid-7");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "id-\\d+")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 2")
                .contains(file + ":1:id-12")
                .contains(file + ":3:id-7")
                .doesNotContain("id-xx");
    }

    @Test
    void should_match_case_sensitively_by_default() throws Exception {
        Files.writeString(tempDir.resolve("notes.txt"), "Hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 0");
    }

    @Test
    void should_match_case_insensitively_when_requested() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "Hello Łódź");

        ObjectNode args = grepArgs("hello łódź");
        args.put("caseInsensitive", true);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(file + ":1:Hello Łódź");
    }

    @Test
    void should_filter_files_by_glob() throws Exception {
        Path javaFile = tempDir.resolve("a.java");
        Path textFile = tempDir.resolve("b.txt");
        Files.writeString(javaFile, "hello java");
        Files.writeString(textFile, "hello text");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello", "glob", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Grep under " + tempDir + " for pattern 'hello' (glob *.java)")
                .contains("Matches: 1")
                .contains(javaFile + ":1:hello java")
                .doesNotContain(textFile.toString());
    }

    @Test
    void should_accept_glob_already_prefixed() throws Exception {
        Path javaFile = tempDir.resolve("a.java");
        Files.writeString(javaFile, "hello java");
        Files.writeString(tempDir.resolve("b.txt"), "hello text");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello", "glob", "glob:*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("(glob glob:*.java)")
                .contains("Matches: 1")
                .contains(javaFile + ":1:hello java");
    }

    @Test
    void should_match_glob_against_file_name_in_nested_directory() throws Exception {
        Path nested = tempDir.resolve("pkg");
        Files.createDirectories(nested);
        Path nestedJava = nested.resolve("c.java");
        Files.writeString(nestedJava, "hello nested");
        Files.writeString(tempDir.resolve("c.txt"), "hello text");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello", "glob", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(nestedJava + ":1:hello nested")
                .doesNotContain(tempDir.resolve("c.txt").toString());
    }

    @Test
    void should_skip_empty_files() throws Exception {
        Files.writeString(tempDir.resolve("empty.txt"), "");
        Path notes = tempDir.resolve("notes.txt");
        Files.writeString(notes, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(notes + ":1:hello")
                .doesNotContain("empty.txt");
    }

    @Test
    void should_skip_binary_files() throws Exception {
        Path binary = tempDir.resolve("data.bin");
        Files.write(binary, new byte[] {'h', 'e', 'l', 'l', 'o', 0, 'x'});
        Path notes = tempDir.resolve("notes.txt");
        Files.writeString(notes, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(notes + ":1:hello")
                .doesNotContain(binary.toString());
    }

    @Test
    void should_skip_file_when_content_cannot_be_read() throws Exception {
        Path locked = tempDir.resolve("locked.txt");
        Path readable = tempDir.resolve("notes.txt");
        Files.writeString(locked, "hello locked");
        Files.writeString(readable, "hello readable");

        try (FileChannel channel = FileChannel.open(locked, StandardOpenOption.READ, StandardOpenOption.WRITE);
             FileLock lock = channel.lock()) {
            assumeTrue(lock.isValid());
            assumeTrue(contentCannotBeRead(locked));

            ToolExecutionResultMessage result = execute(
                    Map.of("path", tempDir.toString(), "pattern", "hello")
            );

            assertThat(result.isError())
                    .isNotEqualTo(Boolean.TRUE);
            assertThat(result.text())
                    .contains("Matches: 1")
                    .contains(readable + ":1:hello readable")
                    .doesNotContain("hello locked");
        }
    }

    @Test
    void should_scan_file_when_null_byte_is_beyond_binary_sample() throws Exception {
        Path file = tempDir.resolve("late-null.txt");
        byte[] bytes = new byte[8001];
        Arrays.fill(bytes, (byte) 'a');
        byte[] hello = "hello".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(hello, 0, bytes, 0, hello.length);
        bytes[8000] = 0;
        Files.write(file, bytes);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(file + ":1:hello");
    }

    @Test
    void should_truncate_long_matching_lines() throws Exception {
        Path file = tempDir.resolve("long.txt");
        String line = "hello" + "x".repeat(FsLimits.MAX_GREP_LINE_CHARS);
        Files.writeString(file, line);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        String shown = line.substring(0, FsLimits.MAX_GREP_LINE_CHARS) + "…";
        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains(file + ":1:" + shown)
                .doesNotContain(line);
    }

    @Test
    void should_keep_matching_line_when_length_equals_limit() throws Exception {
        Path file = tempDir.resolve("exact.txt");
        String line = "hello" + "y".repeat(FsLimits.MAX_GREP_LINE_CHARS - 5);
        Files.writeString(file, line);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains(file + ":1:" + line)
                .doesNotContain("…");
    }

    @Test
    void should_match_prefix_of_line_longer_than_scan_limit() throws Exception {
        Path file = tempDir.resolve("long-line.txt");
        String line = "hello" + "x".repeat(FsLimits.MAX_GREP_SCAN_LINE_CHARS);
        Files.writeString(file, line);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        String shown = line.substring(0, FsLimits.MAX_GREP_LINE_CHARS) + "…";
        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(file + ":1:" + shown);
    }

    @Test
    void should_ignore_match_beyond_scan_limit() throws Exception {
        Path file = tempDir.resolve("late-match.txt");
        Files.writeString(file, "x".repeat(FsLimits.MAX_GREP_SCAN_LINE_CHARS) + "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 0");
    }

    @Test
    void should_grep_next_line_after_skipping_rest_of_long_line() throws Exception {
        Path file = tempDir.resolve("wrapped.txt");
        Files.writeString(file, "x".repeat(FsLimits.MAX_GREP_SCAN_LINE_CHARS + 20) + "\nhello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(file + ":2:hello");
    }

    @Test
    void should_normalize_crlf_line_endings() throws Exception {
        Path file = tempDir.resolve("crlf.txt");
        Files.writeString(file, "hello\r\nworld");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "world")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains(file + ":2:world");
    }

    @Test
    void should_use_default_max_results_when_omitted() throws Exception {
        createMatchingFiles(FsLimits.DEFAULT_GREP_MAX_RESULTS + 1);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: " + FsLimits.DEFAULT_GREP_MAX_RESULTS)
                .contains("(truncated at " + FsLimits.DEFAULT_GREP_MAX_RESULTS + ")");
        assertThat(matchLines(result.text()))
                .hasSize(FsLimits.DEFAULT_GREP_MAX_RESULTS);
    }

    @Test
    void should_return_all_matches_when_count_equals_max_results() throws Exception {
        createMatchingFiles(3);

        ObjectNode args = grepArgs("hello");
        args.put("maxResults", 3);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 3")
                .doesNotContain("truncated");
        assertThat(matchLines(result.text()))
                .hasSize(3);
    }

    @Test
    void should_mark_truncated_when_limit_is_reached_and_more_files_remain() throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "hello a");
        Files.writeString(tempDir.resolve("b.txt"), "hello b");
        Files.writeString(tempDir.resolve("c.txt"), "");

        ObjectNode args = grepArgs("hello");
        args.put("maxResults", 2);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 2")
                .contains("(truncated at 2)");
        assertThat(matchLines(result.text()))
                .hasSize(2);
    }

    @Test
    void should_truncate_when_matches_exceed_max_results() throws Exception {
        Path file = tempDir.resolve("many.txt");
        Files.writeString(file, "hello 1\nhello 2\nhello 3");

        ObjectNode args = grepArgs("hello");
        args.put("maxResults", 2);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 2")
                .contains("(truncated at 2)")
                .contains(file + ":1:hello 1")
                .contains(file + ":2:hello 2")
                .doesNotContain("hello 3");
        assertThat(matchLines(result.text()))
                .hasSize(2);
    }

    @Test
    void should_clamp_max_results_to_at_least_one() throws Exception {
        Path file = tempDir.resolve("many.txt");
        Files.writeString(file, "hello 1\nhello 2");

        ObjectNode args = grepArgs("hello");
        args.put("maxResults", 0);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains("(truncated at 1)");
        assertThat(matchLines(result.text()))
                .hasSize(1);
    }

    @Test
    void should_clamp_max_results_to_hard_max() throws Exception {
        createMatchingFiles(FsLimits.MAX_GREP_RESULTS + 1);

        ObjectNode args = grepArgs("hello");
        args.put("maxResults", FsLimits.MAX_GREP_RESULTS + 50);

        ToolExecutionResultMessage result = execute(args);

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: " + FsLimits.MAX_GREP_RESULTS)
                .contains("(truncated at " + FsLimits.MAX_GREP_RESULTS + ")");
        assertThat(matchLines(result.text()))
                .hasSize(FsLimits.MAX_GREP_RESULTS);
    }

    @Test
    void should_return_error_when_regex_is_invalid() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "[")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Invalid regex pattern");
    }

    @Test
    void should_return_error_when_grep_path_is_missing() {
        Path missing = tempDir.resolve("no-such-dir");

        ToolExecutionResultMessage result = execute(
                Map.of("path", missing.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path does not exist");
    }

    @Test
    void should_return_error_when_grep_path_is_not_a_directory() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString(), "pattern", "hello")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path is not a directory");
    }

    @Test
    void should_reject_relative_path() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", "relative/dir", "pattern", "hello")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path must be absolute");
    }

    @Test
    void should_return_error_when_path_is_missing() {
        ToolExecutionResultMessage result = execute(
                Map.of("pattern", "hello")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'path' parameter");
    }

    @Test
    void should_return_error_when_pattern_is_missing() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'pattern' parameter");
    }

    private static boolean contentCannotBeRead(Path file) {
        try {
            Files.readAllBytes(file);
            return false;
        } catch (IOException _) {
            return true;
        }
    }

    private void createMatchingFiles(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            Files.writeString(tempDir.resolve("file-%03d.txt".formatted(i)), "hello " + i);
        }
    }

    private ObjectNode grepArgs(String pattern) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("path", tempDir.toString());
        node.put("pattern", pattern);
        return node;
    }

    private static List<String> matchLines(String text) {
        return text.lines()
                .filter(line -> !line.startsWith("Grep under ") && !line.startsWith("Matches: "))
                .toList();
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        ObjectNode node = MAPPER.createObjectNode();
        args.forEach(node::put);
        return execute(node);
    }

    private static ToolExecutionResultMessage execute(ObjectNode args) {
        return GrepFilesTool.getInstance()
                .execute(request(args.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("grepFiles")
                .arguments(arguments)
                .build();
    }
}
