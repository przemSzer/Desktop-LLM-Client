package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.local.ai.core.tools.ITool;
import dev.local.ai.core.tools.ToolDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Optional;

abstract class AbstractFsTool implements ITool {

    private final Logger logger = LoggerFactory.getLogger(getClass());
    private final String toolName;
    private final String displayName;
    private final ToolSpecification toolSpecification;

    AbstractFsTool(String toolName, String displayName, ToolSpecification toolSpecification) {
        this.toolName = toolName;
        this.displayName = displayName;
        this.toolSpecification = toolSpecification;
    }

    String toolName() {
        return toolName;
    }

    String displayName(){
        return displayName;
    }

    ToolSpecification specification(){
        return toolSpecification;
    }

    abstract String doRun(JsonNode args) throws IOException;

    public final ToolDescriptor toDescriptor() {
        return new ToolDescriptor(toolName(), displayName(), specification(), this);
    }

    @Override
    public final Optional<ToolExecutionResultMessage> execute(ToolExecutionRequest request) {
        if (!canExecute(request)) {
            return Optional.empty();
        }
        try {
            JsonNode args = FsArguments.parse(request);
            String result = doRun(args);
            return Optional.of(ToolExecutionResultMessage.from(request, result));
        } catch (FsToolException e) {
            logger.warn("Filesystem tool {} failed: {}", toolName(), e.getMessage());
            return Optional.of(errorMessage(request, e.getMessage()));
        } catch (IOException io){
            logger.error("Filesystem tool {} failed with io exceptions for request {}", toolName(),request.id(), io);

            String message = io.getMessage();
            if (message == null || message.isBlank()) {
                message = io.getClass().getSimpleName();
            }
            return Optional.of(errorMessage(request, message));
        } catch (Exception e) {
            logger.error("Filesystem tool {} failed with unexpected exception for request {}", toolName(),request.id(), e);
            return Optional.of(errorMessage(request, "Unexpected error occurred"));
        }
    }

    final boolean canExecute(ToolExecutionRequest request) {
        return toolName().equals(request.name());
    }

    private static ToolExecutionResultMessage errorMessage(ToolExecutionRequest request, String text) {
        return ToolExecutionResultMessage.builder()
                .isError(true)
                .id(request.id())
                .toolName(request.name())
                .text("Error: " + text)
                .build();
    }
}
