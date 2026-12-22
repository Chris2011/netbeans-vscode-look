package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.beans.PropertyChangeListener;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.Timer;
import javax.swing.event.CaretListener;
import javax.swing.text.AttributeSet;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.fold.Fold;
import org.netbeans.api.editor.fold.FoldHierarchy;
import org.netbeans.api.editor.fold.FoldHierarchyListener;
import org.netbeans.api.editor.fold.FoldType;
import org.netbeans.api.editor.fold.FoldUtilities;
import org.netbeans.api.editor.settings.AttributesUtilities;
import org.netbeans.spi.editor.highlighting.HighlightsLayer;
import org.netbeans.spi.editor.highlighting.HighlightsLayerFactory;
import org.netbeans.spi.editor.highlighting.ZOrder;
import org.netbeans.spi.editor.highlighting.support.OffsetsBag;
import org.openide.util.WeakListeners;

/**
 * Like JetBrains' Focus Mode 2: the part of the code the cursor is in (class, method, block) keeps its colors, everything
 * else is in one dim color. The part is the innermost fold around the cursor that is not a comment or the imports. Files
 * without such folds (Go, C#, Python, every language of a TextMate grammar) have the block their indentation shows
 * ({@link Blocks}). Registered for all editors in the layer.
 */
public final class FocusMode implements HighlightsLayerFactory {

    /** Option: on or off. */
    public static final String KEY = "focusMode";
    /** Option: the dim color as #RRGGBB; empty: made from the colors of the editor. */
    public static final String COLOR = "focusMode.color";
    private static final Map<JTextComponent, Dimmer> SHOWN = new WeakHashMap<>();

    @Override
    public HighlightsLayer[] createLayers(Context context) {
        Dimmer d = new Dimmer(context.getComponent(), context.getDocument());
        SHOWN.put(context.getComponent(), d);
        // above the colors of the lexer and of meaning, below caret row and selection
        return new HighlightsLayer[] {HighlightsLayer.create(FocusMode.class.getName(), ZOrder.DEFAULT_RACK.forPosition(500), true, d.bag)};
    }

    static boolean isOn() {
        return Settings.prefs().getBoolean(KEY, false);
    }

    /** The dim color: the user's, else between text and background of the editor. */
    static Color color(Color text, Color background) {
        String own = Settings.prefs().get(COLOR, "").trim();
        if (own.matches("#?[0-9a-fA-F]{6}")) {
            return Color.decode(own.startsWith("#") ? own : "#" + own);
        }
        return Colors.mix(text, background, 0.38);
    }

    /** From the start of the line of {@code from} to the end of the line of {@code to}, with its line break. */
    static int[] wholeLines(Document doc, int from, int to) {
        Element lines = doc.getDefaultRootElement();
        Element first = lines.getElement(lines.getElementIndex(from));
        Element last = lines.getElement(lines.getElementIndex(Math.max(from, to - 1)));
        return new int[] {first.getStartOffset(), Math.min(doc.getLength(), last.getEndOffset())};
    }

    /** E2E: the text that keeps its colors; "" when nothing is dimmed. */
    public static String probe(JTextComponent c) {
        Dimmer d = SHOWN.get(c);
        int[] at = d == null ? null : d.shown;
        try {
            return at == null ? "" : c.getDocument().getText(at[0], at[1] - at[0]);
        } catch (javax.swing.text.BadLocationException ex) {
            return "";
        }
    }

    /** Dims around the part at the cursor of one editor. */
    private static final class Dimmer {

        final OffsetsBag bag;
        private final JTextComponent editor;
        private final Document doc;
        /** What is not dimmed; null: nothing is. */
        int[] shown;
        private final Timer later = new Timer(60, e -> update());
        private final CaretListener caret = e -> later.restart();
        private final PreferenceChangeListener options = e -> {
            if (e.getKey() != null && e.getKey().startsWith(KEY)) {
                later.restart();
            }
        };
        private final PropertyChangeListener colors = e -> {
            if ("foreground".equals(e.getPropertyName()) || "background".equals(e.getPropertyName())) {
                later.restart(); // another theme
            }
        };
        private final FoldHierarchyListener folds = e -> later.restart(); // they come after the editor opened

        Dimmer(JTextComponent editor, Document doc) {
            this.editor = editor;
            this.doc = doc;
            bag = new OffsetsBag(doc);
            later.setRepeats(false);
            editor.addCaretListener(caret);
            editor.addPropertyChangeListener(colors);
            Settings.prefs().addPreferenceChangeListener(WeakListeners.create(PreferenceChangeListener.class, options, Settings.prefs()));
            FoldHierarchy.get(editor).addFoldHierarchyListener(folds);
            later.restart();
        }

        private void update() {
            int[] part = isOn() && editor.getDocument() == doc && editor.getCaret() != null ? part() : null; // no caret: closed
            shown = part;
            if (part == null) {
                bag.clear();
                return;
            }
            AttributeSet dim = AttributesUtilities.createImmutable(StyleConstants.Foreground,
                    color(editor.getForeground(), editor.getBackground()));
            OffsetsBag next = new OffsetsBag(doc);
            Element lines = doc.getDefaultRootElement();
            for (int i = 0; i < lines.getElementCount(); i++) { // without the line breaks: a colored one shows as a sign
                Element l = lines.getElement(i);
                int end = Math.min(doc.getLength(), l.getEndOffset() - 1);
                if ((l.getStartOffset() < part[0] || l.getStartOffset() >= part[1]) && end > l.getStartOffset()) {
                    next.addHighlight(l.getStartOffset(), end, dim);
                }
            }
            bag.setHighlights(next);
        }

        /** The innermost fold around the cursor that is code, in whole lines; null: none. */
        private int[] part() {
            int dot = editor.getCaretPosition();
            int[][] out = {null};
            boolean[] folded = {false};
            doc.render(() -> {
                FoldHierarchy h = FoldHierarchy.get(editor);
                h.lock();
                try {
                    Element line = doc.getDefaultRootElement().getElement(doc.getDefaultRootElement().getElementIndex(dot));
                    Fold f = code(h, line.getEndOffset() - 1);
                    if (f == null || f.getStartOffset() < line.getStartOffset()) { // else it begins at the end of the cursor's line
                        f = code(h, dot);
                    }
                    if (f != null) {
                        out[0] = wholeLines(doc, f.getStartOffset(), f.getEndOffset());
                    }
                    folded[0] = hasCode(h.getRootFold());
                } finally {
                    h.unlock();
                }
                if (!folded[0]) {
                    try {
                        out[0] = Blocks.around(doc.getText(0, doc.getLength()), dot);
                    } catch (javax.swing.text.BadLocationException ex) {
                        // the next move of the cursor
                    }
                }
            });
            return out[0];
        }

        /** The innermost fold of code around {@code offset}, or null. */
        private static Fold code(FoldHierarchy h, int offset) {
            Fold f = FoldUtilities.findOffsetFold(h, offset);
            while (f != null && f != h.getRootFold() && !isCode(f)) {
                f = f.getParent();
            }
            return f == h.getRootFold() ? null : f;
        }

        private static boolean hasCode(Fold root) {
            for (int i = 0; i < root.getFoldCount(); i++) {
                if (isCode(root.getFold(i)) || hasCode(root.getFold(i))) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isCode(Fold f) {
            FoldType t = f.getType();
            return !t.isKindOf(FoldType.COMMENT) && !t.isKindOf(FoldType.DOCUMENTATION) && !t.isKindOf(FoldType.INITIAL_COMMENT)
                    && !t.isKindOf(FoldType.IMPORT);
        }
    }
}
