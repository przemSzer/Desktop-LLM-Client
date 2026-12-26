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

class EditFileToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_edit_file_replacing_first_match_only() throws Exception {
        Path file = tempDir.resolve("edit.txt");
        Files.writeString(file, "one two one");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "one",
                        "newText", "ONE"
                )
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo("Edited " + file + " (1 replacement)");
        assertThat(Files.readString(file))
                .isEqualTo("ONE two one");
    }

    @Test
    void should_edit_file_replacing_all_matches_when_requested() throws Exception {
        Path file = tempDir.resolve("edit-all.txt");
        Files.writeString(file, "one two one");

        ToolExecutionResultMessage result = execute(args -> {
            args.put("path", file.toString());
            args.put("oldText", "one");
            args.put("newText", "ONE");
            args.put("replaceAll", true);
        });

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo("Edited " + file + " (2 replacements)");
        assertThat(Files.readString(file))
                .isEqualTo("ONE two ONE");
    }

    @Test
    void should_use_singular_replacement_word_when_replace_all_matches_once() throws Exception {
        Path file = tempDir.resolve("edit-all-once.txt");
        Files.writeString(file, "one two");

        ToolExecutionResultMessage result = execute(args -> {
            args.put("path", file.toString());
            args.put("oldText", "one");
            args.put("newText", "ONE");
            args.put("replaceAll", true);
        });

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.text())
                .isEqualTo("Edited " + file + " (1 replacement)");
        assertThat(Files.readString(file))
                .isEqualTo("ONE two");
    }

    @Test
    void should_delete_old_text_when_new_text_is_empty() throws Exception {
        Path file = tempDir.resolve("delete.txt");
        Files.writeString(file, "keep remove keep");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", " remove",
                        "newText", ""
                )
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(Files.readString(file))
                .isEqualTo("keep keep");
    }

    @Test
    void should_match_old_text_after_normalizing_crlf_line_endings() throws Exception {
        Path file = tempDir.resolve("crlf.txt");
        Files.writeString(file, "hello\r\nworld");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "hello\nworld",
                        "newText", "hello\nthere"
                )
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(Files.readString(file))
                .isEqualTo("hello\nthere");
    }

    @Test
    void should_return_error_when_edit_old_text_is_not_found() throws Exception {
        Path file = tempDir.resolve("missing-old.txt");
        Files.writeString(file, "alpha beta");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "gamma",
                        "newText", "delta"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Could not find oldText")
                .contains("alpha beta")
                .doesNotContain("preview truncated");
        assertThat(Files.readString(file))
                .isEqualTo("alpha beta");
    }

    @Test
    void should_truncate_preview_when_old_text_is_missing_in_long_file() throws Exception {
        Path file = tempDir.resolve("long.txt");
        String content = "a".repeat(FsLimits.EDIT_PREVIEW_CHARS) + "TAIL";
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "missing",
                        "newText", "x"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Could not find oldText")
                .contains("a".repeat(FsLimits.EDIT_PREVIEW_CHARS))
                .contains("...[preview truncated]")
                .doesNotContain("TAIL");
        assertThat(Files.readString(file))
                .isEqualTo(content);
    }

    @Test
    void should_keep_full_preview_when_file_length_equals_preview_limit() throws Exception {
        Path file = tempDir.resolve("exact-preview.txt");
        String content = "b".repeat(FsLimits.EDIT_PREVIEW_CHARS);
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "missing",
                        "newText", "x"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains(content)
                .doesNotContain("preview truncated");
    }

    @Test
    void should_return_error_when_edit_path_is_missing() {
        Path missing = tempDir.resolve("no-such-file.txt");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", missing.toString(),
                        "oldText", "a",
                        "newText", "b"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("File does not exist");
    }

    @Test
    void should_return_error_when_edit_path_is_not_a_regular_file() throws Exception {
        Path directory = tempDir.resolve("folder");
        Files.createDirectory(directory);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", directory.toString(),
                        "oldText", "a",
                        "newText", "b"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path is not a regular file");
    }

    @Test
    void should_reject_relative_path() {
        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", "relative/notes.txt",
                        "oldText", "a",
                        "newText", "b"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Path must be absolute");
    }

    @Test
    void should_return_error_when_path_is_missing() {
        ToolExecutionResultMessage result = execute(
                Map.of("oldText", "a", "newText", "b")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'path' parameter");
    }

    @Test
    void should_return_error_when_old_text_is_missing() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString(), "newText", "b")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'oldText' parameter");
    }

    @Test
    void should_edit_file_when_size_equals_limit() throws Exception {
        Path file = tempDir.resolve("exact-limit.txt");
        String content = "hello" + "x".repeat(FsLimits.MAX_EDIT_FILE_BYTES - 5);
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "hello",
                        "newText", "HELLO"
                )
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(Files.readString(file))
                .startsWith("HELLO");
    }

    @Test
    void should_return_error_when_file_exceeds_size_limit() throws Exception {
        Path file = tempDir.resolve("too-large.txt");
        String content = "hello" + "x".repeat(FsLimits.MAX_EDIT_FILE_BYTES - 4);
        Files.writeString(file, content);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "hello",
                        "newText", "HELLO"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("File is too large to edit")
                .contains("max " + FsLimits.MAX_EDIT_FILE_BYTES);
        assertThat(Files.readString(file))
                .isEqualTo(content);
    }

    @Test
    void should_edit_file_when_old_and_new_text_lengths_equal_limit() throws Exception {
        Path file = tempDir.resolve("exact-text-limit.txt");
        String oldText = "a".repeat(FsLimits.MAX_EDIT_TEXT_CHARS);
        String newText = "b".repeat(FsLimits.MAX_EDIT_TEXT_CHARS);
        Files.writeString(file, oldText);

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", oldText,
                        "newText", newText
                )
        );

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(Files.readString(file))
                .isEqualTo(newText);
    }

    @Test
    void should_return_error_when_old_text_exceeds_length_limit() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "a".repeat(FsLimits.MAX_EDIT_TEXT_CHARS + 1),
                        "newText", "b"
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Parameter 'oldText' is too long");
        assertThat(Files.readString(file))
                .isEqualTo("hello");
    }

    @Test
    void should_return_error_when_new_text_exceeds_length_limit() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of(
                        "path", file.toString(),
                        "oldText", "hello",
                        "newText", "b".repeat(FsLimits.MAX_EDIT_TEXT_CHARS + 1)
                )
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Parameter 'newText' is too long");
        assertThat(Files.readString(file))
                .isEqualTo("hello");
    }

    @Test
    void should_return_error_when_new_text_is_missing() throws Exception {
        Path file = tempDir.resolve("notes.txt");
        Files.writeString(file, "hello");

        ToolExecutionResultMessage result = execute(
                Map.of("path", file.toString(), "oldText", "hello")
        );

        assertThat(result.isError())
                .isTrue();
        assertThat(result.text())
                .contains("Missing required 'newText' parameter");
        assertThat(Files.readString(file))
                .isEqualTo("hello");
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        return execute(node -> args.forEach(node::put));
    }

    private static ToolExecutionResultMessage execute(ArgBuilder argBuilder) {
        ObjectNode node = MAPPER.createObjectNode();
        argBuilder.accept(node);
        return EditFileTool.getInstance()
                .execute(request(node.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("editFile")
                .arguments(arguments)
                .build();
    }

    @FunctionalInterface
    private interface ArgBuilder {
        void accept(ObjectNode node);
    }
}
