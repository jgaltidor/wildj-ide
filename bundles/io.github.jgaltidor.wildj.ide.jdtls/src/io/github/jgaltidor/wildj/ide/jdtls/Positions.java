package io.github.jgaltidor.wildj.ide.jdtls;

import java.util.ArrayList;
import java.util.List;

import io.github.jgaltidor.wildj.ide.jdtls.Lsp.Position;

/**
 * Offsets in a text and LSP positions (zero-based line and character) in
 * it, both counted in UTF-16 code units, as Java strings and LSP's default
 * position encoding count them. A line ends with {@code \n}, {@code \r\n} or
 * {@code \r}, as in LSP.
 */
public final class Positions {

    private final int[] lineStarts;
    private final int[] lineEnds;
    private final int length;

    /** The positions of {@code text}. */
    public Positions(String text) {
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n') {
                ends.add(i);
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                starts.add(i + 1);
            }
        }
        ends.add(text.length());
        lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
        lineEnds = ends.stream().mapToInt(Integer::intValue).toArray();
        length = text.length();
    }

    /** The position of {@code offset} (0 to the text's length). */
    public Position position(int offset) {
        if (offset < 0 || offset > length) {
            throw new IllegalArgumentException("offset " + offset + " outside 0.." + length);
        }
        int lo = 0;
        int hi = lineStarts.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= offset) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return new Position(lo, offset - lineStarts[lo]);
    }

    /**
     * The offset of {@code line} and {@code character}; past a line's end
     * (before its line terminator), or past the last line, the end of the
     * line or of the text, as LSP says a position past the end of a line
     * means.
     */
    public int offset(int line, int character) {
        if (line < 0) {
            return 0;
        }
        if (line >= lineStarts.length) {
            return length;
        }
        int start = lineStarts[line];
        return Math.min(start + Math.max(character, 0), lineEnds[line]);
    }
}
