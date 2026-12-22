package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.CaretListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import org.netbeans.api.queries.FileEncodingQuery;
import org.netbeans.spi.editor.highlighting.HighlightsLayer;
import org.netbeans.spi.editor.highlighting.HighlightsLayerFactory;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.RequestProcessor;
import org.openide.util.WeakListeners;

/**
 * Behind the line of the cursor, as VS Code does: who changed it last, when, and the message of that commit
 * ("Christian Lenz, 2 days ago • Fix the graph"). From {@code git blame} of what the editor holds now, so lines that were
 * typed but not saved are right, too. It is a component of its own on the editor and not NetBeans' virtual text: that one
 * belongs to the line break, and the cursor at the end of the line stood behind it. The mouse on it shows a card with the
 * whole commit ({@link BlameCard}). Registered for all editors in the layer, as a highlighting without layers.
 */
public final class LineBlame implements HighlightsLayerFactory {

    /** Option: on or off. */
    public static final String KEY = "scm.lineBlame";
    private static final RequestProcessor RP = new RequestProcessor(LineBlame.class.getName(), 1, true);
    private static final Map<JTextComponent, Line> SHOWN = new WeakHashMap<>();
    /** The user's e-mail address by repository: commits by it are "You". */
    private static final Map<File, String> ME = new ConcurrentHashMap<>();

    @Override
    public HighlightsLayer[] createLayers(Context context) {
        Line l = new Line(context.getComponent(), context.getDocument());
        Line before = SHOWN.put(context.getComponent(), l);
        if (before != null) { // NetBeans builds the highlightings again, e.g. for another language
            before.dispose();
        }
        return new HighlightsLayer[0];
    }

    static boolean isOn() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    /** E2E: the text shown behind the line now; "" without one. */
    public static String probe(JTextComponent c) {
        Line l = SHOWN.get(c);
        return l == null || l.text == null ? "" : l.text;
    }

    /** E2E: the card, as when the mouse rests on the text. */
    public static void hover(JTextComponent c) {
        SHOWN.get(c).card(true);
    }

    /** E2E: what is painted behind the line, null without one. */
    public static JComponent note(JTextComponent c) {
        Line l = SHOWN.get(c);
        return l == null || l.text == null ? null : l.note;
    }

    /** The commit a line is from. */
    static final class Origin {
        String id;
        String author = "";
        String mail = "";
        String summary = "";
        /** The file's path in that commit. */
        String path = "";
        long time;

        boolean committed() {
            return !id.matches("0+");
        }
    }

    /** What {@code git blame --porcelain} tells of one line; null: nothing. */
    static Origin origin(String porcelain, long now) {
        Origin o = new Origin();
        o.time = now;
        for (String line : porcelain.split("\n")) {
            if (o.id == null) {
                o.id = line.split(" ", 2)[0];
            } else if (line.startsWith("author ")) {
                o.author = line.substring(7);
            } else if (line.startsWith("author-mail ")) {
                o.mail = line.substring(12).replaceAll("[<>]", "");
            } else if (line.startsWith("author-time ")) {
                o.time = Long.parseLong(line.substring(12).trim());
            } else if (line.startsWith("summary ")) {
                o.summary = line.substring(8);
            } else if (line.startsWith("filename ")) {
                o.path = line.substring(9);
            }
        }
        return o.id == null || o.id.isEmpty() ? null : o;
    }

    /** What {@code git blame --porcelain} tells of one line, as it is shown; null: nothing to show. */
    static String text(String porcelain, String me, long now) {
        Origin o = origin(porcelain, now);
        return o == null ? null : text(o, me, now);
    }

    private static String text(Origin o, String me, long now) {
        return o.committed() ? (!o.mail.isEmpty() && o.mail.equalsIgnoreCase(me) ? "You" : o.author) + ", " + ago(now - o.time)
                + " \u2022 " + o.summary : "You \u2022 Uncommitted changes";
    }

    static String ago(long seconds) {
        long[] steps = {60, 3600, 86400, 30 * 86400L, 365 * 86400L};
        String[] names = {"minute", "hour", "day", "month", "year"};
        if (seconds < steps[0]) {
            return "just now";
        }
        int i = steps.length - 1;
        while (seconds < steps[i]) {
            i--;
        }
        long n = i == 3 ? Math.min(11, seconds / steps[i]) : seconds / steps[i]; // 360 days and more are less than a year
        return n + " " + names[i] + (n == 1 ? "" : "s") + " ago";
    }

