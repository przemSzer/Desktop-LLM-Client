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

class ReadFileToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_read_existing_utf8_file() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello fs");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo("hello fs");
    }

    @Test
    void should_return_error_when_read_path_is_missing() {
        Path missing = tempDir.resolve("no-such-file.txt");

        ToolExecutionResultMessage result = execute(
                Map.of("path", missing.toString())
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("File does not exist");
    }

    @Test
    void should_reject_relative_path() {
        ToolExecutionResultMessage result = execute(
                Map.of("path", "relative/notes.txt")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path must be absolute");
    }

    @Test
    void should_return_error_when_path_is_not_a_regular_file() throws Exception {
        Path directory = tempDir.resolve("folder");
        Files.createDirectory(directory);

        ToolExecutionResultMessage result = execute(
                Map.of("path", directory.toString())
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path is not a regular file");
    }

    @Test
    void should_truncate_content_when_file_exceeds_max_read_chars() throws Exception {
        Path file = tempDir.resolve("large.txt");
        String visible = "a".repeat(FsLimits.MAX_READ_CHARS);
        String content = visible + "TAIL";
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo(visible
                        + "\n\n[truncated: showing first "
                        + FsLimits.MAX_READ_CHARS
                        + " characters of a "
                        + Files.size(file)
                        + "-byte file]");
    }

    @Test
    void should_return_full_content_when_file_has_exactly_max_read_chars() throws Exception {
        Path file = tempDir.resolve("exact-limit.txt");
        String content = "b".repeat(FsLimits.MAX_READ_CHARS);
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString())
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo(content);
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        ObjectNode node = MAPPER.createObjectNode();
        args.forEach(node::put);
        return ReadFileTool.getInstance()
                .execute(request(node.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("readFile")
                .arguments(arguments)
                .build();
    }
}
