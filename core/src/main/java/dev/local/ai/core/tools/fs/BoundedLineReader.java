package dev.local.ai.core.tools.fs;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.Reader;

final class BoundedLineReader implements Closeable {

    private static final int NO_PUSHBACK = Integer.MIN_VALUE;

    private final Reader reader;
    private final int maxChars;
    private int pushback = NO_PUSHBACK;

    BoundedLineReader(Reader reader, int maxChars) {
        this.reader = reader instanceof BufferedReader buffered ? buffered : new BufferedReader(reader);
        this.maxChars = maxChars;
    }

    String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        boolean sawCharacter = false;
        while (true) {
            int character = readChar();
            if (character < 0) {
                return sawCharacter ? line.toString() : null;
            }
            sawCharacter = true;
            if (character == '\n') {
                return line.toString();
            }
            if (character == '\r') {
                skipOptionalLineFeed();
                return line.toString();
            }
            if (line.length() < maxChars) {
                line.append((char) character);
            } else {
                discardRestOfLine();
                return line.toString();
            }
        }
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }

    private void discardRestOfLine() throws IOException {
        while (true) {
            int character = readChar();
            if (character < 0 || character == '\n') {
                return;
            }
            if (character == '\r') {
                skipOptionalLineFeed();
                return;
            }
        }
    }

    private void skipOptionalLineFeed() throws IOException {
        int next = readChar();
        if (next != '\n' && next >= 0) {
            pushback = next;
        }
    }

    private int readChar() throws IOException {
        if (pushback != NO_PUSHBACK) {
            int character = pushback;
            pushback = NO_PUSHBACK;
            return character;
        }
        return reader.read();
    }
}
