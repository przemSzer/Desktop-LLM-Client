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

class WriteFileToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void should_write_file_and_create_parent_directories() throws Exception {
        Path file = tempDir.resolve("nested").resolve("out.txt");

        ToolExecutionResultMessage writeResult = execute(
                Map.of("path", file.toString(), "content", "created")
        );

        assertThat(writeResult.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(writeResult.text())
                .contains("Created")
                .contains(file.toString());
        assertThat(Files.readString(file))
                .isEqualTo("created");
    }

    private static ToolExecutionResultMessage execute(Map<String, String> args) {
        ObjectNode node = MAPPER.createObjectNode();
        args.forEach(node::put);
        return WriteFileTool.getInstance()
                .execute(request(node.toString()))
                .orElseThrow();
    }

    private static ToolExecutionRequest request(String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name("writeFile")
                .arguments(arguments)
                .build();
    }
}
