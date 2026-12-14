package io.github.chris2011.netbeans.plugins.vscodelook.search;

import static org.junit.Assert.assertEquals;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.Test;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** Replace (SPEC.md 2.4): literal by default, group references with the regex option, files written in place. */
public class TextReplaceTest {

    @Test
    public void literalReplacementKeepsDollarAndBackslash() {
        Pattern p = TextSearch.compile("price", false, false, false);
        assertEquals("cost $1\\x cost $1\\x", TextReplace.apply(p, "price Price", "cost $1\\x", false));
    }

    @Test
    public void regexReplacementUsesGroups() {
        Pattern p = TextSearch.compile("(\\w+)@(\\w+)", true, false, true);
        assertEquals("example.com at user", TextReplace.apply(p, "user@example", "$2.com at $1", true));
        assertEquals(2, TextReplace.count(TextSearch.compile("o", true, false, false), "foo"));
    }

    @Test
    public void replaceInFileWritesAndCounts() throws Exception {
        FileObject root = FileUtil.createMemoryFileSystem().getRoot();
        FileObject f = root.createData("a.txt");
        try (OutputStream out = f.getOutputStream()) {
            out.write("old one, OLD two, old three".getBytes(StandardCharsets.UTF_8));
        }
        int n = TextReplace.replaceIn(f, TextSearch.compile("old", false, true, false), "new", false);
        assertEquals(3, n);
        assertEquals("new one, new two, new three", f.asText("UTF-8"));
    }
}
