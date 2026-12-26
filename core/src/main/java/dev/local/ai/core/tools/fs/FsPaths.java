package dev.local.ai.core.tools.fs;

import java.nio.file.Path;

final class FsPaths {

    private FsPaths() {}

    static Path requireAbsolutePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new FsToolException("Missing required 'path' parameter");
        }
        Path path = Path.of(rawPath.trim());
        if (!path.isAbsolute()) {
            throw new FsToolException(
                    "Path must be absolute. Got: " + rawPath.trim()
            );
        }
        return path.normalize();
    }
}
