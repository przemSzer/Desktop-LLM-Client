package dev.local.ai.core.tools.fs;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoundedLineReaderTest {

    @Test
    void should_read_lf_separated_lines() throws Exception {
        try (BoundedLineReader reader = reader("hello\nworld", 10)) {
            assertThat(reader.readLine())
                    .isEqualTo("hello");
            assertThat(reader.readLine())
                    .isEqualTo("world");
            assertThat(reader.readLine())
                    .isNull();
        }
    }

    @Test
    void should_read_crlf_and_cr_line_endings() throws Exception {
        try (BoundedLineReader reader = reader("a\r\nb\rc", 10)) {
            assertThat(reader.readLine())
                    .isEqualTo("a");
            assertThat(reader.readLine())
                    .isEqualTo("b");
            assertThat(reader.readLine())
                    .isEqualTo("c");
            assertThat(reader.readLine())
                    .isNull();
        }
    }

    @Test
    void should_return_empty_line_for_blank_line() throws Exception {
        try (BoundedLineReader reader = reader("\nhello", 10)) {
            assertThat(reader.readLine())
                    .isEmpty();
            assertThat(reader.readLine())
                    .isEqualTo("hello");
        }
    }

    @Test
    void should_keep_line_when_length_equals_limit() throws Exception {
        try (BoundedLineReader reader = reader("abcd\nnext", 4)) {
            assertThat(reader.readLine())
                    .isEqualTo("abcd");
            assertThat(reader.readLine())
                    .isEqualTo("next");
        }
    }

    @Test
    void should_truncate_line_and_continue_with_next_line() throws Exception {
        try (BoundedLineReader reader = reader("abcdef\nnext", 4)) {
            assertThat(reader.readLine())
                    .isEqualTo("abcd");
            assertThat(reader.readLine())
                    .isEqualTo("next");
        }
    }

    @Test
    void should_truncate_crlf_line_without_losing_following_line() throws Exception {
        try (BoundedLineReader reader = reader("abcdef\r\nnext", 4)) {
            assertThat(reader.readLine())
                    .isEqualTo("abcd");
            assertThat(reader.readLine())
                    .isEqualTo("next");
        }
    }

    @Test
    void should_keep_nul_character_inside_line() throws Exception {
        try (BoundedLineReader reader = reader("a\0b\nnext", 10)) {
            assertThat(reader.readLine())
                    .isEqualTo("a\0b");
            assertThat(reader.readLine())
                    .isEqualTo("next");
        }
    }

    @Test
    void should_discard_nul_character_past_line_limit() throws Exception {
        try (BoundedLineReader reader = reader("abcdx\0ef\nnext", 4)) {
            assertThat(reader.readLine())
                    .isEqualTo("abcd");
            assertThat(reader.readLine())
                    .isEqualTo("next");
        }
    }

    @Test
    void should_keep_nul_character_after_carriage_return() throws Exception {
        try (BoundedLineReader reader = reader("a\r\0b", 10)) {
            assertThat(reader.readLine())
                    .isEqualTo("a");
            assertThat(reader.readLine())
                    .isEqualTo("\0b");
        }
    }

    @Test
    void should_close_underlying_reader() throws Exception {
        StringReader source = new StringReader("hello");
        BoundedLineReader reader = new BoundedLineReader(source, 10);

        reader.close();

        assertThatThrownBy(source::read)
                .isInstanceOf(IOException.class)
                .hasMessageContaining("closed");
    }

    private static BoundedLineReader reader(String content, int maxChars) {
        return new BoundedLineReader(new StringReader(content), maxChars);
    }
}
