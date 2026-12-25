package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SearchFilesToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_search_files_by_glob_pattern() throws Exception {
        Files.writeString(tempDir.resolve("a.java"), "class A {}");
        Files.writeString(tempDir.resolve("b.txt"), "text");
        Path nested = tempDir.resolve("pkg");
        Files.createDirectories(nested);
        Files.writeString(nested.resolve("c.java"), "class C {}");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Search under " + tempDir)
                .contains("for pattern '*.java'")
                .contains("Matches: 2")
                .contains(tempDir.resolve("a.java").toString())
                .contains(nested.resolve("c.java").toString())
                .doesNotContain(tempDir.resolve("b.txt").toString())
                .doesNotContain("truncated");
    }

    @Test
    void should_accept_pattern_already_prefixed_with_glob() throws Exception {
        Files.writeString(tempDir.resolve("a.java"), "class A {}");
        Files.writeString(tempDir.resolve("b.txt"), "text");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "glob:*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("for pattern 'glob:*.java'")
                .contains("Matches: 1")
                .contains(tempDir.resolve("a.java").toString())
                .doesNotContain(tempDir.resolve("b.txt").toString());
    }

    @Test
    void should_match_directory_names() throws Exception {
        Path nested = tempDir.resolve("pkg");
        Files.createDirectories(nested);
        Files.writeString(nested.resolve("c.java"), "class C {}");
        Files.createDirectories(tempDir.resolve("other"));

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "pkg")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 1")
                .contains(nested.toString())
                .doesNotContain(tempDir.resolve("other").toString())
                .doesNotContain(nested.resolve("c.java").toString());
    }

    @Test
    void should_match_relative_path_when_file_name_does_not_match() throws Exception {
        Path nested = tempDir.resolve("pkg");
        Files.createDirectories(nested);
        Path nestedJava = nested.resolve("c.java");
        Files.writeString(nestedJava, "class C {}");
        Files.writeString(tempDir.resolve("c.java"), "class Root {}");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "pkg/*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains(nestedJava.toString())
                .doesNotContain(tempDir.resolve("c.java").toString());
    }

    @Test
    void should_return_zero_matches_when_nothing_matches() throws Exception {
        Files.writeString(tempDir.resolve("notes.txt"), "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: 0")
                .doesNotContain("truncated");
    }

    @Test
    void should_return_error_when_search_path_is_missing() {
        Path missing = tempDir.resolve("no-such-dir");

        ToolExecutionResultMessage result = execute(
                Map.of("path", missing.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path does not exist");
    }

    @Test
    void should_return_error_when_search_path_is_not_a_directory() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path is not a directory");
    }

    @Test
    void should_reject_relative_path() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", "relative/dir", "pattern", "*.java")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path must be absolute");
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

    @Test
    void should_return_all_matches_when_result_count_equals_limit() throws Exception {
        createMatchingFiles(FsLimits.MAX_SEARCH_RESULTS);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: " + FsLimits.MAX_SEARCH_RESULTS)
                .doesNotContain("truncated");
        assertThat(matchLineCount(result.text()))
                .isEqualTo(FsLimits.MAX_SEARCH_RESULTS);
    }

    @Test
    void should_truncate_file_matches_when_result_count_exceeds_limit() throws Exception {
        createMatchingFiles(FsLimits.MAX_SEARCH_RESULTS + 1);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "*.java")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: " + FsLimits.MAX_SEARCH_RESULTS)
                .contains("(truncated at " + FsLimits.MAX_SEARCH_RESULTS + ")");
        assertThat(matchLineCount(result.text()))
                .isEqualTo(FsLimits.MAX_SEARCH_RESULTS);
    }

    @Test
    void should_truncate_directory_matches_when_result_count_exceeds_limit() throws Exception {
        for (int i = 0; i < FsLimits.MAX_SEARCH_RESULTS + 1; i++) {
            Files.createDirectory(tempDir.resolve("dir-" + i));
        }

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString(), "pattern", "dir-*")
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Matches: " + FsLimits.MAX_SEARCH_RESULTS)
                .contains("(truncated at " + FsLimits.MAX_SEARCH_RESULTS + ")");
        assertThat(matchLineCount(result.text()))
                .isEqualTo(FsLimits.MAX_SEARCH_RESULTS);
    }

    private void createMatchingFiles(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            Files.writeString(tempDir.resolve("file-" + i + ".java"), "class F {}");
        }
    }

    private static int matchLineCount(String text) {
        return (int) text.lines()
                .filter(line -> !line.startsWith("Search under ")
                        && !line.startsWith("Matches: "))
                .count();
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        ObjectNode node = MAPPER.createObjectNode();
        args.forEach(node::put);
        return SearchFilesTool.getInstance()
                .execute(request(node.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("searchFiles")
                .arguments(arguments)
                .build();
    }
}
