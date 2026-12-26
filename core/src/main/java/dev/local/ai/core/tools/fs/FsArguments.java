package dev.local.ai.core.tools.fs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;

final class FsArguments {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private FsArguments() {}

    static JsonNode parse(ToolExecutionRequest request) {
        String raw = request.arguments();
        if (raw == null || raw.isBlank()) {
            return MAPPER.createObjectNode();
        }
        try {
            return MAPPER.readTree(raw);
        } catch (Exception e) {
            throw new FsToolException("Invalid tool arguments JSON: " + e.getMessage(), e);
        }
    }

    static String requiredText(JsonNode args, String name) {
        JsonNode node = args.get(name);
        if (node == null || node.isNull()) {
            throw new FsToolException("Missing required '" + name + "' parameter");
        }
        String value = node.asText();
        if (value == null || value.isBlank()) {
            throw new FsToolException("Missing required '" + name + "' parameter");
        }
        return value;
    }

    static String optionalText(JsonNode args, String name) {
        JsonNode node = args.get(name);
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText();
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    static boolean optionalBoolean(JsonNode args, String name, boolean defaultValue) {
        JsonNode node = args.get(name);
        if (node == null || node.isNull()) {
            return defaultValue;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        String text = node.asText();
        if (text == null || text.isBlank()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(text);
    }

    static int optionalInt(JsonNode args, String name, int defaultValue) {
        JsonNode node = args.get(name);
        if (node == null || node.isNull()) {
            return defaultValue;
        }
        if (node.isIntegralNumber()) {
            return node.intValue();
        }
        String text = node.asText();
        if (text == null || text.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException _) {
            throw new FsToolException("Parameter '" + name + "' must be an integer");
        }
    }
}
