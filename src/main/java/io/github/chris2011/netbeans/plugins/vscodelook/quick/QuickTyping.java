package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.util.ArrayDeque;
import java.util.Deque;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Position;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.mimelookup.MimePath;
import org.netbeans.api.editor.settings.SimpleValueNames;
import org.netbeans.modules.editor.indent.api.IndentUtils;
import org.netbeans.spi.editor.typinghooks.DeletedTextInterceptor;
import org.netbeans.spi.editor.typinghooks.TypedBreakInterceptor;
import org.netbeans.spi.editor.typinghooks.TypedTextInterceptor;

/**
 * Typing in the Quick Editor, the same for all languages: a bracket or quote brings its other half, which is typed over or
 * goes with the first; a new line is as far in as the one before, one step more after an opening bracket.
 */
public final class QuickTyping implements TypedTextInterceptor, DeletedTextInterceptor, TypedBreakInterceptor {

    private static final String OPEN = "([{\"'`";
    private static final String CLOSE = ")]}\"'`";

    /** Where second halves stand that were not typed by the user. */
    private final Deque<Position> added = new ArrayDeque<>();
    /** Where one will stand once the text is in, -1: nowhere. */
    private int adding = -1;

    // ---- brackets and quotes ----------------------------------------------------------------------------

    private static boolean isOn(Document doc) {
        QuickCode code = QuickCode.of(doc);
        return code != null && MimeLookup.getLookup((String) doc.getProperty("mimeType")).lookup(java.util.prefs.Preferences.class)
                .getBoolean(SimpleValueNames.COMPLETION_PAIR_CHARACTERS, true);
    }

    private static char at(Document doc, int offset) throws BadLocationException {
        return offset < 0 || offset >= doc.getLength() ? '\n' : doc.getText(offset, 1).charAt(0);
    }

    private boolean forget(int offset) {
        return added.removeIf(p -> p.getOffset() == offset);
    }

    @Override
    public boolean beforeInsert(TypedTextInterceptor.Context context) throws BadLocationException {
        Document doc = context.getDocument();
        int offset = context.getOffset();
        if (context.getText().length() == 1 && context.getComponent().getSelectionStart() == context.getComponent().getSelectionEnd()
                && at(doc, offset) == context.getText().charAt(0) && forget(offset)) {
            context.getComponent().setCaretPosition(offset + 1); // over the half that is there
            return true;
        }
        return false;
    }

    @Override
    public void insert(TypedTextInterceptor.MutableContext context) throws BadLocationException {
        Document doc = context.getDocument();
        adding = -1;
        int kind = context.getText().length() == 1 ? OPEN.indexOf(context.getText()) : -1;
        if (kind < 0 || !isOn(doc)) {
            return;
        }
        int offset = context.getOffset();
        char before = at(doc, offset - 1);
        char next = at(doc, offset);
        boolean quote = kind > 2;
        if (!Character.isWhitespace(next) && CLOSE.indexOf(next) < 0 && ",;:".indexOf(next) < 0
                || quote && (Character.isLetterOrDigit(before) || before == context.getText().charAt(0) || before == '\\')
                || QuickCode.of(doc).isText(offset - 1) && QuickCode.of(doc).isText(offset)) {
            return;
        }
        adding = offset + 1;
        context.setText(context.getText() + CLOSE.charAt(kind), 1);
    }

    @Override
    public void afterInsert(TypedTextInterceptor.Context context) throws BadLocationException {
        if (adding >= 0) {
            added.push(context.getDocument().createPosition(adding));
            adding = -1;
        }
    }

    @Override
    public void cancelled(TypedTextInterceptor.Context context) {
        adding = -1;
    }

    @Override
    public boolean beforeRemove(DeletedTextInterceptor.Context context) {
        return false;
    }

    @Override
    public void remove(DeletedTextInterceptor.Context context) throws BadLocationException {
        int kind = context.getText().length() == 1 ? OPEN.indexOf(context.getText()) : -1;
        int offset = context.getOffset() - (context.isBackwardDelete() ? 1 : 0);
        if (kind >= 0 && context.isBackwardDelete() && at(context.getDocument(), offset) == CLOSE.charAt(kind) && forget(offset)) {
            context.getDocument().remove(offset, 1);
        }
    }

    @Override
    public void afterRemove(DeletedTextInterceptor.Context context) {
    }

    @Override
    public void cancelled(DeletedTextInterceptor.Context context) {
    }

    // ---- new line ---------------------------------------------------------------------------------------

    @Override
    public boolean beforeInsert(TypedBreakInterceptor.Context context) {
        return false;
    }

    @Override
    public void insert(TypedBreakInterceptor.MutableContext context) throws BadLocationException {
        Document doc = context.getDocument();
        if (QuickCode.of(doc) == null) {
            return;
        }
        int offset = context.getBreakInsertOffset();
        int line = IndentUtils.lineStartOffset(doc, offset);
        String before = doc.getText(line, offset - line);
        int indent = before.isBlank() ? before.length() : IndentUtils.lineIndent(doc, line);
        String trimmed = before.stripTrailing();
        char last = trimmed.isEmpty() ? ' ' : trimmed.charAt(trimmed.length() - 1);
        int bracket = "([{".indexOf(last);
        boolean deeper = bracket >= 0 || last == ':' && QuickCode.of(doc).fileName.matches("(?i).*\\.(pyi?|pyw|ya?ml)");
        String inner = "\n" + IndentUtils.createIndentString(doc, indent + (deeper ? IndentUtils.indentLevelSize(doc) : 0));
        boolean between = bracket >= 0 && at(doc, offset) == CLOSE.charAt(bracket);
        context.setText(between ? inner + "\n" + IndentUtils.createIndentString(doc, indent) : inner, 0, inner.length());
    }

    @Override
    public void afterInsert(TypedBreakInterceptor.Context context) {
    }

    @Override
    public void cancelled(TypedBreakInterceptor.Context context) {
    }

    /** Registered in the layer of the Quick Editor; one for all three, they share {@link #added}. */
    public static final class Factory implements TypedTextInterceptor.Factory, DeletedTextInterceptor.Factory, TypedBreakInterceptor.Factory {

        private static final QuickTyping ONE = new QuickTyping();

        @Override
        public TypedTextInterceptor createTypedTextInterceptor(MimePath mimePath) {
            return ONE;
        }

        @Override
        public DeletedTextInterceptor createDeletedTextInterceptor(MimePath mimePath) {
            return ONE;
        }

        @Override
        public TypedBreakInterceptor createTypedBreakInterceptor(MimePath mimePath) {
            return ONE;
        }
    }
}