    /** The text behind the line of the cursor in one editor. */
    private static final class Line {

        final Note note = new Note(this);
        final JTextComponent editor;
        private final Document doc;
        /** Counts edits: an answer for another text is dropped. */
        private final AtomicInteger version = new AtomicInteger();
        /** The line shown and its text. */
        private int line = -1;
        String text;
        private Origin origin;
        private int asked = -1;
        private final Timer later = new Timer(250, e -> ask());
        private final CaretListener caret = e -> moved();
        private final DocumentListener edits = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                version.incrementAndGet();
                SwingUtilities.invokeLater(Line.this::place);
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                version.incrementAndGet();
                SwingUtilities.invokeLater(Line.this::place);
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        };
        private final PreferenceChangeListener options = e -> {
            if (KEY.equals(e.getKey())) {
                SwingUtilities.invokeLater(this::moved);
            }
        };

        Line(JTextComponent editor, Document doc) {
            this.editor = editor;
            this.doc = doc;
            later.setRepeats(false);
            editor.addCaretListener(caret);
            doc.addDocumentListener(WeakListeners.document(edits, doc));
            Settings.prefs().addPreferenceChangeListener(WeakListeners.create(PreferenceChangeListener.class, options, Settings.prefs()));
        }

        void dispose() {
            SwingUtilities.invokeLater(() -> {
                later.stop();
                editor.removeCaretListener(caret);
                clear();
            });
        }

        private void clear() {
            line = -1;
            text = null;
            if (note.getParent() != null) {
                java.awt.Rectangle was = note.getBounds();
                java.awt.Container in = note.getParent();
                in.remove(note);
                in.repaint(was.x, was.y, was.width, was.height);
            }
        }

        /** Where the note belongs: after the end of its line; null: nowhere. */
        java.awt.Rectangle bounds() {
            Element l = text == null || editor.getDocument() != doc ? null : doc.getDefaultRootElement().getElement(line);
            try {
                java.awt.geom.Rectangle2D end = l == null ? null : editor.modelToView2D(Math.max(l.getStartOffset(), l.getEndOffset() - 1));
                if (end == null) {
                    return null;
                }
                java.awt.FontMetrics fm = note.getFontMetrics(note.getFont());
                return new java.awt.Rectangle((int) Math.ceil(end.getMaxX()) + 4 * fm.charWidth(' '), (int) end.getY(),
                        fm.stringWidth(text) + 4, (int) Math.ceil(end.getHeight()));
            } catch (BadLocationException ex) {
                return null;
            }
        }

        /** Puts the note behind its line; the line may be longer now or at another place. */
        void place() {
            if (text == null) {
                return;
            }
            Object zoom = editor.getClientProperty("text-zoom"); // NetBeans' zoom of one editor
            java.awt.Font f = editor.getFont();
            note.setFont(zoom instanceof Integer ? f.deriveFont(Math.max(2f, f.getSize2D() + (Integer) zoom)) : f);
            java.awt.Rectangle r = bounds();
            if (r == null) {
                clear();
                return;
            }
            if (note.getParent() != editor) { // also after another theme: the UI removes what is on the editor
                editor.add(note);
            }
            note.setBounds(r);
            note.repaint();
        }

        private int caretLine() {
            if (editor.getCaret() == null) { // closed
                return -1;
            }
            return doc.getDefaultRootElement().getElementIndex(editor.getCaretPosition());
        }

        private void moved() {
            int now = caretLine();
            if (now < 0 || now != line || !isOn() || editor.getSelectionStart() != editor.getSelectionEnd()) {
                clear();
            }
            if (now >= 0 && isOn() && editor.getSelectionStart() == editor.getSelectionEnd()) {
                later.restart();
            }
        }

