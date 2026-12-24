package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import org.openide.util.RequestProcessor;
import org.openide.util.WeakListeners;

/**
 * Sticky scroll of an editor, like VS Code's (SPEC.md 2zf): the first lines of the blocks the top of the view is in (class,
 * method, if, tag, ...) stay there, painted by the editor itself, with their line number at the right; the end of a block
 * pushes its line out. A click goes to that line. By indentation, so it is the same in every language ({@link BlockLines}).
 * Option "Sticky Scroll in Editors".
 */
public final class EditorSticky extends JComponent {

    public static final String KEY = "editor.stickyScroll";
    /** As many as VS Code. */
    static final int MAX = 5;
    private static final RequestProcessor RP = new RequestProcessor(EditorSticky.class.getName());

    private final JTextComponent editor;
    private Document document;
    private JViewport viewport;
    private int scrollMode;
    private BlockLines blocks = BlockLines.EMPTY;
    private final RequestProcessor.Task read = RP.create(this::read);

    /** Shown lines, the outermost first, with their top (in this component) and height. */
    private final List<Integer> lines = new ArrayList<>();
    private final List<Integer> heights = new ArrayList<>();
    private int[] tops = new int[0];
    /** Height of the lines; the shadow is below it. */
    private int rows;

    private final ChangeListener scrolled = e -> update();
    private final PreferenceChangeListener option = e -> {
        if (KEY.equals(e.getKey())) {
            SwingUtilities.invokeLater(this::follow);
        }
    };
    private final DocumentListener edits = new DocumentListener() {
        @Override
        public void insertUpdate(DocumentEvent e) {
            read.schedule(150);
        }

        @Override
        public void removeUpdate(DocumentEvent e) {
            read.schedule(150);
        }

        @Override
        public void changedUpdate(DocumentEvent e) {
        }
    };

