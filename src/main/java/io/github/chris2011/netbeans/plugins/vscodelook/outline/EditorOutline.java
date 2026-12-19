package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeListener;
import java.util.Map;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import org.netbeans.spi.editor.SideBarFactory;
import org.openide.util.RequestProcessor;

/**
 * The whole file small at the right of an editor, in its syntax colors, like VS Code's minimap: the part that is seen
 * is marked, a click or drag scrolls there. Under the mouse a lens shows the lines large enough to read
 * ({@link Fisheye}). Switched with View › Appearance › Editor Outline and the options.
 */
public final class EditorOutline extends JComponent {

    public static final String SHOWN = "outline.shown";
    public static final String FISHEYE = "outline.fisheye";
    public static final String COLORED = "outline.colored";
    public static final String WIDTH_KEY = "outline.width";

    private static final RequestProcessor RP = new RequestProcessor(EditorOutline.class.getName(), 2);
    /** Height of a line and width of a character without the lens. */
    private static final int LINE = 2;
    private static final int LARGE = 17;
    private static final int LENS = 520;

    /** Registered for all editors in the layer. */
    public static final class Factory implements SideBarFactory {
        @Override
        public JComponent createSideBar(JTextComponent editor) {
            return new EditorOutline(editor);
        }
    }

    private final JTextComponent editor;
    private Document document;
    private volatile OutlineText text = OutlineText.EMPTY;
    private BufferedImage picture;
    private final RequestProcessor.Task read = RP.create(this::read);
    private Lens lens;
    /** The mouse over the outline, -1: elsewhere. */
    private int mouseY = -1;
    private boolean dragging;

    private final DocumentListener edits = new DocumentListener() {
        @Override
        public void insertUpdate(DocumentEvent e) {
            readLater();
        }

        @Override
        public void removeUpdate(DocumentEvent e) {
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
                    hideLens();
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
                showLens();
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                mouseY = -1;
                hideLens();
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (viewport != null && viewport.getParent() != null) {
                    viewport.getParent().dispatchEvent(SwingUtilities.convertMouseEvent(EditorOutline.this, e, viewport.getParent()));
                    showLens();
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
                } else {
                    hideLens();
                }
            }
        });
        setVisible(isOn(SHOWN));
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
        hideLens();
        read.cancel();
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
        if (!isOn(FISHEYE)) {
            hideLens();
        }
        revalidate();
        if (getParent() != null) {
            getParent().revalidate();
        }
        readLater();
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
        Object tab = doc.getProperty("tabSize");
        OutlineText now = OutlineText.read(doc, editor.getForeground(), isOn(COLORED), tab instanceof Integer && (Integer) tab > 0 ? (Integer) tab : 8);
        BufferedImage img = picture(now, Math.max(40, Settings.prefs().getInt(WIDTH_KEY, 90)));
        SwingUtilities.invokeLater(() -> {
            text = now;
            picture = img;
            repaint();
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
                    img.setRGB(x + 4, i * LINE, rgb & 0xFFFFFF | 0xC0000000);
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

    // ---- the lens -------------------------------------------------------------------------------------

    private void showLens() {
        JLayeredPane layers = getRootPane() == null ? null : getRootPane().getLayeredPane();
        if (mouseY < 0 || dragging || lines() == 0 || layers == null || !isOn(FISHEYE)) {
            hideLens();
            return;
        }
        if (lens == null) {
            lens = new Lens();
            layers.add(lens, JLayeredPane.PALETTE_LAYER);
        }
        Rectangle r = SwingUtilities.convertRectangle(this, new Rectangle(getWidth() - LENS, 0, LENS, getHeight()), layers);
        Rectangle view = viewport == null ? r : SwingUtilities.convertRectangle(viewport, new Rectangle(0, 0, viewport.getWidth(), viewport.getHeight()), layers);
        int x = Math.max(r.x, view.x); // a narrow editor: not over its neighbours
        lens.setBounds(x, r.y, r.x + r.width - x, r.height);
        lens.repaint();
    }

    private void hideLens() {
        if (lens != null) {
            java.awt.Container layers = lens.getParent();
            Rectangle r = lens.getBounds();
            layers.remove(lens);
            layers.repaint(r.x, r.y, r.width, r.height);
            lens = null;
        }
    }

    /** Over the editor, next to the outline; the mouse goes through it. */
    private final class Lens extends JComponent {

        @Override
        public boolean contains(int x, int y) {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            OutlineText t = text;
            if (mouseY < 0 || t.lines.length == 0) {
                return;
            }
            Graphics2D g = (Graphics2D) g0.create();
            int offset = offset(seen());
            int line = Math.max(0, Math.min(t.lines.length - 1, (mouseY + offset) / LINE));
            double inLine = (mouseY + offset - line * LINE) / (double) LINE;
            Fisheye eye = new Fisheye(line, t.lines.length, mouseY, Math.max(0, Math.min(1, inLine)), LINE, LARGE, getHeight());
            int top = (int) Math.floor(eye.tops[0]);
            int bottom = (int) Math.ceil(eye.tops[eye.tops.length - 1]);
            Color bg = editor.getBackground();
            g.setColor(bg);
            g.fillRoundRect(0, top - 6, getWidth() + 12, bottom - top + 12, 12, 12);
            Color fg = editor.getForeground();
            g.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 60));
            g.drawRoundRect(0, top - 6, getWidth() + 12, bottom - top + 12, 12, 12);
            Object hints = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
            if (hints instanceof Map) {
                g.addRenderingHints((Map<?, ?>) hints);
            }
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.clipRect(1, 0, getWidth() - 1, getHeight());
            Font font = editor.getFont();
            for (int i = eye.first; i <= eye.last(); i++) {
                double y = eye.tops[i - eye.first];
                double h = eye.tops[i + 1 - eye.first] - y;
                if (i == line) {
                    g.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 30));
                    g.fillRect(1, (int) y, getWidth(), (int) Math.ceil(h));
                }
                paintLine(g, t, i, (float) y, (float) h, font, fg);
            }
            g.dispose();
        }

        private void paintLine(Graphics2D g, OutlineText t, int i, float y, float h, Font font, Color fg) {
            String line = t.lines[i];
            g.setFont(font.deriveFont(h * 0.78f));
            FontMetrics fm = g.getFontMetrics();
            float x = 10;
            float base = y + (h + fm.getAscent() - fm.getDescent()) / 2;
            for (int from = 0; from < line.length();) { // runs of one color
                int to = from + 1;
                while (to < line.length() && (t.colors[i] == null || t.colors[i][to] == t.colors[i][from])) {
                    to++;
                }
                String run = line.substring(from, to);
                g.setColor(t.colors[i] == null ? fg : new Color(t.colors[i][from]));
                if (!run.isBlank()) {
                    g.drawString(run, x, base);
                }
                x += (float) fm.getStringBounds(run, g).getWidth();
                if (x > getWidth()) {
                    return;
                }
                from = to;
            }
        }
    }

    /** E2E: lines, different colors, and whether the lens is shown with the mouse at {@code y}. */
    public String probe(int y) {
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (int[] c : text.colors) {
            for (int rgb : c == null ? new int[0] : c) {
                colors.add(rgb);
            }
        }
        mouseY = y;
        showLens();
        return "lines=" + lines() + " colors=" + colors.size() + " lens=" + (lens != null && lens.isShowing())
                + " line=" + (lineAt(y) + 1) + " width=" + getWidth();
    }

    /** E2E: the mouse leaves. */
    public void probeEnd() {
        mouseY = -1;
        hideLens();
    }
}
