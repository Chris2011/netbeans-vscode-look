package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.common.FileIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.StyledText;
import java.util.List;
import org.openide.filesystems.FileObject;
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

    /** Name and number of matches; the folders are the nodes above it. */
    void show(StyledText cell, boolean selected) {
        cell.clear(FileIcons.of(new java.io.File(file.getNameExt()))).add(file.getNameExt(), null, true)
                .add("  " + matches.size(), selected ? null : SearchView.mutedColor(), false);
    }

    @Override
    public String toString() {
        return file.getNameExt() + "  " + matches.size();
    }
}
