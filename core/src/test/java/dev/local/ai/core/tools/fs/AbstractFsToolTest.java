package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.local.ai.core.tools.ToolDescriptor;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class AbstractFsToolTest {

    private static final String TOOL_NAME = "stubTool";
    private static final String DISPLAY_NAME = "Stub tool";
    private static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("Stub filesystem tool for AbstractFsTool tests")
            .parameters(JsonObjectSchema.builder().build())
            .build();

    @Test
    void should_return_empty_when_tool_name_does_not_match() {
        StubFsTool tool = stub(args -> "ok");

        var result = tool.execute(request("otherTool", "{}"));

        assertThat(result)
                .isEmpty();
    }

    @Test
    void should_reject_execution_when_tool_name_does_not_match() {
        StubFsTool tool = stub(args -> "ok");

        assertThat(tool.canExecute(request("otherTool", "{}")))
                .isFalse();
    }

    @Test
    void should_accept_execution_when_tool_name_matches() {
        StubFsTool tool = stub(args -> "ok");

        assertThat(tool.canExecute(request(TOOL_NAME, "{}")))
                .isTrue();
    }

    @Test
    void should_return_do_run_result_when_tool_name_matches() {
        StubFsTool tool = stub(args -> "ran:" + args.get("value").asText());

        ToolExecutionResultMessage result = execute(tool, "{\"value\":\"hello\"}");

        assertThat(result.isError())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.id())
                .isEqualTo("tool-1");
        assertThat(result.toolName())
                .isEqualTo(TOOL_NAME);
        assertThat(result.text())
                .isEqualTo("ran:hello");
    }

    @Test
    void should_return_error_when_do_run_throws_fs_tool_exception() {
        StubFsTool tool = stub(args -> {
            throw new FsToolException("path is blocked");
        });

        ToolExecutionResultMessage result = execute(tool, "{}");

        assertError(result, "Error: path is blocked");
    }

    @Test
    void should_return_error_when_arguments_json_is_invalid() {
        StubFsTool tool = stub(args -> "ok");

        ToolExecutionResultMessage result = execute(tool, "{not-json");

        assertThat(result.isError())
                .isTrue();
        assertThat(result.id())
                .isEqualTo("tool-1");
        assertThat(result.toolName())
                .isEqualTo(TOOL_NAME);
        assertThat(result.text())
                .startsWith("Error: Invalid tool arguments JSON:");
    }

    @Test
    void should_return_error_with_io_exception_message_when_do_run_fails_with_io_exception() {
        StubFsTool tool = stub(args -> {
            throw new IOException("disk failed");
        });

        ToolExecutionResultMessage result = execute(tool, "{}");

        assertError(result, "Error: disk failed");
    }

    @Test
    void should_return_error_with_exception_class_name_when_io_failure_has_null_message() {
        StubFsTool tool = stub(args -> {
            throw new IOException();
        });

        ToolExecutionResultMessage result = execute(tool, "{}");

        assertError(result, "Error: IOException");
    }

    @Test
    void should_return_error_with_exception_class_name_when_io_failure_has_blank_message() {
        StubFsTool tool = stub(args -> {
            throw new IOException("   ");
        });

        ToolExecutionResultMessage result = execute(tool, "{}");

        assertError(result, "Error: IOException");
    }

    @Test
    void should_return_generic_error_when_do_run_fails_unexpectedly() {
        StubFsTool tool = stub(args -> {
            throw new IllegalStateException("internal boom");
        });

        ToolExecutionResultMessage result = execute(tool, "{}");

        assertError(result, "Error: Unexpected error occurred");
        assertThat(result.text())
                .doesNotContain("internal boom")
                .doesNotContain("IllegalStateException");
    }

    @Test
    void should_expose_name_display_name_specification_and_executor_in_descriptor() {
        StubFsTool tool = stub(args -> "ok");

        ToolDescriptor descriptor = tool.toDescriptor();

        assertThat(tool.toolName())
                .isEqualTo(TOOL_NAME);
        assertThat(tool.displayName())
                .isEqualTo(DISPLAY_NAME);
        assertThat(tool.specification())
                .isSameAs(TOOL_SPEC);
        assertThat(descriptor.id())
                .isEqualTo(TOOL_NAME);
        assertThat(descriptor.displayName())
                .isEqualTo(DISPLAY_NAME);
        assertThat(descriptor.specification())
                .isSameAs(TOOL_SPEC);
        assertThat(descriptor.executor())
                .isSameAs(tool);
        assertThat(descriptor.group())
                .isEqualTo(ToolDescriptor.LOCAL_GROUP);
    }

    private static StubFsTool stub(DoRun action) {
        return new StubFsTool(action);
    }

    private static ToolExecutionResultMessage execute(StubFsTool tool, String arguments) {
        return tool.execute(request(TOOL_NAME, arguments))
                .orElseThrow();
    }

    private static void assertError(ToolExecutionResultMessage result, String text) {
        assertThat(result.isError())
                .isTrue();
        assertThat(result.id())
                .isEqualTo("tool-1");
        assertThat(result.toolName())
                .isEqualTo(TOOL_NAME);
        assertThat(result.text())
                .isEqualTo(text);
    }

    private static ToolExecutionRequest request(String name, String arguments) {
        return ToolExecutionRequest.builder()
                .id("tool-1")
                .name(name)
                .arguments(arguments)
                .build();
    }

    @FunctionalInterface
    private interface DoRun {
        String run(JsonNode args) throws IOException;
    }

    private static final class StubFsTool extends AbstractFsTool {

        private final DoRun action;

        private StubFsTool(DoRun action) {
            super(TOOL_NAME, DISPLAY_NAME, TOOL_SPEC);
            this.action = action;
        }

        @Override
        String doRun(JsonNode args) throws IOException {
            return action.run(args);
        }
    }
}
