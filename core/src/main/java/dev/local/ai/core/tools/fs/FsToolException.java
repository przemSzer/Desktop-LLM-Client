package dev.local.ai.core.tools.fs;

final class FsToolException extends RuntimeException {

    FsToolException(String message) {
        super(message);
    }

    FsToolException(String message, Throwable cause) {
        super(message, cause);
    }
}
