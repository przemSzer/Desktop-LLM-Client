package dev.local.ai.core.tools.fs;

import dev.local.ai.core.tools.ToolDescriptor;

import java.util.List;

/**
 * Built-in filesystem tool descriptors for catalog registration.
 */
public final class FileSystemTools {

    private FileSystemTools() {}

    public static List<ToolDescriptor> descriptors() {
        return List.of(
                ReadFileTool.getInstance().toDescriptor(),
                WriteFileTool.getInstance().toDescriptor(),
                EditFileTool.getInstance().toDescriptor(),
                ListDirectoryTool.getInstance().toDescriptor(),
                SearchFilesTool.getInstance().toDescriptor(),
                GrepFilesTool.getInstance().toDescriptor()
        );
    }
}
