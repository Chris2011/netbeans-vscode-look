package io.github.chris2011.netbeans.plugins.vscodelook.search;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.text.BadLocationException;
import javax.swing.text.StyledDocument;
import org.netbeans.api.queries.FileEncodingQuery;
import org.openide.cookies.EditorCookie;
import org.openide.filesystems.FileLock;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;
import org.openide.text.NbDocument;

/**
 * Replace for the Search view (SPEC.md 2.4): the same pattern as the search, the replacement literal or (with the
 * regex option) with group references like {@code $1}. A file open in an editor is changed in its document (undo
 * works, the editor shows it unsaved, as in VS Code); other files are written with their project encoding.
 */
public final class TextReplace {

    private TextReplace() {
    }

    /** Replacement text for {@link Matcher#replaceAll}: literal unless regex. */
    public static String replacement(String text, boolean regex) {
        return regex ? text : Matcher.quoteReplacement(text);
    }

    public static String apply(Pattern pattern, String content, String replacement, boolean regex) {
        return pattern.matcher(content).replaceAll(replacement(replacement, regex));
    }

    public static int count(Pattern pattern, String content) {
        Matcher m = pattern.matcher(content);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    /** Replaces every match in the file; returns the number of replacements. */
    public static int replaceIn(FileObject file, Pattern pattern, String replacement, boolean regex) throws IOException {
        StyledDocument doc = openDocument(file);
        if (doc != null) {
            int[] n = {0};
            BadLocationException[] failed = {null};
            try {
                NbDocument.runAtomicAsUser(doc, () -> {
                    try {
                        String text = doc.getText(0, doc.getLength());
                        n[0] = count(pattern, text);
                        if (n[0] > 0) {
                            String out = apply(pattern, text, replacement, regex);
                            doc.remove(0, doc.getLength());
                            doc.insertString(0, out, null);
                        }
                    } catch (BadLocationException ex) {
                        failed[0] = ex;
                    }
                });
            } catch (BadLocationException ex) { // a guarded (read-only) part of the document
                throw new IOException(ex);
            }
            if (failed[0] != null) {
                throw new IOException(failed[0]);
            }
            return n[0];
        }
        Charset cs = FileEncodingQuery.getEncoding(file);
        String text = file.asText(cs.name());
        int n = count(pattern, text);
        if (n > 0) {
            String out = apply(pattern, text, replacement, regex);
            FileLock lock = file.lock();
            try (OutputStream os = file.getOutputStream(lock)) {
                os.write(out.getBytes(cs));
            } finally {
                lock.releaseLock();
            }
        }
        return n;
    }

    /** The document of the file if it is open in an editor, else null. */
    private static StyledDocument openDocument(FileObject file) {
        try {
            EditorCookie ec = DataObject.find(file).getLookup().lookup(EditorCookie.class);
            return ec == null ? null : ec.getDocument();
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }
}
