package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.prefs.PreferenceChangeListener;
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
import org.netbeans.api.editor.settings.AttributesUtilities;
import org.netbeans.api.queries.FileEncodingQuery;
import org.netbeans.spi.editor.highlighting.HighlightsLayer;
import org.netbeans.spi.editor.highlighting.HighlightsLayerFactory;
import org.netbeans.spi.editor.highlighting.ZOrder;
import org.netbeans.spi.editor.highlighting.support.OffsetsBag;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.RequestProcessor;
import org.openide.util.WeakListeners;

/**
 * Behind the line of the cursor, as VS Code does: who changed it last, when, and the message of that commit
 * ("Christian Lenz, 2 days ago • Fix the graph"). From {@code git blame} of what the editor holds now, so lines that were
 * typed but not saved are right, too. The text is NetBeans' virtual text, which its Java editor uses for names of
 * parameters. Registered for all editors in the layer.
 */
public final class LineBlame implements HighlightsLayerFactory {

    /** Option: on or off. */
    public static final String KEY = "scm.lineBlame";
    /** NetBeans' editors show the text of this attribute before the text it is on. */
    private static final String VIRTUAL_TEXT = "virtual-text-prepend";
    private static final RequestProcessor RP = new RequestProcessor(LineBlame.class.getName(), 1, true);
    private static final Map<JTextComponent, Line> SHOWN = new WeakHashMap<>();
    /** The user's e-mail address by repository: commits by it are "You". */
    private static final Map<File, String> ME = new ConcurrentHashMap<>();

    @Override
    public HighlightsLayer[] createLayers(Context context) {
        Line l = new Line(context.getComponent(), context.getDocument());
        SHOWN.put(context.getComponent(), l);
        return new HighlightsLayer[] {HighlightsLayer.create(LineBlame.class.getName(), ZOrder.SHOW_OFF_RACK.forPosition(500), false, l.bag)};
    }

    static boolean isOn() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    /** E2E: the text shown behind the line now; "" without one. */
    public static String probe(JTextComponent c) {
        Line l = SHOWN.get(c);
        return l == null || l.text == null ? "" : l.text;
    }

    /** What {@code git blame --porcelain} tells of one line, as it is shown; null: nothing to show. */
    static String text(String porcelain, String me, long now) {
        String id = null;
        String author = "";
        String mail = "";
        String summary = "";
        long time = now;
        for (String line : porcelain.split("\n")) {
            if (id == null) {
                id = line.split(" ", 2)[0];
            } else if (line.startsWith("author ")) {
                author = line.substring(7);
            } else if (line.startsWith("author-mail ")) {
                mail = line.substring(12).replaceAll("[<>]", "");
            } else if (line.startsWith("author-time ")) {
                time = Long.parseLong(line.substring(12).trim());
            } else if (line.startsWith("summary ")) {
                summary = line.substring(8);
            }
        }
        if (id == null || id.isEmpty()) {
            return null;
        }
        if (id.matches("0+")) {
            return "You \u2022 Uncommitted changes";
        }
        String who = !mail.isEmpty() && mail.equalsIgnoreCase(me) ? "You" : author;
        return who + ", " + ago(now - time) + " \u2022 " + summary;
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

        final OffsetsBag bag;
        private final JTextComponent editor;
        private final Document doc;
        /** Counts edits: an answer for another text is dropped. */
        private final AtomicInteger version = new AtomicInteger();
        /** The line shown and its text. */
        private int line = -1;
        String text;
        private int asked = -1;
        private final Timer later = new Timer(250, e -> ask());
        private final CaretListener caret = e -> moved();
        private final DocumentListener edits = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                version.incrementAndGet();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                version.incrementAndGet();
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
            bag = new OffsetsBag(doc);
            later.setRepeats(false);
            editor.addCaretListener(caret);
            doc.addDocumentListener(WeakListeners.document(edits, doc));
            Settings.prefs().addPreferenceChangeListener(WeakListeners.create(PreferenceChangeListener.class, options, Settings.prefs()));
        }

        private int caretLine() {
            return doc.getDefaultRootElement().getElementIndex(editor.getCaretPosition());
        }

        private void moved() {
            int now = caretLine();
            if (now != line || !isOn() || editor.getSelectionStart() != editor.getSelectionEnd()) {
                line = -1;
                text = null;
                bag.clear();
            }
            if (isOn() && editor.getSelectionStart() == editor.getSelectionEnd()) {
                later.restart();
            }
        }

        private void ask() {
            File file = file();
            File root = file == null ? null : GitChanges.repositoryRoot(file.getParentFile());
            if (root == null || !isOn() || !GitStatusCommand.available()) {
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
                try {
                    String me = ME.computeIfAbsent(root, r -> {
                        try {
                            return GitStatusCommand.output(r, "config", "user.email").trim();
                        } catch (IOException ex) {
                            return "";
                        }
                    });
                    shown = text(GitStatusCommand.output(root, bytes, "blame", "--porcelain", "-L", (at + 1) + ",+1", "--contents", "-", "--", path),
                            me, System.currentTimeMillis() / 1000);
                } catch (IOException | NumberFormatException ex) {
                    shown = null; // a new file, or outside of what git knows
                }
                String t = shown;
                SwingUtilities.invokeLater(() -> show(at, v, t));
            });
        }

        private void show(int at, int v, String t) {
            if (t == null || v != version.get() || at != caretLine() || !isOn()) {
                return;
            }
            Element l = doc.getDefaultRootElement().getElement(at);
            int end = l.getEndOffset() - 1; // the line break: the text comes before it, after the line
            if (end < l.getStartOffset() || end >= doc.getLength()) { // the last line has no line break
                return;
            }
            OffsetsBag next = new OffsetsBag(doc);
            next.addHighlight(end, end + 1, AttributesUtilities.createImmutable(VIRTUAL_TEXT, "      " + t));
            line = at;
            asked = at;
            text = t;
            bag.setHighlights(next);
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
}
