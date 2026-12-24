package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.settings.FontColorNames;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.netbeans.spi.editor.SideBarFactory;
import org.openide.util.RequestProcessor;

/**
 * The whole file small at the right of an editor, in the colors of the editor ({@link TextColors}), like VS Code's
 * minimap: the part that is seen is marked, a click or drag scrolls there. Next to the mouse a box shows that part of the
 * file as the editor does. Switched with View › Appearance › Editor Outline and the options.
 */
public final class EditorOutline extends JComponent {

    public static final String SHOWN = "outline.shown";
    public static final String PREVIEW = "outline.preview";
    public static final String COLORED = "outline.colored";
    public static final String WIDTH_KEY = "outline.width";

    private static final RequestProcessor RP = new RequestProcessor(EditorOutline.class.getName(), 2);
    /** Height of a line. */
    private static final int LINE = 2;
    /** Size of the preview: pixels and lines. */
    private static final int PREVIEW_WIDTH = 620;
    private static final int PREVIEW_LINES = 15;

    /** Registered for all editors in the layer. */
    public static final class Factory implements SideBarFactory {
        @Override
        public JComponent createSideBar(JTextComponent editor) {
            io.github.chris2011.netbeans.plugins.vscodelook.focus.EditorSticky.attach(editor); // for the same editors
            return new EditorOutline(editor);
        }
    }

    private final JTextComponent editor;
    private Document document;
    private volatile OutlineText text = OutlineText.EMPTY;
    private BufferedImage picture;
    private final RequestProcessor.Task read = RP.create(this::read);
    /** Text and colors of {@link #text}; on the EDT. */
    private OutlineText.Source source;
    /** Counts changes of the text and the theme: what was read before one is dropped. */
    private final AtomicInteger version = new AtomicInteger();
    /** {@link #version} of {@link #source}. */
    private int sourceVersion = -1;
    /** The colors there are belong to another document or theme. */
    private boolean fresh = true;
    /** Asks the editor for its colors part by part, so nothing waits for it; the next part begins at this height. */
    private int partY;
    private boolean partsChanged;
    private final Timer parts = new Timer(10, e -> nextParts());
    /** Colors come late, too: names are colored by their meaning when the IDE has understood the file. */
    private final Timer watch = new Timer(1000, e -> watchSeen());
    private Preview preview;
    /** The mouse over the outline, -1: elsewhere. */
    private int mouseY = -1;
    private boolean dragging;

    private final DocumentListener edits = new DocumentListener() {
        @Override
        public void insertUpdate(DocumentEvent e) {
            version.incrementAndGet();
            readLater();
        }

        @Override
        public void removeUpdate(DocumentEvent e) {
            version.incrementAndGet();
            readLater();
        }

        @Override
        public void changedUpdate(DocumentEvent e) {
        }
    };
    private final ChangeListener scrolled = e -> repaint();
    private JViewport viewport;
    private final PropertyChangeListener editorChanges = e -> {
        if ("document".equals(e.getPropertyName())) {
            follow();
        }
    };
    private final PreferenceChangeListener options = e -> {
        if (e.getKey() != null && e.getKey().startsWith("outline.")) {
            SwingUtilities.invokeLater(this::optionsChanged);
        }
    };

