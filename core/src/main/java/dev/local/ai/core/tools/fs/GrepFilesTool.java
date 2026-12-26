package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class GrepFilesTool extends AbstractFsTool {

    private static final Logger logger = LoggerFactory.getLogger(GrepFilesTool.class);
    private static final int BINARY_SAMPLE_BYTES = 8000;

    static final String TOOL_NAME = "grepFiles";

    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Searches file contents under an absolute directory for a text or regex pattern.
                    Returns matching lines with file path and line number.
                    Optional glob limits which files are scanned (example: "*.java").
                    Results are capped (default %d, hard max %d). Long lines are truncated.
                    Skips likely-binary files. Do not repeat the same failed call unchanged.
                    """.formatted(FsLimits.DEFAULT_GREP_MAX_RESULTS, FsLimits.MAX_GREP_RESULTS))
            .parameters(
                    JsonObjectSchema.builder()
                            .addStringProperty("path", "Absolute directory path to search under")
                            .addStringProperty("pattern", "Text or regex pattern to find in file contents")
                            .addStringProperty("glob", "Optional glob to filter file names, e.g. *.java")
                            .addBooleanProperty("caseInsensitive", "If true, match without case sensitivity; default false")
                            .addIntegerProperty(
                                    "maxResults",
                                    "Maximum matches to return (default %d, max %d)"
                                            .formatted(FsLimits.DEFAULT_GREP_MAX_RESULTS, FsLimits.MAX_GREP_RESULTS)
                            )
                            .required("path", "pattern")
                            .build()
            )
            .build();

    private static final class Holder {
        private static final GrepFilesTool INSTANCE = new GrepFilesTool();
    }

    GrepFilesTool() {
        super(TOOL_NAME, "Grep files", TOOL_SPEC);
    }

    public static GrepFilesTool getInstance() {
        return Holder.INSTANCE;
    }

    //TODO: we should be able to stop this operation for instance on tour stop
    @Override
    String doRun(JsonNode args) throws IOException {
        GrepFileToolsArguments arguments = getArgsOrThrow(args);

        Pattern pattern = getPatternOrThrow(arguments);

        PathMatcher fileMatcher = null;
        if (arguments.glob() != null) {
            String globSyntax = arguments.glob().startsWith("glob:") ? arguments.glob() : "glob:" + arguments.glob();
            fileMatcher = FileSystems.getDefault().getPathMatcher(globSyntax);
        }

        var filesVisitor = new GrepFilesFileVisitor(arguments, fileMatcher, pattern);
        Files.walkFileTree(arguments.root(), filesVisitor);

        return describeResult(arguments, filesVisitor);
    }

    private String describeResult(GrepFileToolsArguments arguments, GrepFilesFileVisitor filesVisitor) {
        StringBuilder out = new StringBuilder();
        out.append("Grep under ").append(arguments.root())
                .append(" for pattern '").append(arguments.patternText()).append('\'');
        if (arguments.glob() != null) {
            out.append(" (glob ").append(arguments.glob()).append(')');
        }
        out.append('\n');
        out.append("Matches: ").append(filesVisitor.getHits().size());
        if (filesVisitor.isTruncated()) {
            out.append(" (truncated at ").append(arguments.maxResults()).append(')');
        }
        out.append('\n');
        for (String hit : filesVisitor.getHits()) {
            out.append(hit).append('\n');
        }
        return out.toString().trim();
    }

    private Pattern getPatternOrThrow(GrepFileToolsArguments arguments) {
        Pattern pattern;
        try {
            int flags = arguments.caseInsensitive() ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
            pattern = Pattern.compile(arguments.patternText(), flags);
        } catch (PatternSyntaxException e) {
            throw new FsToolException("Invalid regex pattern: " + e.getMessage());
        }
        return pattern;
    }

    private GrepFileToolsArguments getArgsOrThrow(JsonNode args) {
        Path root = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        String patternText = FsArguments.requiredText(args, "pattern");
        String glob = FsArguments.optionalText(args, "glob");
        boolean caseInsensitive = FsArguments.optionalBoolean(args, "caseInsensitive", false);
        int maxResults = Math.clamp(
                FsArguments.optionalInt(args, "maxResults", FsLimits.DEFAULT_GREP_MAX_RESULTS), 1,
                FsLimits.MAX_GREP_RESULTS
        );

        if (!Files.exists(root)) {
            throw new FsToolException("Path does not exist: " + root);
        }
        if (!Files.isDirectory(root)) {
            throw new FsToolException("Path is not a directory: " + root);
        }
        return new GrepFileToolsArguments(root, patternText, glob, caseInsensitive, maxResults);
    }

    private record GrepFileToolsArguments(Path root, String patternText, String glob, boolean caseInsensitive, int maxResults) {
    }

    private static class GrepFilesFileVisitor extends SimpleFileVisitor<Path> {
        private final List<String> hits;
        private final int maxResults;
        private boolean truncated;
        private final PathMatcher fileMatcher;
        private final Pattern pattern;

        public List<String> getHits() {
            return hits;
        }

        public boolean isTruncated() {
            return truncated;
        }

        public GrepFilesFileVisitor(GrepFileToolsArguments arguments, PathMatcher fileMatcher, Pattern pattern) {
            this.hits = new ArrayList<>();
            this.maxResults = arguments.maxResults;
            this.truncated = false;
            this.fileMatcher = fileMatcher;
            this.pattern = pattern;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (hits.size() >= maxResults) {
                truncated = true;
                return FileVisitResult.TERMINATE;
            }
            if (fileShouldNotBeScanned(file, attrs)){
                return FileVisitResult.CONTINUE;
            }
            truncated = scanFile(file);
            return truncated ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
        }

        private boolean fileShouldNotBeScanned(Path file, BasicFileAttributes attrs) {
            var attributesDoNotMatch = !attrs.isRegularFile() || attrs.size() == 0;
            var fileNameDoNotMatch = fileMatcher != null &&
                    (file.getFileName() == null || !fileMatcher.matches(file.getFileName()));
            return attributesDoNotMatch || fileNameDoNotMatch;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) {
            return FileVisitResult.CONTINUE;
        }

        private boolean scanFile(Path file) {
            try {
                if (looksBinary(file)) {
                    return false;
                }
                CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPLACE)
                        .onUnmappableCharacter(CodingErrorAction.REPLACE);
                try (BoundedLineReader lines = new BoundedLineReader(
                        new InputStreamReader(Files.newInputStream(file), decoder),
                        FsLimits.MAX_GREP_SCAN_LINE_CHARS
                )) {
                    String line;
                    int lineNumber = 0;
                    while ((line = lines.readLine()) != null) {
                        lineNumber++;
                        if (hits.size() >= maxResults) {
                            return true;
                        }
                        Matcher matcher = pattern.matcher(line);
                        if (matcher.find()) {
                            FsText.Truncated truncatedLine = FsText.truncate(line, FsLimits.MAX_GREP_LINE_CHARS);
                            String shown = truncatedLine.truncated()
                                    ? truncatedLine.text() + "…"
                                    : truncatedLine.text();
                            hits.add(file + ":" + lineNumber + ":" + shown);
                        }
                    }
                }
            } catch (IOException e) {
                logger.warn("Filesystem tool grepFiles failed to scan file {}", file, e);
            }
            return false;
        }

        private static boolean looksBinary(Path file) throws IOException {
            byte[] sample = new byte[BINARY_SAMPLE_BYTES];
            int read;
            try (InputStream in = Files.newInputStream(file)) {
                read = in.readNBytes(sample, 0, sample.length);
            }
            for (int i = 0; i < read; i++) {
                if (sample[i] == 0) {
                    return true;
                }
            }
            return false;
        }
    }
}
