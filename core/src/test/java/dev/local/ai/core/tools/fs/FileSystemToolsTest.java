package dev.local.ai.core.tools.fs;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FileSystemToolsTest {

    @Test
    void should_expose_six_filesystem_tool_descriptors() {
        assertThat(FileSystemTools.descriptors())
                .extracting(d -> d.id())
                .containsExactly(
                        "readFile",
                        "writeFile",
                        "editFile",
                        "listDirectory",
                        "searchFiles",
                        "grepFiles"
                );
    }
}
