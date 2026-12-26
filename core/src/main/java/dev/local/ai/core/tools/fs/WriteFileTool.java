package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class WriteFileTool extends AbstractFsTool {

    static final String TOOL_NAME = "writeFile";

    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Creates a new UTF-8 text file or overwrites an existing one.
                    Pass an absolute path and the full file content.
                    Missing parent directories are created automatically.
                    Prefer editFile for small changes to existing files.
                    Do not repeat the same failed call unchanged.
                    """)
            .parameters(
                    JsonObjectSchema.builder()
                            .addStringProperty("path", "Absolute path of the file to create or overwrite")
                            .addStringProperty("content", "Full UTF-8 text content to write")
                            .required("path", "content")
                            .build()
            )
            .build();

    private static final class Holder {
        private static final WriteFileTool INSTANCE = new WriteFileTool();
    }

    WriteFileTool() {
        super(TOOL_NAME, "Write file", TOOL_SPEC);
    }

    public static WriteFileTool getInstance() {
        return Holder.INSTANCE;
    }

    @Override
    String doRun(JsonNode args) throws IOException {
        Path path = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        JsonNode contentNode = args.get("content");
        if (contentNode == null || contentNode.isNull()) {
            throw new FsToolException("Missing required 'content' parameter");
        }
        String content = contentNode.asText("");

        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        boolean existed = Files.exists(path);
        Files.writeString(
                path,
                content,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );
        return (existed ? "Overwrote" : "Created")
                + " file "
                + path
                + " ("
                + content.getBytes(StandardCharsets.UTF_8).length
                + " bytes)";
    }
}
