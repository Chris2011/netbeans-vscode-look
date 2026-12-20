package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.netbeans.api.lexer.Token;
import org.netbeans.api.lexer.TokenHierarchy;
import org.netbeans.api.lexer.TokenSequence;

/**
 * The lines of a document with their colors, as the outline draws them; never changed.
 */
final class OutlineText {

    private static final Logger LOG = Logger.getLogger(OutlineText.class.getName());
    /** Longer lines and documents end here. */
    static final int COLUMNS = 160;
    static final int MAX_LINES = 30_000;

    static final OutlineText EMPTY = new OutlineText(new String[0], new int[0][]);

    /** Tabs are spaces. */
    final String[] lines;
    /** Color (RGB) of each character of a line; null: all in the text color. */
    final int[][] colors;

    OutlineText(String[] lines, int[][] colors) {
        this.lines = lines;
        this.colors = colors;
    }

    /** A document at one time, with a color (RGB) for each character; they are made exact later. */
    static final class Source {
        String all = "";
        /** null: one color. */
        int[] colors;
    }

    /**
     * Reads {@code doc} with the colors of its lexer in a read lock; {@code text} is the color without one of its own. Not
     * on the EDT.
     */
    static Source read(Document doc, Color text, boolean colored) {
        Source out = new Source();
        doc.render(() -> {
            try {
                out.all = doc.getText(0, doc.getLength());
                out.colors = colored ? colors(doc, out.all.length(), text) : null;
            } catch (BadLocationException ex) {
                LOG.log(Level.FINE, null, ex);
            }
        });
        return out;
    }

    /** What is the same at the start and at the end of both texts keeps its exact colors while one types. */
    static void keep(Source before, Source now) {
        if (before.colors == null || now.colors == null) {
            return;
        }
        int a = before.all.length();
        int b = now.all.length();
        int start = 0;
        while (start < Math.min(a, b) && before.all.charAt(start) == now.all.charAt(start)) {
            start++;
        }
        int end = 0;
        while (end < Math.min(a, b) - start && before.all.charAt(a - 1 - end) == now.all.charAt(b - 1 - end)) {
            end++;
        }
        System.arraycopy(before.colors, 0, now.colors, 0, start);
        System.arraycopy(before.colors, a - end, now.colors, b - end, end);
    }

    static OutlineText split(String all, int[] colors, int tab) {
        List<String> lines = new ArrayList<>();
        List<int[]> lineColors = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int[] row = new int[COLUMNS];
        for (int i = 0; i <= all.length() && lines.size() < MAX_LINES; i++) {
            char c = i == all.length() ? '\n' : all.charAt(i);
            if (c == '\n') {
                lines.add(line.toString());
                lineColors.add(colors == null ? null : Arrays.copyOf(row, line.length()));
                line.setLength(0);
                continue;
            }
            for (int n = c == '\t' ? tab - line.length() % tab : 1; n > 0 && line.length() < COLUMNS; n--) {
                if (colors != null) {
                    row[line.length()] = colors[i];
                }
                line.append(c == '\t' ? ' ' : c);
            }
        }
        return new OutlineText(lines.toArray(new String[0]), lineColors.toArray(new int[0][]));
    }

    /** The syntax color of every character, from the lexer and the colors of the editor. In a read lock. */
    private static int[] colors(Document doc, int length, Color text) {
        int[] out = new int[length];
        Arrays.fill(out, text.getRGB());
        try {
            TokenHierarchy<?> h = TokenHierarchy.get(doc);
            TokenSequence<?> ts = h == null ? null : h.tokenSequence();
            if (ts != null) {
                paint(ts, out, new HashMap<>());
            }
        } catch (RuntimeException | LinkageError ex) { // a lexer that fails: the text in one color
            LOG.log(Level.FINE, "No syntax colors", ex);
        }
        return out;
    }

    private static void paint(TokenSequence<?> ts, int[] out, Map<String, Color> known) {
        String mime = ts.languagePath().mimePath();
        FontColorSettings fcs = MimeLookup.getLookup(mime).lookup(FontColorSettings.class);
        ts.moveStart();
        while (ts.moveNext()) {
            Token<?> t = ts.token();
            Color c = fcs == null ? null : color(t, fcs, mime, known);
            if (c != null) {
                int from = Math.max(0, ts.offset());
                Arrays.fill(out, Math.min(from, out.length), Math.min(from + t.length(), out.length), c.getRGB());
            }
            TokenSequence<?> inner = ts.embedded();
            if (inner != null) {
                paint(inner, out, known);
            }
        }
    }

    private static Color color(Token<?> t, FontColorSettings fcs, String mime, Map<String, Color> known) {
        Object scopes = t.getProperty("categories"); // TextMate: scopes, the most special last
        if (scopes instanceof List) {
            List<?> list = (List<?>) scopes;
            for (int i = list.size() - 1; i >= 0; i--) {
                Color c = color(String.valueOf(list.get(i)), fcs, mime, known);
                if (c != null) {
                    return c;
                }
            }
        }
        Color c = color(t.id().name(), fcs, mime, known);
        return c != null || t.id().primaryCategory() == null ? c : color(t.id().primaryCategory(), fcs, mime, known);
    }

    private static Color color(String name, FontColorSettings fcs, String mime, Map<String, Color> known) {
        return known.computeIfAbsent(mime + "|" + name, k -> {
            AttributeSet a = fcs.getTokenFontColors(name);
            Object c = a == null ? null : a.getAttribute(StyleConstants.Foreground);
            return c instanceof Color ? (Color) c : NONE;
        }) == NONE ? null : known.get(mime + "|" + name);
    }

    private static final Color NONE = new Color(0, 0, 0, 0);
}
