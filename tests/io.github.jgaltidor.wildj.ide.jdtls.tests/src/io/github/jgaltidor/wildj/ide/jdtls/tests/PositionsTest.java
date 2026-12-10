package io.github.jgaltidor.wildj.ide.jdtls.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.jgaltidor.wildj.ide.jdtls.Lsp.Position;
import io.github.jgaltidor.wildj.ide.jdtls.Positions;

/** Offsets and LSP positions: line ends, UTF-16, and positions past a line's end. */
class PositionsTest {

    @Test
    void everyLineEndStartsALine() {
        Positions p = new Positions("a\nbc\r\nd\re");
        assertEquals(new Position(0, 0), p.position(0));
        assertEquals(new Position(0, 1), p.position(1));
        assertEquals(new Position(1, 0), p.position(2));
        assertEquals(new Position(1, 2), p.position(4));
        assertEquals(new Position(2, 0), p.position(6));
        assertEquals(new Position(3, 0), p.position(8));
        assertEquals(new Position(3, 1), p.position(9));
    }

    @Test
    void offsetsAndPositionsRoundTrip() {
        String text = "class A {\r\n  java.util.List<String> l;\n}\r";
        Positions p = new Positions(text);
        for (int offset = 0; offset <= text.length(); offset++) {
            if (offset > 0 && text.charAt(offset - 1) == '\r' && offset < text.length() && text.charAt(offset) == '\n') {
                continue; // between \r and \n: inside a line end
            }
            Position pos = p.position(offset);
            assertEquals(offset, p.offset(pos.line, pos.character), "offset " + offset);
        }
    }

    @Test
    void charactersAreUtf16CodeUnits() {
        // U+1F431 (a cat) is two UTF-16 code units, as LSP counts by default.
        Positions p = new Positions("// 🐱\nList<T> x;");
        assertEquals(new Position(0, 5), p.position(5));
        assertEquals(new Position(1, 0), p.position(6));
        assertEquals(6, p.offset(1, 0));
    }

    @Test
    void positionsPastALineEndAreItsEnd() {
        Positions p = new Positions("ab\ncd");
        assertEquals(2, p.offset(0, 99));
        assertEquals(1, new Positions("a\r\nb").offset(0, 5));
        assertEquals(5, p.offset(1, 99));
        assertEquals(5, p.offset(7, 0));
        assertEquals(0, p.offset(-1, 3));
        assertThrows(IllegalArgumentException.class, () -> p.position(6));
    }
}
