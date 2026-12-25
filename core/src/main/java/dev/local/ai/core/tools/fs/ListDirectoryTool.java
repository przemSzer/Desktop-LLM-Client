package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ListDirectoryTool extends AbstractFsTool {

    static final String TOOL_NAME = "listDirectory";

    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Lists files and directories at an absolute path (non-recursive).
                    Each entry is marked [DIR] or [FILE]; files include size in bytes.
                    Dotfiles are included. Results are capped at %d entries with a truncation note.
                    Do not repeat the same failed call unchanged.
                    """.formatted(FsLimits.MAX_LIST_ENTRIES))
            .parameters(
                    JsonObjectSchema.builder()
                            .addStringProperty("path", "Absolute path of the directory to list")
                            .required("path")
                            .build()
            )
            .build();

    private static final class Holder {
        private static final ListDirectoryTool INSTANCE = new ListDirectoryTool();
    }

    ListDirectoryTool() {
        super(TOOL_NAME, "List directory", TOOL_SPEC);
    }

    public static ListDirectoryTool getInstance() {
        return Holder.INSTANCE;
    }

    @Override
    String doRun(JsonNode args) throws IOException {
        Path path = getPathOrThrow(args);

        List<Entry> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
            for (Path child : stream) {
                entries.add(toEntry(child));
            }
        }
        entries.sort(Comparator
                .comparing((Entry e) -> e.directory ? 0 : 1)
                .thenComparing(e -> e.name, String.CASE_INSENSITIVE_ORDER)
        );

        boolean truncated = entries.size() > FsLimits.MAX_LIST_ENTRIES;
        List<Entry> shown = truncated
                ? entries.subList(0, FsLimits.MAX_LIST_ENTRIES)
                : entries;

        StringBuilder out = new StringBuilder();
        out.append("Directory: ").append(path).append('\n');
        out.append("Entries: ").append(entries.size());
        if (truncated) {
            out.append(" (showing first ").append(FsLimits.MAX_LIST_ENTRIES).append(')');
        }
        out.append('\n');
        for (Entry entry : shown) {
            if (entry.directory) {
                out.append("[DIR]  ").append(entry.name).append('\n');
            } else {
                out.append("[FILE] ").append(entry.name).append(" (").append(entry.size).append(" bytes)\n");
            }
        }
        return out.toString().trim();
    }

    private static @NonNull Path getPathOrThrow(JsonNode args) {
        Path path = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        if (!Files.exists(path)) {
            throw new FsToolException("Path does not exist: " + path);
        }
        if (!Files.isDirectory(path)) {
            throw new FsToolException("Path is not a directory: " + path);
        }
        return path;
    }

    private static Entry toEntry(Path child) throws IOException {
        boolean directory = Files.isDirectory(child);
        long size = directory ? 0L : Files.size(child);
        return new Entry(child.getFileName().toString(), directory, size);
    }

    private record Entry(String name, boolean directory, long size) {}
}
