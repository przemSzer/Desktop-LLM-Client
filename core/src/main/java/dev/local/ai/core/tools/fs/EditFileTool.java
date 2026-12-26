package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class EditFileTool extends AbstractFsTool {

    static final String TOOL_NAME = "editFile";
    static final String OLD_TEXT_PARAM_NAME = "oldText";
    static final String NEW_TEXT_PARAM_NAME = "newText";
    
    static final ToolSpecification TOOL_SPEC = ToolSpecification.builder()
            .name(TOOL_NAME)
            .description("""
                    Replaces exact text in an existing UTF-8 file.
                    Pass absolute path, oldText to find, and newText replacement.
                    Line endings are normalized to LF for matching.
                    By default only the first match is replaced; set replaceAll=true to replace every match.
                    Fails if oldText is not found. Prefer this over writeFile for small edits.
                    Files larger than %d bytes and oldText/newText longer than %d characters are rejected.
                    Do not repeat the same failed call unchanged.
                    """.formatted(FsLimits.MAX_EDIT_FILE_BYTES, FsLimits.MAX_EDIT_TEXT_CHARS))
            .parameters(
                JsonObjectSchema.builder()
                                .addStringProperty("path", "Absolute path of the file to edit")
                                .addStringProperty(OLD_TEXT_PARAM_NAME, "Exact text to find in the file")
                                .addStringProperty(NEW_TEXT_PARAM_NAME, "Replacement text")
                                .addBooleanProperty(
                                "replaceAll",
                            "If true, replace every match; default false (first match only)"
                                )
                                .required("path", OLD_TEXT_PARAM_NAME, NEW_TEXT_PARAM_NAME)
                                .build()
            )
            .build();

    private static final class Holder {
        private static final EditFileTool INSTANCE = new EditFileTool();
    }

    EditFileTool() {
        super(TOOL_NAME, "Edit file", TOOL_SPEC);
    }

    public static EditFileTool getInstance() {
        return Holder.INSTANCE;
    }

    private InputParams parseInputOrThrow(JsonNode args) throws IOException {
        Path path = FsPaths.requireAbsolutePath(FsArguments.requiredText(args, "path"));
        String oldText = FsArguments.requiredText(args, OLD_TEXT_PARAM_NAME);
        JsonNode newTextNode = args.get(NEW_TEXT_PARAM_NAME);
        if (newTextNode == null || newTextNode.isNull()) {
            throw new FsToolException("Missing required 'newText' parameter");
        }
        //TODO: avoid suspicius binary code/scripts etc.
        String newText = newTextNode.asText("");
        boolean replaceAll = FsArguments.optionalBoolean(args, "replaceAll", false);
        requireTextWithinLimit(OLD_TEXT_PARAM_NAME, oldText);
        requireTextWithinLimit(NEW_TEXT_PARAM_NAME, newText);

        if (!Files.exists(path)) {
            throw new FsToolException("File does not exist: " + path);
        }
        if (!Files.isRegularFile(path)) {
            throw new FsToolException("Path is not a regular file: " + path);
        }
        long size = Files.size(path);
        if (size > FsLimits.MAX_EDIT_FILE_BYTES) {
            throw new FsToolException(
                    "File is too large to edit: " + path
                            + " (" + size + " bytes, max " + FsLimits.MAX_EDIT_FILE_BYTES + ")"
            );
        }
        //TODO: make sure it is a text non executable/binary file
        return new InputParams(path, oldText, newText, replaceAll);
    }

    private static void requireTextWithinLimit(String paramName, String text) {
        if (text.length() > FsLimits.MAX_EDIT_TEXT_CHARS) {
            throw new FsToolException(
                    "Parameter '" + paramName + "' is too long (max "
                            + FsLimits.MAX_EDIT_TEXT_CHARS + " characters)"
            );
        }
    }
    
    private record InputParams (
        Path path,
        String oldText,
        String newText,
        boolean replaceAll
    ) {}
    
    @Override
    String doRun(JsonNode args) throws IOException {
        var inputParams = parseInputOrThrow(args);
        String original = Files.readString(inputParams.path(), StandardCharsets.UTF_8);
        String normalized = FsText.normalizeLineEndings(original);
        String normalizedOld = FsText.normalizeLineEndings(inputParams.oldText());

        String normalizedNew = FsText.normalizeLineEndings(inputParams.newText());

        if (!normalized.contains(normalizedOld)) {
            FsText.Truncated preview = FsText.truncate(normalized, FsLimits.EDIT_PREVIEW_CHARS);
            String previewText = preview.truncated()
                    ? preview.text() + "\n...[preview truncated]"
                    : preview.text();
            throw new FsToolException(
                    "Could not find oldText in file. File preview:\n" + previewText
            );
        }

        String updated;
        int replacements;
        if (inputParams.replaceAll()) {
            replacements = countOccurrences(normalized, normalizedOld);
            updated = normalized.replace(normalizedOld, normalizedNew);
        } else {
            replacements = 1;
            int index = normalized.indexOf(normalizedOld);
            updated = normalized.substring(0, index)
                    + normalizedNew
                    + normalized.substring(index + normalizedOld.length());
        }

        Files.writeString(inputParams.path(), updated, StandardCharsets.UTF_8);
        return "Edited " + inputParams.path() + " (" + replacements + " replacement"
                + (replacements == 1 ? "" : "s") + ")";
    }

    private static int countOccurrences(String haystack, String needle) {
        if (needle.isEmpty()) {
            return 0;
        }
        int count = 0;
        int index = 0;
        while ((index = haystack.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }
}
