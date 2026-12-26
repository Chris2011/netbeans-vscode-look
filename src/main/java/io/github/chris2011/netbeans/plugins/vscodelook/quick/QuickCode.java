package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.Folds;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.SyntaxColors;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.fold.FoldHierarchy;
import org.netbeans.api.editor.fold.FoldTemplate;
import org.netbeans.api.editor.fold.FoldType;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.netbeans.spi.editor.fold.FoldHierarchyTransaction;
import org.netbeans.spi.editor.fold.FoldInfo;
import org.netbeans.spi.editor.fold.FoldManager;
import org.netbeans.spi.editor.fold.FoldManagerFactory;
import org.netbeans.spi.editor.fold.FoldOperation;
import org.netbeans.spi.editor.highlighting.HighlightsLayer;
import org.netbeans.spi.editor.highlighting.HighlightsLayerFactory;
import org.netbeans.spi.editor.highlighting.ZOrder;
import org.netbeans.spi.editor.highlighting.support.OffsetsBag;
import org.openide.util.RequestProcessor;

/** The colors and folds of a document of the Quick Editor: read again in the background after each pause of typing. */
final class QuickCode {

    private static final Logger LOG = Logger.getLogger(QuickCode.class.getName());
    private static final RequestProcessor RP = new RequestProcessor(QuickCode.class);
    /** Larger texts stay in one color: too slow. */
    private static final int MAX_TEXT = 2_000_000;
    /** The names of the kinds of {@link SyntaxColors} in the themes, and the colors when a theme has none. */
    private static final String[] NAMES = {null, "comment", "string", "number", "keyword", "class", "method", "field"};
    private static final int[] DARK = {0, 0x6A9955, 0xCE9178, 0xB5CEA8, 0x569CD6, 0x4EC9B0, 0xDCDCAA, 0x9CDCFE};
    private static final int[] LIGHT = {0, 0x008000, 0xA31515, 0x098658, 0x0000FF, 0x267F99, 0x795E26, 0x001080};

    final String fileName;
    private final Document doc;
    private final String mime;
    private final OffsetsBag bag;
    private final Timer pause = new Timer(120, e -> read());
    /** Of the last text read; null: not yet. On the EDT, as {@link #operation}. */
    private byte[] kinds;
    private List<Folds.Fold> folds = List.of();
    private FoldOperation operation;
    private int edits;

