package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

public final class SearchFilesTool extends AbstractFsTool {

    static final String TOOL_NAME = "searchFiles";

    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Recursively finds files and directories under an absolute path whose names match a glob pattern.
                    Example patterns: "*.java", "**/*.md", "pom.xml".
                    Returns absolute paths, capped at %d results with a truncation note.
                    Do not repeat the same failed call unchanged.
                    """.formatted(FsLimits.MAX_SEARCH_RESULTS))
            .parameters(
                    JsonObjectSchema.builder()
                            .addStringProperty("path", "Absolute directory path to search under")
                            .addStringProperty("pattern", "Glob pattern matched against file names and relative paths")
                            .required("path", "pattern")
                            .build()
            )
            .build();

    private static final class Holder {
        private static final SearchFilesTool INSTANCE = new SearchFilesTool();
    }

    SearchFilesTool() {
        super(TOOL_NAME, "Search files", TOOL_SPEC);
    }

    public static SearchFilesTool getInstance() {
        return Holder.INSTANCE;
    }

    @Override
    String doRun(JsonNode args) throws IOException {
        Path root = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        String pattern = FsArguments.requiredText(args, "pattern");
        if (!Files.exists(root)) {
            throw new FsToolException("Path does not exist: " + root);
        }
        if (!Files.isDirectory(root)) {
            throw new FsToolException("Path is not a directory: " + root);
        }

        String glob = pattern.startsWith("glob:") ? pattern : "glob:" + pattern;
        PathMatcher matcher = FileSystems.getDefault().getPathMatcher(glob);

        var toolFileVisitor = new ToolFileVisitor(root,matcher);
        Files.walkFileTree(root, toolFileVisitor);

        StringBuilder out = new StringBuilder();
        out.append("Search under ").append(root)
                .append(" for pattern '").append(pattern).append("'\n");
        out.append("Matches: ").append(toolFileVisitor.getMatches().size());
        if (toolFileVisitor.isTruncated()) {
            out.append(" (truncated at ").append(FsLimits.MAX_SEARCH_RESULTS).append(')');
        }
        out.append('\n');
        for (String match : toolFileVisitor.getMatches()) {
            out.append(match).append('\n');
        }
        return out.toString().trim();
    }

    private static class ToolFileVisitor extends SimpleFileVisitor<Path> {
        private final List<String> matches;
        private boolean truncated;
        private final Path root;
        private final PathMatcher matcher;

        public ToolFileVisitor(Path root, PathMatcher matcher) {
            this.matches = new ArrayList<>();
            this.truncated = false;
            this.root = root;
            this.matcher = matcher;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            if (matches.size() >= FsLimits.MAX_SEARCH_RESULTS) {
                truncated = true;
                return FileVisitResult.TERMINATE;
            }
            if (!dir.equals(root) && matches(dir)) {
                matches.add(dir.toString());
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (matches.size() >= FsLimits.MAX_SEARCH_RESULTS) {
                truncated = true;
                return FileVisitResult.TERMINATE;
            }
            if (matches(file)) {
                matches.add(file.toString());
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) {
            return FileVisitResult.CONTINUE;
        }

        private boolean matches(Path candidate) {
            Path fileName = candidate.getFileName();
            if (fileName != null && matcher.matches(fileName)) {
                return true;
            }
            Path relative = root.relativize(candidate);
            return matcher.matches(relative);
        }

        public List<String> getMatches() {
            return matches;
        }

        public boolean isTruncated() {
            return truncated;
        }
    }
}
