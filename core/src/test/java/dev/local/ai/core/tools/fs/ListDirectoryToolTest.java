package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ListDirectoryToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_list_directory_including_dotfiles() throws Exception {
        Files.writeString(tempDir.resolve("visible.txt"), "x");
        Files.writeString(tempDir.resolve(".hidden"), "yy");
        Files.createDirectory(tempDir.resolve("subdir"));

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Directory: " + tempDir)
                .contains("Entries: 3")
                .contains("[DIR]  subdir")
                .contains("[FILE] visible.txt (1 bytes)")
                .contains("[FILE] .hidden (2 bytes)")
                .doesNotContain("showing first");
    }

    @Test
    void should_list_directories_before_files_and_sort_names_case_insensitively() throws Exception {
        Files.writeString(tempDir.resolve("beta.txt"), "b");
        Files.createDirectory(tempDir.resolve("zeta"));
        Files.writeString(tempDir.resolve("_notes.txt"), "n");
        Files.writeString(tempDir.resolve("Gamma.txt"), "g");
        Files.createDirectory(tempDir.resolve("Alpha"));
        Files.createDirectory(tempDir.resolve("_cache"));

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(entryLines(result.text()))
                .containsExactly(
                        "[DIR]  _cache",
                        "[DIR]  Alpha",
                        "[DIR]  zeta",
                        "[FILE] _notes.txt (1 bytes)",
                        "[FILE] beta.txt (1 bytes)",
                        "[FILE] Gamma.txt (1 bytes)"
                );
    }

    @Test
    void should_not_list_nested_entries() throws Exception {
        Path nested = tempDir.resolve("pkg");
        Files.createDirectory(nested);
        Files.writeString(nested.resolve("inside.txt"), "nested");

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("[DIR]  pkg")
                .doesNotContain("inside.txt");
    }

    @Test
    void should_list_empty_directory() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo("Directory: " + tempDir + "\nEntries: 0");
    }

    @Test
    void should_return_error_when_list_path_is_missing() {
        Path missing = tempDir.resolve("no-such-dir");

        ToolExecutionResultMessage result = execute(
                Map.of("path", missing.toString())
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path does not exist");
    }

    @Test
    void should_return_error_when_list_path_is_not_a_directory() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString())
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path is not a directory");
    }

    @Test
    void should_reject_relative_path() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", "relative/dir")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path must be absolute");
    }

    @Test
    void should_return_error_when_path_is_missing() {
        ToolExecutionResultMessage result = execute(Map.of());

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'path' parameter");
    }

    @Test
    void should_list_all_entries_when_count_equals_limit() throws Exception {
        createFiles(FsLimits.MAX_LIST_ENTRIES);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Entries: " + FsLimits.MAX_LIST_ENTRIES)
                .doesNotContain("showing first");
        assertThat(entryLines(result.text()))
                .hasSize(FsLimits.MAX_LIST_ENTRIES);
    }

    @Test
    void should_truncate_listing_when_entry_count_exceeds_limit() throws Exception {
        createFiles(FsLimits.MAX_LIST_ENTRIES + 1);

        ToolExecutionResultMessage result = execute(
                Map.of("path", tempDir.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .contains("Entries: " + (FsLimits.MAX_LIST_ENTRIES + 1))
                .contains("(showing first " + FsLimits.MAX_LIST_ENTRIES + ")");
        assertThat(entryLines(result.text()))
                .hasSize(FsLimits.MAX_LIST_ENTRIES);
    }

    private void createFiles(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            Files.writeString(tempDir.resolve("file-%03d.txt".formatted(i)), "x");
        }
    }

    private static List<String> entryLines(String text) {
        return text.lines()
                .filter(line -> line.startsWith("[DIR]") || line.startsWith("[FILE]"))
                .toList();
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        ObjectNode node = MAPPER.createObjectNode();
        args.forEach(node::put);
        return ListDirectoryTool.getInstance()
                .execute(request(node.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("listDirectory")
                .arguments(arguments)
                .build();
    }
}
