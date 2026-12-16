package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.common.StyledText;

/** One hit line: its number, then the text with the match highlighted. */
public final class LineHit {
    final FileHit file;
    final TextSearch.Match match;

    LineHit(FileHit file, TextSearch.Match match) {
        this.file = file;
        this.match = match;
    }

    void show(StyledText cell, boolean selected) {
        String t = match.text;
        int from = Math.max(0, match.column - 40); // long lines: keep the hit in view
        int end = Math.min(t.length(), match.column + match.length);
        cell.clear(null).add(match.line + "  ", selected ? null : SearchView.mutedColor(), false)
                .add(t.substring(from, match.column).stripLeading(), null, false)
                .mark(t.substring(match.column, end), Colors.color("VSCodeLook.findMatchBackground", "#623315", "#C8DDF3"))
                .add(t.substring(end, Math.min(t.length(), end + 80)), null, false);
    }

    @Override
    public String toString() {
        return match.line + "  " + match.text.strip();
    }
}
