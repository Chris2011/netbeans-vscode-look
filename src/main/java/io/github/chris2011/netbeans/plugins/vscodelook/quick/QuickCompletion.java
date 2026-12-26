package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.Fuzzy;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.Words;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import org.netbeans.spi.editor.completion.CompletionItem;
import org.netbeans.spi.editor.completion.CompletionProvider;
import org.netbeans.spi.editor.completion.CompletionResultSet;
import org.netbeans.spi.editor.completion.CompletionTask;
import org.netbeans.spi.editor.completion.support.AsyncCompletionQuery;
import org.netbeans.spi.editor.completion.support.AsyncCompletionTask;
import org.netbeans.spi.editor.completion.support.CompletionUtilities;

/** Code completion of the Quick Editor (Ctrl+Space): what the file itself and its language know ({@link Words}). */
public final class QuickCompletion implements CompletionProvider {

    @Override
    public CompletionTask createTask(int queryType, JTextComponent component) {
        if ((queryType & COMPLETION_QUERY_TYPE) == 0 || QuickCode.of(component.getDocument()) == null) {
            return null;
        }
        return new AsyncCompletionTask(new AsyncCompletionQuery() {
            @Override
            protected void query(CompletionResultSet out, Document doc, int caret) {
                String fileName = QuickCode.of(doc).fileName;
                String text = QuickCode.text(doc);
                int start = Words.start(text, Math.min(caret, text.length()), fileName);
                out.setAnchorOffset(start);
                out.addAllItems(items(text, fileName, start, caret));
                out.finish();
            }
        }, component);
    }

    /** NetBeans' own way: the list comes on demand. */
    @Override
    public int getAutoQueryTypes(JTextComponent component, String typedText) {
        return 0;
    }

    static List<CompletionItem> items(String text, String fileName, int start, int caret) {
        String typed = text.substring(start, Math.min(caret, text.length())).toLowerCase(Locale.ROOT);
        List<CompletionItem> out = new ArrayList<>();
        for (Words.Word w : Words.of(text, fileName, start)) {
            String lower = w.text().toLowerCase(Locale.ROOT);
            boolean begins = lower.startsWith(typed);
            if (!begins && Fuzzy.score(typed, w.text(), lower, null) == Fuzzy.NO_MATCH) {
                continue;
            }
            int kind = w.kind().isEmpty() ? 2 : w.kind().equals("keyword") ? 1 : 0;
            String name = kind == 2 ? html(w.text()) : "<b>" + html(w.text()) + "</b>";
            out.add(CompletionUtilities.newCompletionItemBuilder(w.text()).startOffset(start)
                    .leftHtmlText(name + html(w.detail())).rightHtmlText(w.kind())
                    .sortPriority((begins ? 0 : 10) + kind).sortText(lower).build());
        }
        return out;
    }

    private static String html(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
