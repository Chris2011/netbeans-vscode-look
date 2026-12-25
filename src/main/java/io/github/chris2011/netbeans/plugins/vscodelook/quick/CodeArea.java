package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import com.formdev.flatlaf.ui.FlatTextAreaUI;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.SyntaxColors;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.PlainView;
import javax.swing.text.Segment;
import javax.swing.text.Utilities;
import javax.swing.text.View;

/** A text area with syntax colors: they come from another thread, the text can be edited meanwhile. */
public class CodeArea extends JTextArea {

    /** The colors of the plugin's editor themes, by the kinds of {@link SyntaxColors}. */
    private static final int[] DARK = {0xCCCCCC, 0x6A9955, 0xCE9178, 0xB5CEA8, 0x569CD6, 0x4EC9B0, 0xDCDCAA, 0x9CDCFE};
    private static final int[] LIGHT = {0x3B3B3B, 0x008000, 0xA31515, 0x098658, 0x0000FF, 0x267F99, 0x795E26, 0x001080};
    /** Larger texts and longer lines stay in one color: too slow. */
    private static final int MAX_TEXT = 2_000_000;
    private static final int MAX_LINE = 20_000;
    private static final ExecutorService PARSER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "syntax colors");
        t.setDaemon(true);
        return t;
    });

    /** The kind of every character. Edits shift it at once; the next parse replaces it. */
    private byte[] kinds = new byte[0];
    private final Color[] colors = new Color[SyntaxColors.KINDS];
    private String fileName = "";
    private int edits;
    private final Timer parse = new Timer(120, e -> parse());

    public CodeArea() {
        parse.setRepeats(false);
        setTabSize(4);
    }

    @Override
    public void updateUI() {
        setUI(new FlatTextAreaUI() {
            @Override
            public View create(Element e) { // right-to-left text needs Swing's own view
                return Boolean.TRUE.equals(e.getDocument().getProperty("i18n")) ? super.create(e) : new ColoredView(e);
            }
        });
    }

    void open(String name, String text, boolean dark) {
        fileName = name;
        for (int i = 0; i < colors.length; i++) {
            colors[i] = new Color((dark ? DARK : LIGHT)[i]);
        }
        setBackground(new Color(dark ? 0x1F1F1F : 0xFFFFFF));
        setForeground(colors[SyntaxColors.TEXT]);
        setCaretColor(getForeground());
        setSelectionColor(new Color(dark ? 0x264F78 : 0xADD6FF));
        setText(text);
        setCaretPosition(0);
        kinds = new byte[getDocument().getLength()];
        getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                int at = e.getOffset();
                byte[] next = new byte[kinds.length + e.getLength()];
                System.arraycopy(kinds, 0, next, 0, at);
                java.util.Arrays.fill(next, at, at + e.getLength(), at > 0 ? kinds[at - 1] : SyntaxColors.TEXT);
                System.arraycopy(kinds, at, next, at + e.getLength(), kinds.length - at);
                edited(next);
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                int at = e.getOffset();
                byte[] next = new byte[kinds.length - e.getLength()];
                System.arraycopy(kinds, 0, next, 0, at);
                System.arraycopy(kinds, at + e.getLength(), next, at, next.length - at);
                edited(next);
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        parse();
    }

    private void edited(byte[] next) {
        kinds = next;
        edits++;
        parse.restart();
    }

    private void parse() {
        if (getDocument().getLength() > MAX_TEXT) {
            return;
        }
        String text = getText();
        int at = edits;
        PARSER.execute(() -> {
            byte[] found = SyntaxColors.of(text, fileName);
            SwingUtilities.invokeLater(() -> {
                if (found != null && at == edits) { // else the next parse is on its way
                    kinds = found;
                    repaint();
                }
            });
        });
    }

    /** The kind of the character at {@code offset}. */
    byte kindAt(int offset) {
        return kinds[offset];
    }

    private final class ColoredView extends PlainView {

        ColoredView(Element e) {
            super(e);
        }

        @Override
        protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
            if (p1 - p0 > MAX_LINE) {
                return super.drawUnselectedText(g, x, y, p0, p1);
            }
            Segment s = new Segment();
            for (int from = p0; from < p1;) {
                byte kind = from < kinds.length ? kinds[from] : SyntaxColors.TEXT;
                int to = from + 1;
                while (to < p1 && (to < kinds.length ? kinds[to] : SyntaxColors.TEXT) == kind) {
                    to++;
                }
                getDocument().getText(from, to - from, s);
                g.setColor(isEnabled() ? colors[kind] : getDisabledTextColor());
                x = Utilities.drawTabbedText(s, x, y, g, this, from);
                from = to;
            }
            return x;
        }

        /** The selection keeps the colors, as in VS Code. */
        @Override
        protected float drawSelectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
            return drawUnselectedText(g, x, y, p0, p1);
        }
    }
}