    private EditorSticky(JTextComponent editor) {
        this.editor = editor;
        setName("editorSticky");
        setVisible(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    goTo(e.getY());
                }
                e.consume();
            }
        });
    }

    /** For an editor that is being made. */
    public static void attach(JTextComponent editor) {
        EditorSticky s = new EditorSticky(editor);
        editor.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & (HierarchyEvent.PARENT_CHANGED | HierarchyEvent.SHOWING_CHANGED)) != 0) {
                s.follow();
            }
        });
        editor.addPropertyChangeListener("document", e -> s.follow());
        editor.addCaretListener(e -> SwingUtilities.invokeLater(s::uncoverCaret));
        Settings.prefs().addPreferenceChangeListener(WeakListeners.create(PreferenceChangeListener.class, s.option, Settings.prefs()));
    }

    private static boolean enabled() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    /** The document and the scroll pane the editor has now; nothing while it is not shown or the option is off. */
    private void follow() {
        boolean on = enabled() && editor.isShowing();
        Document doc = on ? editor.getDocument() : null;
        JViewport port = on ? (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, editor) : null;
        if (port != viewport) {
            hideIt();
            if (viewport != null) {
                viewport.removeChangeListener(scrolled);
            }
            viewport = port;
            if (port != null) {
                scrollMode = port.getScrollMode();
                port.addChangeListener(scrolled);
            }
        }
        if (doc != document) {
            if (document != null) {
                document.removeDocumentListener(edits);
            }
            document = doc;
            blocks = BlockLines.EMPTY;
            if (doc != null) {
                doc.addDocumentListener(edits);
                read.schedule(0);
            }
        }
        update();
    }

    private void read() {
        Document doc = document;
        if (doc == null) {
            return;
        }
        String[] text = {""};
        doc.render(() -> {
            try {
                text[0] = doc.getText(0, doc.getLength());
            } catch (BadLocationException ex) {
                // is read again after the change
            }
        });
        BlockLines now = new BlockLines(text[0]);
        SwingUtilities.invokeLater(() -> {
            if (doc == document) {
                blocks = now;
                update();
            }
        });
    }

    /** What is seen of the editor, in its coordinates. */
    private Rectangle view() {
        return SwingUtilities.convertRectangle(viewport, new Rectangle(viewport.getSize()), editor);
    }

    /** The row of the first character of a line; null: not laid out yet. */
    private Rectangle row(int line) throws BadLocationException {
        Element root = document.getDefaultRootElement();
        Rectangle2D r = editor.modelToView2D(root.getElement(Math.min(line, root.getElementCount() - 1)).getStartOffset());
        return r == null ? null : r.getBounds();
    }

    private void update() {
        lines.clear();
        heights.clear();
        rows = 0;
        if (viewport != null && document != null && viewport.getHeight() > 0) {
            Rectangle view = view();
            document.render(() -> {
                try {
                    find(view);
                } catch (BadLocationException ex) { // the text changed just now
                    rows = 0;
                }
            });
            if (rows > 0) {
                if (getParent() != editor) {
                    editor.add(this); // an editor drops its children when it gets another kit or look
                }
                if (!isVisible()) {
                    viewport.setScrollMode(JViewport.SIMPLE_SCROLL_MODE); // blitting would move the painted lines along
                }
                setBounds(view.x, view.y, view.width, rows + shadow());
                setVisible(true);
                repaint();
                return;
            }
        }
        hideIt();
    }

    private void find(Rectangle view) throws BadLocationException {
        Element root = document.getDefaultRootElement();
        int stack = 0;
        while (lines.size() < MAX) {
            int probe = view.y + stack;
            List<Integer> heads = blocks.heads(root.getElementIndex(editor.viewToModel2D(new Point(0, probe))));
            if (heads.size() <= lines.size()) {
                break;
            }
            int head = heads.get(lines.size());
            Rectangle r = row(head);
            if (r == null || r.y >= probe || stack + r.height > view.height / 2) {
                break; // still in view itself, or no room for code
            }
            lines.add(head);
            heights.add(r.height);
            stack += r.height;
        }
        // the end of its block pushes a line up; an inner one slides behind the outer one, which stays
        tops = new int[lines.size()];
        for (int i = 0, y = 0; i < tops.length; i++) {
            Rectangle end = row(blocks.end(lines.get(i)));
            tops[i] = end == null ? y : Math.min(y, end.y + end.height - view.y - heights.get(i));
            rows = Math.max(rows, tops[i] + heights.get(i));
            y += heights.get(i);
        }
    }

    private void hideIt() {
        if (isVisible()) {
            setVisible(false);
            if (viewport != null) {
                viewport.setScrollMode(scrollMode);
            }
        }
    }

    private static int shadow() {
        return 4;
    }

    /** The cursor moved up to a line below these: scrolled into the open. */
    private void uncoverCaret() {
        if (!isVisible() || viewport == null || editor.getCaret() == null) {
            return;
        }
        try {
            Rectangle2D caret = editor.modelToView2D(editor.getCaretPosition());
            int covered = caret == null ? 0 : getY() + rows - caret.getBounds().y;
            if (covered > 0 && caret.getMaxY() > getY()) { // else it is out of view: not here
                scrollBy(-covered);
            }
        } catch (BadLocationException ex) {
            // the text changed just now
        }
    }

    private void scrollBy(int y) {
        Point p = viewport.getViewPosition();
        viewport.setViewPosition(new Point(p.x, Math.max(0, p.y + y)));
    }

    /** The cursor goes to the first line of the block, which is shown where it stays now. */
    private void goTo(int y) {
        for (int i = 0; i < lines.size(); i++) { // the outer ones lie on top
            if (y >= tops[i] && y < tops[i] + heights.get(i)) {
                try {
                    Element line = document.getDefaultRootElement().getElement(lines.get(i));
                    Rectangle r = row(lines.get(i));
                    String text = document.getText(line.getStartOffset(), line.getEndOffset() - line.getStartOffset());
                    int top = Math.max(0, tops[i]);
                    editor.requestFocusInWindow();
                    editor.setCaretPosition(line.getStartOffset() + text.length() - text.stripLeading().length());
                    if (r != null) {
                        scrollBy(r.y - top - view().y);
                    }
                } catch (BadLocationException ex) {
                    // the text changed just now
                }
                return;
            }
        }
    }

    @Override
    public boolean contains(int x, int y) {
        return x >= 0 && x < getWidth() && y >= 0 && y < rows; // the shadow lets the clicks through
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Document doc = document;
        if (doc != null) {
            doc.render(() -> {
                try {
                    for (int i = lines.size() - 1; i >= 0; i--) { // the outer ones last, on top of one sliding behind them
                        paintLine(g, i);
                    }
                } catch (BadLocationException ex) {
                    // the text changed just now
                }
            });
        }
        // the shadow below, as VS Code's
        g.setPaint(new GradientPaint(0, rows, new Color(0, 0, 0, Colors.isDark() ? 90 : 40), 0, rows + shadow(), new Color(0, 0, 0, 0)));
        g.fillRect(0, rows, getWidth(), shadow());
        g.dispose();
    }

    private void paintLine(Graphics2D g, int i) throws BadLocationException {
        Rectangle r = row(lines.get(i));
        if (r == null) {
            return;
        }
        Graphics2D line = (Graphics2D) g.create(0, tops[i], getWidth(), heights.get(i));
        if (line.getClipBounds().isEmpty()) { // only the shadow or another line is painted; the editor fails then
            line.dispose();
            return;
        }
        line.setColor(editor.getBackground());
        line.fillRect(0, 0, getWidth(), heights.get(i));
        Graphics2D text = (Graphics2D) line.create();
        text.translate(-getX(), -r.y);
        Insets in = editor.getInsets();
        editor.getUI().getRootView(editor).paint(text,
                new Rectangle(in.left, in.top, editor.getWidth() - in.left - in.right, editor.getHeight() - in.top - in.bottom));
        text.dispose();
        // the numbers at the left are those of the lines below
        String number = String.valueOf(lines.get(i) + 1);
        line.setFont(editor.getFont());
        FontMetrics fm = line.getFontMetrics();
        int x = getWidth() - fm.stringWidth(number) - 8;
        line.setColor(editor.getBackground());
        line.fillRect(x - 8, 0, getWidth() - x + 8, heights.get(i));
        line.setColor(Colors.mix(editor.getForeground(), editor.getBackground(), 0.5));
        line.drawString(number, x, (heights.get(i) - fm.getHeight()) / 2 + fm.getAscent());
        line.dispose();
    }

    /** The shown lines, the outermost first (tests, E2E). */
    public static List<String> shown(JTextComponent editor) {
        List<String> out = new ArrayList<>();
        for (java.awt.Component c : editor.getComponents()) {
            if (c instanceof EditorSticky && c.isVisible()) {
                EditorSticky s = (EditorSticky) c;
                for (int line : s.lines) {
                    Element e = s.document.getDefaultRootElement().getElement(line);
                    try {
                        out.add(s.document.getText(e.getStartOffset(), e.getEndOffset() - e.getStartOffset()).strip());
                    } catch (BadLocationException ex) {
                        out.add("?");
                    }
                }
            }
        }
        return out;
    }
}