    QuickCode(Document doc, String fileName, String mime) {
        this.doc = doc;
        this.fileName = fileName;
        this.mime = mime;
        bag = new OffsetsBag(doc);
        pause.setRepeats(false);
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                edited();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                edited();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    /** Null: the document of another text field (the search bar). */
    static QuickCode of(Document doc) {
        return (QuickCode) doc.getProperty(QuickCode.class);
    }

    /** All of the text, with \n only. */
    static String text(Document doc) {
        String[] out = {""};
        doc.render(() -> {
            try {
                out[0] = doc.getText(0, doc.getLength());
            } catch (BadLocationException ex) {
                LOG.log(Level.FINE, null, ex);
            }
        });
        return out[0];
    }

    /** The offset is in a comment or string, as far as the last reading knows. */
    boolean isText(int offset) {
        return kinds != null && offset >= 0 && offset < kinds.length
                && (kinds[offset] == SyntaxColors.COMMENT || kinds[offset] == SyntaxColors.STRING);
    }

    private void edited() {
        edits++;
        pause.restart();
    }

    private void read() {
        if (doc.getLength() > MAX_TEXT) {
            return;
        }
        String text = text(doc);
        int at = edits;
        RP.post(() -> {
            byte[] found = SyntaxColors.of(text, fileName);
            if (found == null) {
                return;
            }
            OffsetsBag colors = colors(found);
            List<Folds.Fold> parts = Folds.of(text, fileName);
            SwingUtilities.invokeLater(() -> {
                if (at == edits) { // else the next reading is on its way
                    kinds = found;
                    folds = parts;
                    bag.setHighlights(colors);
                    fold();
                }
                colors.discard();
            });
        });
    }

    private OffsetsBag colors(byte[] kinds) {
        FontColorSettings theme = MimeLookup.getLookup(mime).lookup(FontColorSettings.class);
        AttributeSet[] sets = new AttributeSet[NAMES.length];
        for (int i = 1; i < sets.length; i++) {
            sets[i] = theme == null ? null : theme.getTokenFontColors(NAMES[i]);
            if (sets[i] == null || sets[i].getAttribute(StyleConstants.Foreground) == null) {
                SimpleAttributeSet own = new SimpleAttributeSet();
                StyleConstants.setForeground(own, new Color((Colors.isDark() ? DARK : LIGHT)[i]));
                sets[i] = own;
            }
        }
        OffsetsBag out = new OffsetsBag(doc);
        for (int from = 0; from < kinds.length;) {
            int to = from + 1;
            while (to < kinds.length && kinds[to] == kinds[from]) {
                to++;
            }
            if (kinds[from] != SyntaxColors.TEXT) {
                out.addHighlight(from, to, sets[kinds[from]]);
            }
            from = to;
        }
        return out;
    }

    /** Hands the folds of the last reading to the editor, which keeps the state of those it knows. */
    private void fold() {
        if (operation == null || kinds == null || kinds.length != doc.getLength()) {
            return;
        }
        List<FoldInfo> all = new ArrayList<>();
        for (Folds.Fold f : folds) {
            boolean bracket = "{[(".indexOf(f.shown().charAt(0)) >= 0;
            all.add(FoldInfo.range(f.start(), f.end(), f.isComment() ? FoldType.COMMENT : FoldType.CODE_BLOCK)
                    .withTemplate(new FoldTemplate(bracket ? 1 : f.isComment() ? 2 : 0, bracket ? 1 : f.isComment() ? 2 : 0, f.shown())));
        }
        FoldHierarchy h = operation.getHierarchy();
        doc.render(() -> {
            h.lock();
            try {
                operation.update(all, null, null);
            } catch (BadLocationException ex) {
                LOG.log(Level.FINE, null, ex); // edited meanwhile
            } finally {
                h.unlock();
            }
        });
    }

    /** Registered in the layer of the Quick Editor. */
    public static final class Layers implements HighlightsLayerFactory {
        @Override
        public HighlightsLayer[] createLayers(Context context) {
            QuickCode code = of(context.getDocument());
            return code == null ? new HighlightsLayer[0]
                    : new HighlightsLayer[] {HighlightsLayer.create(QuickCode.class.getName(), ZOrder.SYNTAX_RACK, true, code.bag)};
        }
    }

    /** Registered in the layer of the Quick Editor. */
    public static final class FoldSource implements FoldManagerFactory {
        @Override
        public FoldManager createFoldManager() {
            return new Manager();
        }
    }

    private static final class Manager implements FoldManager {

        private FoldOperation operation;

        @Override
        public void init(FoldOperation operation) {
            this.operation = operation;
        }

        @Override
        public void initFolds(FoldHierarchyTransaction transaction) {
            FoldOperation op = operation;
            SwingUtilities.invokeLater(() -> {
                QuickCode code = of(op.getHierarchy().getComponent().getDocument());
                if (code != null) {
                    code.operation = op;
                    code.fold();
                }
            });
        }

        @Override
        public void insertUpdate(DocumentEvent evt, FoldHierarchyTransaction transaction) {
        }

        @Override
        public void removeUpdate(DocumentEvent evt, FoldHierarchyTransaction transaction) {
        }

        @Override
        public void changedUpdate(DocumentEvent evt, FoldHierarchyTransaction transaction) {
        }

        @Override
        public void removeEmptyNotify(org.netbeans.api.editor.fold.Fold fold) {
        }

        @Override
        public void removeDamagedNotify(org.netbeans.api.editor.fold.Fold fold) {
        }

        @Override
        public void expandNotify(org.netbeans.api.editor.fold.Fold fold) {
        }

        @Override
        public void release() {
        }
    }
}
