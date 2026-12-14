package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import static io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView.*;
/** One hit line, shown with the match highlighted. */
public final class LineHit {
    final FileHit file;
    final TextSearch.Match match;

    LineHit(FileHit file, TextSearch.Match match) {
        this.file = file;
        this.match = match;
    }

    @Override
    public String toString() {
        String t = match.text;
        int from = Math.max(0, match.column - 40); // long lines: keep the hit in view
        int end = Math.min(t.length(), match.column + match.length);
        return "<html><font color='" + SearchView.muted() + "'>" + match.line + "</font>&nbsp;&nbsp;"
                + esc(t.substring(from, match.column).stripLeading())
                + "<span style='background:" + Colors.hex("VSCodeLook.findMatchBackground", "#623315", "#F8C9AA")
                + "'>" + esc(t.substring(match.column, end)) + "</span>"
                + esc(t.substring(end, Math.min(t.length(), end + 80)));
    }
}
