package io.github.chris2011.netbeans.plugins.vscodelook.search;

import java.util.List;
import org.openide.filesystems.FileObject;
import static io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView.*;
/** A file in the results; {@code path} is relative to its project. */
public final class FileHit {
    final FileObject file;
    final String path;
    final List<TextSearch.Match> matches;

    FileHit(FileObject file, String path, List<TextSearch.Match> matches) {
        this.file = file;
        this.path = path;
        this.matches = matches;
    }

    @Override
    public String toString() {
        // the folders are the nodes above it: name and number of matches
        return "<html><b>" + esc(file.getNameExt()) + "</b> &nbsp;<font color='" + muted() + "'>" + matches.size() + "</font>";
    }
}