    EditorOutline(JTextComponent editor) {
        this.editor = editor;
        setCursor(Cursor.getDefaultCursor());
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    dragging = true;
                    scrollTo(e.getY());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragging) {
                    hidePreview();
                    scrollTo(e.getY());
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragging = false;
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                mouseY = e.getY();
                showPreview();
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                mouseY = -1;
                hidePreview();
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (viewport != null && viewport.getParent() != null) {
                    viewport.getParent().dispatchEvent(SwingUtilities.convertMouseEvent(EditorOutline.this, e, viewport.getParent()));
                    showPreview();
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    follow();
                    watch.start();
                } else {
                    hidePreview();
                    parts.stop();
                    watch.stop();
                }
            }
        });
        setVisible(isOn(SHOWN));
        LookRefresh.with(this, this::readAgain); // another theme
    }

    static boolean isOn(String option) {
        return Settings.prefs().getBoolean(option, true);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(Math.max(40, Settings.prefs().getInt(WIDTH_KEY, 90)), 1);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        Settings.prefs().addPreferenceChangeListener(options);
        editor.addPropertyChangeListener(editorChanges);
        viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, editor);
        if (viewport != null) {
            viewport.addChangeListener(scrolled);
        }
    }

    @Override
    public void removeNotify() {
        hidePreview();
        read.cancel();
        parts.stop();
        watch.stop();
        try {
            Settings.prefs().removePreferenceChangeListener(options);
        } catch (IllegalArgumentException ex) {
            // was not listening
        }
        editor.removePropertyChangeListener(editorChanges);
        if (viewport != null) {
            viewport.removeChangeListener(scrolled);
            viewport = null;
        }
        if (document != null) {
            document.removeDocumentListener(edits);
            document = null;
        }
        super.removeNotify();
    }

    private void optionsChanged() {
        setVisible(isOn(SHOWN));
        if (!isOn(PREVIEW)) {
            hidePreview();
        }
        revalidate();
        if (getParent() != null) {
            getParent().revalidate();
        }
        readAgain();
    }

    /** All colors are others now. */
    private void readAgain() {
        fresh = true;
        version.incrementAndGet();
        if (isShowing()) {
            read.schedule(0);
        }
    }

    /** The document of the editor, read again. */
    private void follow() {
        Document now = editor.getDocument();
        if (now != document) {
            if (document != null) {
                document.removeDocumentListener(edits);
            }
            document = now;
            now.addDocumentListener(edits);
            fresh = true;
            version.incrementAndGet();
        }
        read.schedule(50);
    }

    private void readLater() {
        if (isShowing()) {
            read.schedule(300); // a pause in typing
        }
    }

    private void read() {
        Document doc = document;
        if (doc == null) {
            return;
        }
        int v = version.get();
        OutlineText.Source now = OutlineText.read(doc, editor.getForeground(), isOn(COLORED));
        SwingUtilities.invokeLater(() -> {
            if (v != version.get() || doc != document) {
                return; // is read again
            }
            if (source != null && !fresh) {
                OutlineText.keep(source, now);
            }
            fresh = false;
            source = now;
            sourceVersion = v;
            Rectangle seen = viewport == null ? new Rectangle() : viewport.getViewRect();
            ask(seen.y, seen.height);
            publish();
            askAll();
        });
    }

    private void askAll() {
        partY = 0;
        partsChanged = false;
        parts.start();
    }

    private void nextParts() {
        if (source == null || sourceVersion != version.get() || !isShowing()) {
            parts.stop();
            return;
        }
        int part = 10 * editor.getFontMetrics(editor.getFont()).getHeight();
        long until = System.nanoTime() + 8_000_000;
        do {
            partsChanged |= ask(partY, part);
            partY += part;
        } while (partY < editor.getHeight() && System.nanoTime() < until);
        if (partY >= editor.getHeight()) {
            parts.stop();
            if (partsChanged) {
                publish();
            }
        }
    }

    private void watchSeen() {
        if (source != null && sourceVersion == version.get() && !parts.isRunning() && viewport != null
                && ask(viewport.getViewRect().y, viewport.getViewRect().height)) {
            publish();
            askAll();
        }
    }

    /** The colors the editor paints its text with between two heights; true: there were others. On the EDT. */
    private boolean ask(int y, int height) {
        Graphics real = source.colors == null ? null : editor.getGraphics();
        if (real == null) {
            return false;
        }
        boolean[] changed = {false};
        List<TextColors.Run> runs = new ArrayList<>();
        document.render(() -> {
            if (sourceVersion != version.get()) {
                return;
            }
            try {
                paintEditor(new TextColors((Graphics2D) real, new Rectangle(0, y, editor.getWidth(), height), runs));
            } catch (RuntimeException ex) { // e.g. a TextMate grammar of NetBeans with a pattern its regex library refuses
                java.util.logging.Logger.getLogger(EditorOutline.class.getName()).log(java.util.logging.Level.FINE, "No colors of the editor", ex);
                runs.clear();
            }
            for (TextColors.Run r : runs) {
                int from = editor.viewToModel2D(new Point2D.Double(r.from + 0.5, r.y));
                int to = Math.min(source.colors.length, editor.viewToModel2D(new Point2D.Double(r.to - 0.5, r.y)));
                int end = source.all.indexOf('\n', Math.max(0, from));
                if (from < 0 || end >= 0 && end < to) { // a closed fold: the text in it has its own colors
                    continue;
                }
                for (int i = from; i < to; i++) {
                    changed[0] |= source.colors[i] != r.rgb && source.all.charAt(i) > ' ';
                    source.colors[i] = r.rgb;
                }
            }
        });
        real.dispose();
        return changed[0];
    }

    /** Only the text, without caret and selection handling of the component. In a read lock, on the EDT. */
    private void paintEditor(Graphics2D g) {
        Insets i = editor.getInsets();
        editor.getUI().getRootView(editor).paint(g,
                new Rectangle(i.left, i.top, editor.getWidth() - i.left - i.right, editor.getHeight() - i.top - i.bottom));
    }

    /** Shows {@link #source}. */
    private void publish() {
        String all = source.all;
        int[] colors = source.colors == null ? null : source.colors.clone();
        int v = sourceVersion;
        Object tab = document.getProperty("tabSize");
        RP.post(() -> {
            OutlineText now = OutlineText.split(all, colors, tab instanceof Integer && (Integer) tab > 0 ? (Integer) tab : 8);
            BufferedImage img = picture(now, Math.max(40, Settings.prefs().getInt(WIDTH_KEY, 90)));
            SwingUtilities.invokeLater(() -> {
                if (v == sourceVersion) {
                    text = now;
                    picture = img;
                    repaint();
                }
            });
        });
    }

    /** All lines, {@link #LINE} pixels each: drawn once for each text, scrolling only moves it. */
    private BufferedImage picture(OutlineText t, int width) {
        BufferedImage img = new BufferedImage(width, Math.max(1, t.lines.length * LINE), BufferedImage.TYPE_INT_ARGB);
        int plain = editor.getForeground().getRGB();
        for (int i = 0; i < t.lines.length; i++) {
            String line = t.lines[i];
            for (int x = 0; x < Math.min(line.length(), width - 6); x++) {
                if (line.charAt(x) != ' ') {
                    int rgb = t.colors[i] == null ? plain : t.colors[i][x];
                    img.setRGB(x + 4, i * LINE, rgb | 0xFF000000);
                }
            }
        }
        return img;
    }

    // ---- what is where --------------------------------------------------------------------------------

    private int lines() {
        return text.lines.length;
    }

    /** First and last line seen in the editor. */
    private int[] seen() {
        if (viewport == null || document == null) {
            return new int[] {0, 0};
        }
        Rectangle r = viewport.getViewRect();
        Element root = document.getDefaultRootElement();
        return new int[] {root.getElementIndex(editor.viewToModel2D(new Point(0, r.y))),
            root.getElementIndex(editor.viewToModel2D(new Point(0, r.y + r.height - 1)))};
    }

    /** Pixels of the picture above the outline: a file longer than the outline moves with the editor. */
    private int offset(int[] seen) {
        int all = lines() * LINE;
        int more = all - getHeight();
        if (more <= 0) {
            return 0;
        }
        int rest = Math.max(1, lines() - (seen[1] - seen[0] + 1));
        return (int) Math.round(more * Math.min(1.0, seen[0] / (double) rest));
    }

    private int lineAt(int y) {
        return Math.max(0, Math.min(lines() - 1, (y + offset(seen())) / LINE));
    }

    private void scrollTo(int y) {
        if (viewport == null || lines() == 0) {
            return;
        }
        Element root = document.getDefaultRootElement();
        try {
            Rectangle at = editor.modelToView2D(root.getElement(Math.min(lineAt(y), root.getElementCount() - 1)).getStartOffset()).getBounds();
            int top = at.y - viewport.getHeight() / 2;
            viewport.setViewPosition(new Point(viewport.getViewPosition().x,
                    Math.max(0, Math.min(editor.getHeight() - viewport.getHeight(), top))));
        } catch (BadLocationException | NullPointerException ex) {
            // the text changed just now, or is not laid out yet
        }
    }

    // ---- painting -------------------------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(editor.getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        if (picture == null) {
            return;
        }
        int[] seen = seen();
        int offset = offset(seen);
        g.drawImage(picture, 0, -offset, null);
        Color c = editor.getForeground();
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), mouseY >= 0 || dragging ? 50 : 28));
        g.fillRect(0, seen[0] * LINE - offset, getWidth(), Math.max(8, (seen[1] - seen[0] + 1) * LINE));
    }

    // ---- the preview ----------------------------------------------------------------------------------

    private void showPreview() {
        JLayeredPane layers = getRootPane() == null ? null : getRootPane().getLayeredPane();
        if (mouseY < 0 || dragging || lines() == 0 || layers == null || viewport == null || !isOn(PREVIEW)) {
            hidePreview();
            return;
        }
        Rectangle view = SwingUtilities.convertRectangle(viewport, new Rectangle(0, 0, viewport.getWidth(), viewport.getHeight()), layers);
        int right = SwingUtilities.convertPoint(this, 0, 0, layers).x;
        int mouse = SwingUtilities.convertPoint(this, 0, mouseY, layers).y;
        int width = Math.min(PREVIEW_WIDTH, right - view.x);
        int height = Math.min(Math.min(view.height, editor.getHeight()), PREVIEW_LINES * editor.getFontMetrics(editor.getFont()).getHeight());
        if (preview == null) {
            preview = new Preview();
            layers.add(preview, JLayeredPane.PALETTE_LAYER);
        }
        preview.setBounds(right - width, Math.max(view.y, Math.min(view.y + view.height - height, mouse - height / 2)), width, height);
        preview.repaint();
    }

    private void hidePreview() {
        if (preview != null) {
            java.awt.Container layers = preview.getParent();
            Rectangle r = preview.getBounds();
            layers.remove(preview);
            layers.repaint(r.x, r.y, r.width, r.height);
            preview = null;
        }
    }

    /** Beside the line numbers of the preview. */
    private static final int GAP = 8;

    /** The part of the file at the mouse with its line numbers, painted by the editor itself. The mouse goes through it. */
    private final class Preview extends JComponent {

        @Override
        public boolean contains(int x, int y) {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setColor(editor.getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            document.render(() -> {
                try {
                    Element root = document.getDefaultRootElement();
                    int line = Math.min(lineAt(mouseY), root.getElementCount() - 1);
                    Rectangle at = editor.modelToView2D(root.getElement(line).getStartOffset()).getBounds();
                    int top = Math.max(0, Math.min(editor.getHeight() - getHeight(), at.y + at.height / 2 - getHeight() / 2));
                    int numbers = numbers(g, root, top);
                    g.translate(numbers, -top);
                    g.clipRect(0, top, getWidth() - numbers, getHeight());
                    paintEditor(g);
                } catch (BadLocationException | NullPointerException ex) {
                    // the text changed just now, or is not laid out yet
                }
            });
            g.dispose();
            Color fg = editor.getForeground();
            g0.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 70));
            g0.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
        }

        /** The line numbers beside the text; {@code top}: what of the editor is at the upper edge. Returns their width. */
        private int numbers(Graphics2D g, Element root, int top) throws BadLocationException {
            Object zoom = editor.getClientProperty("text-zoom"); // of the editor, in points
            Font font = editor.getFont();
            g.setFont(zoom instanceof Integer ? font.deriveFont(Math.max(2f, font.getSize2D() + (Integer) zoom)) : font);
            FontMetrics fm = g.getFontMetrics();
            int right = GAP + fm.stringWidth(String.valueOf(root.getElementCount()));
            FontColorSettings colors = MimeLookup.getLookup(String.valueOf(document.getProperty("mimeType"))).lookup(FontColorSettings.class);
            AttributeSet a = colors == null ? null : colors.getFontColors(FontColorNames.LINE_NUMBER_COLORING);
            Object c = a == null ? null : a.getAttribute(StyleConstants.Foreground);
            g.setColor(c instanceof Color ? (Color) c : Colors.mix(editor.getForeground(), editor.getBackground(), 0.5));
            for (int y = top; y < Math.min(top + getHeight(), editor.getHeight());) {
                int at = editor.viewToModel2D(new Point(0, y));
                int line = root.getElementIndex(at);
                Rectangle row = editor.modelToView2D(at).getBounds();
                if (at == root.getElement(line).getStartOffset()) { // else the rest of a wrapped line
                    String number = String.valueOf(line + 1);
                    g.drawString(number, right - fm.stringWidth(number), row.y - top + (row.height - fm.getHeight()) / 2 + fm.getAscent());
                }
                y = Math.max(y + 1, row.y + row.height); // a closed fold is one row
            }
            return right + GAP;
        }
    }

    /** E2E: lines, different colors, and whether the preview is shown with the mouse at {@code y}. */
    public String probe(int y) {
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (int[] c : text.colors) {
            for (int rgb : c == null ? new int[0] : c) {
                colors.add(rgb);
            }
        }
        mouseY = y;
        showPreview();
        return "lines=" + lines() + " colors=" + colors.size() + " preview=" + (preview != null && preview.isShowing())
                + " line=" + (lineAt(y) + 1) + " width=" + getWidth();
    }

    /** E2E: the color of the first {@code word} in the outline, as RRGGBB. */
    public String colorOf(String word) {
        for (int i = 0; i < text.lines.length; i++) {
            int at = text.lines[i].indexOf(word);
            if (at >= 0) {
                return text.colors[i] == null ? "none" : String.format("%06X", text.colors[i][at] & 0xFFFFFF);
            }
        }
        return "no " + word;
    }

    /** E2E: the mouse leaves. */
    public void probeEnd() {
        mouseY = -1;
        hidePreview();
    }
}
