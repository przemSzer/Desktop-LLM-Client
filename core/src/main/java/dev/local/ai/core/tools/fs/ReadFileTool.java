package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ReadFileTool extends AbstractFsTool {

    static final String TOOL_NAME = "readFile";

    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Reads a UTF-8 text file and returns its contents.
                    Pass an absolute path. Binary files are not supported.
                    Large files are truncated after %d characters with a truncation note.
                    Do not repeat the same failed call unchanged.
                    """.formatted(FsLimits.MAX_READ_CHARS))
            .parameters(
                    JsonObjectSchema.builder()
                            .addStringProperty("path", "Absolute path of the file to read")
                            .required("path")
                            .build()
            )
            .build();

    private static final class Holder {
        private static final ReadFileTool INSTANCE = new ReadFileTool();
    }

    ReadFileTool() {
        super(TOOL_NAME, "Read file", TOOL_SPEC);
    }

    public static ReadFileTool getInstance() {
        return Holder.INSTANCE;
    }

    @Override
    String doRun(JsonNode args) throws IOException {
        Path path = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        if (!Files.exists(path)) {
            throw new FsToolException("File does not exist: " + path);
        }
        if (!Files.isRegularFile(path)) {
            throw new FsToolException("Path is not a regular file: " + path);
        }
        FsText.Truncated prefix = readUtf8Prefix(path, FsLimits.MAX_READ_CHARS);
        if (!prefix.truncated()) {
            return prefix.text();
        }
        return prefix.text()
                + "\n\n[truncated: showing first "
                + FsLimits.MAX_READ_CHARS
                + " characters of a "
                + Files.size(path)
                + "-byte file]";
    }

    private static FsText.Truncated readUtf8Prefix(Path path, int maxChars) throws IOException {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        char[] buffer = new char[maxChars + 1];
        int total = 0;
        try (Reader reader = new InputStreamReader(Files.newInputStream(path), decoder)) {
            while (total < buffer.length) {
                int read = reader.read(buffer, total, buffer.length - total);
                if (read < 0) {
                    break;
                }
                total += read;
            }
        }
        if (total <= maxChars) {
            return new FsText.Truncated(new String(buffer, 0, total), false);
        }
        return new FsText.Truncated(new String(buffer, 0, maxChars), true);
    }
}
