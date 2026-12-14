package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.text.NbDocument;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** ':' go to line[:column] in the editor that had the focus. */
public final class LineProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Go to Line";
    }

    @Override
    public char prefix() {
        return ':';
    }

    @Override
    public boolean everywhere() {
        return false;
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        JTextComponent editor = EditorRegistry.lastFocusedComponent();
        if (editor == null) {
            return List.of(new PaletteItem(group(), "Open an editor first", "", "", 0, null, List.of()));
        }
        String[] parts = query.trim().split("[:,]");
        int line;
        int column = 1;
        try {
            line = Integer.parseInt(parts[0].trim());
            if (parts.length > 1) {
                column = Integer.parseInt(parts[1].trim());
            }
        } catch (NumberFormatException ex) {
            int lines = NbDocument.findLineNumber((javax.swing.text.StyledDocument) editor.getDocument(),
                    editor.getDocument().getLength()) + 1;
            return List.of(new PaletteItem(group(), "Type a line number between 1 and " + lines, "e.g. :42 or :42:7", "",
                    0, null, List.of()));
        }
        int targetLine = line;
        int targetColumn = column;
        return List.of(new PaletteItem(group(), "Go to line " + line + (column > 1 ? ", column " + column : ""), "", "",
                0, null, List.of(new PaletteItem.Action("Go", () -> {
                    javax.swing.text.StyledDocument doc = (javax.swing.text.StyledDocument) editor.getDocument();
                    int max = NbDocument.findLineNumber(doc, doc.getLength());
                    int offset = NbDocument.findLineOffset(doc, Math.max(0, Math.min(targetLine - 1, max)));
                    editor.setCaretPosition(Math.min(doc.getLength(), offset + targetColumn - 1));
                    editor.requestFocusInWindow();
                }))));
    }
}