        private void ask() {
            File file = file();
            File root = file == null ? null : GitChanges.repositoryRoot(file.getParentFile());
            if (root == null || caretLine() < 0 || !isOn() || !GitStatusCommand.available()) {
                return;
            }
            int at = caretLine();
            int v = version.get();
            String[] content = {null};
            doc.render(() -> {
                try {
                    content[0] = doc.getText(0, doc.getLength());
                } catch (BadLocationException ex) {
                    // read again with the next move
                }
            });
            if (content[0] == null || at == asked && v == version.get() && text != null) {
                return;
            }
            Object eol = doc.getProperty(DefaultEditorKit.EndOfLineStringProperty); // as in the file, or git sees every line changed
            byte[] bytes = (eol instanceof String ? content[0].replace("\n", (String) eol) : content[0])
                    .getBytes(charset(FileUtil.toFileObject(file)));
            String path = root.toPath().relativize(file.toPath()).toString().replace('\\', '/');
            RP.post(() -> {
                String shown;
                Origin from = null;
                try {
                    String me = ME.computeIfAbsent(root, r -> {
                        try {
                            return GitStatusCommand.output(r, "config", "user.email").trim();
                        } catch (IOException ex) {
                            return "";
                        }
                    });
                    long now = System.currentTimeMillis() / 1000;
                    from = origin(GitStatusCommand.output(root, bytes, "blame", "--porcelain", "-L", (at + 1) + ",+1",
                            "--contents", "-", "--", path), now);
                    shown = from == null ? null : text(from, me, now);
                } catch (IOException | NumberFormatException ex) {
                    shown = null; // a new file, or outside of what git knows
                }
                String t = shown;
                Origin o = from;
                SwingUtilities.invokeLater(() -> show(at, v, t, o));
            });
        }

        private void show(int at, int v, String t, Origin o) {
            if (t == null || v != version.get() || at != caretLine() || !isOn()) {
                return;
            }
            line = at;
            asked = at;
            text = t;
            origin = o;
            place();
        }

        /** The card of the commit, when the mouse is still on the note after the commit was read. */
        void card(boolean force) {
            File file = file();
            File root = file == null ? null : GitChanges.repositoryRoot(file.getParentFile());
            Origin o = origin;
            if (root == null || text == null) {
                return;
            }
            RP.post(() -> {
                BlameCard.Details d = BlameCard.read(root, o);
                SwingUtilities.invokeLater(() -> {
                    if (o == origin && note.isShowing() && (force || note.getMousePosition() != null)) {
                        HoverCard.show(note, BlameCard.content(root, file, o, d), new java.awt.Rectangle(0, 0, note.getWidth(), note.getHeight()));
                    }
                });
            });
        }

        private File file() {
            Object source = doc.getProperty(Document.StreamDescriptionProperty);
            FileObject fo = source instanceof DataObject ? ((DataObject) source).getPrimaryFile() : source instanceof FileObject ? (FileObject) source : null;
            return fo == null ? null : FileUtil.toFile(fo);
        }

        private static Charset charset(FileObject fo) {
            return fo == null ? Charset.defaultCharset() : FileEncodingQuery.getEncoding(fo);
        }
    }

    /** The text behind the line. */
    private static final class Note extends JComponent {

        private final Line of;

        Note(Line of) {
            this.of = of;
            setName("line.blame");
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            Timer open = new Timer(HoverCard.DELAY, e -> of.card(false));
            open.setRepeats(false);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    if (HoverCard.shown() == null) {
                        open.restart();
                    }
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    open.stop();
                }

                @Override
                public void mousePressed(java.awt.event.MouseEvent e) { // as a click behind the line, and the card at once
                    open.stop();
                    Element l = of.doc.getDefaultRootElement().getElement(of.line);
                    if (l != null && SwingUtilities.isLeftMouseButton(e)) {
                        of.editor.requestFocusInWindow();
                        of.editor.setCaretPosition(Math.max(l.getStartOffset(), l.getEndOffset() - 1));
                        of.card(false);
                    }
                }
            });
        }

        @Override
        protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Rectangle r = of.bounds();
            if (r == null || !r.getLocation().equals(getLocation())) { // e.g. names of parameters came into the line
                SwingUtilities.invokeLater(of::place);
                return;
            }
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            Object hints = java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
            if (hints instanceof Map) {
                g.addRenderingHints((Map<?, ?>) hints);
            }
            g.setFont(getFont());
            g.setColor(Colors.color("Label.disabledForeground", "#8C8C8C", "#767676"));
            java.awt.FontMetrics fm = g.getFontMetrics();
            g.drawString(of.text, 0, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g.dispose();
        }
    }
}
