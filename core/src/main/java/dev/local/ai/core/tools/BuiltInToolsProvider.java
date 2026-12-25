package dev.local.ai.core.tools;

import dev.local.ai.core.tools.fs.FileSystemTools;
import dev.local.ai.core.tools.local.CommandLineTools;
import dev.local.ai.core.tools.web.WebPageDownloaderTools;

import java.util.ArrayList;
import java.util.List;

public class BuiltInToolsProvider implements IToolProvider {

    private final List<ToolDescriptor> descriptors;

    public BuiltInToolsProvider() {
        List<ToolDescriptor> builtIns = new ArrayList<>();
        builtIns.add(WebPageDownloaderTools.getInstance().toDescriptor());
        builtIns.add(CommandLineTools.getInstance().toDescriptor());
        builtIns.addAll(FileSystemTools.descriptors());
        this.descriptors = List.copyOf(builtIns);
    }

    @Override
    public List<ToolDescriptor> getToolDescriptors() {
        return descriptors;
    }
}
