package io.github.chris2011.netbeans.plugins.vscodelook.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class TextSearchTest {

    private static final String TEXT = "class Foo {\r\n  int foo = 1; // FOO\n  String food;\n}";

    private static List<TextSearch.Match> find(String q, boolean matchCase, boolean word, boolean regex) {
        return TextSearch.find(TextSearch.compile(q, matchCase, word, regex), TEXT, 100);
    }

    @Test
    public void ignoresCaseByDefaultAndReportsLineAndColumn() {
        List<TextSearch.Match> hits = find("foo", false, false, false);
        assertEquals(4, hits.size());
        assertEquals(1, hits.get(0).line);
        assertEquals(6, hits.get(0).column);
        assertEquals("class Foo {", hits.get(0).text);
        assertEquals(2, hits.get(1).line);
        assertEquals(3, hits.get(3).line);
    }

    @Test
    public void matchCaseWholeWordAndRegex() {
        assertEquals(2, find("foo", true, false, false).size());
        assertEquals("whole word skips 'food'", 3, find("foo", false, true, false).size());
        assertEquals(2, find("in?t|Str\\w+", true, false, true).size());
        assertEquals("special chars are literal without regex", 0, find("f.o", false, false, false).size());
        assertNull("broken regex", TextSearch.compile("(", false, false, true));
        assertNull("empty query", TextSearch.compile("", false, false, false));
    }

    @Test
    public void includeAndExcludeGlobs() {
        assertTrue(TextSearch.included("app", "src/a/B.java", "", ""));
        assertTrue(TextSearch.included("app", "src/a/B.java", "*.java", ""));
        assertFalse(TextSearch.included("app", "src/a/B.xml", "*.java, *.kt", ""));
        assertTrue(TextSearch.included("app", "src/a/B.java", "src/**", ""));
        assertFalse(TextSearch.included("app", "target/gen/B.java", "", "target"));
        assertFalse(TextSearch.included("app", "web/node_modules/x/i.js", "", "node_modules/**"));
        assertFalse(TextSearch.included("app", "src/a/B.min.js", "*.js", "*.min.js"));
    }

    /** "./project/folder" (Find... on a folder) starts at that project, not at a folder of the same name elsewhere. */
    @Test
    public void includedFromProjectFolder() {
        assertTrue(TextSearch.included("app", "src/a/B.java", "./app", ""));
        assertTrue(TextSearch.included("app", "src/a/B.java", "./app/src", ""));
        assertTrue(TextSearch.included("app", "src/a/B.java", "./other, ./app/src/a/B.java", ""));
        assertTrue(TextSearch.included("app", "src/a/B.java", "./app/**/*.java", ""));
        assertTrue(TextSearch.included("app", "src [1]/B.java", "./app/src [1]", ""));
        assertTrue(TextSearch.included("a,b", "src/B.java", "./a?b/src", ""));
        assertFalse(TextSearch.included("lib", "src/a/B.java", "./app", ""));
        assertFalse(TextSearch.included("app", "web/src/B.java", "./app/src", ""));
        assertFalse(TextSearch.included("app", "src2/B.java", "./app/src", ""));
        assertFalse(TextSearch.included("app", "src/a/B.java", "", "./app/src/a"));
    }

    /** The look at the bytes never loses a match, whatever the encoding or the kind of search. */
    @Test
    public void quickLookLosesNoMatch() {
        byte[] utf8 = "Grüße\nimport java.util.List;".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(TextSearch.mayMatch(utf8, TextSearch.compile("IMPORT", false, false, false)));
        assertFalse(TextSearch.mayMatch(utf8, TextSearch.compile("IMPORT", true, false, false)));
        assertFalse(TextSearch.mayMatch(utf8, TextSearch.compile("package", false, false, false)));
        assertTrue("not ASCII: decoded properly", TextSearch.mayMatch(utf8, TextSearch.compile("grüße", false, false, false)));
        assertTrue("whole word", TextSearch.mayMatch(utf8, TextSearch.compile("package", false, true, false)));
        assertTrue("regular expression", TextSearch.mayMatch(utf8, TextSearch.compile("pack.*", false, false, true)));
        assertTrue("with \\E inside", TextSearch.mayMatch(utf8, TextSearch.compile("a\\Eb", false, false, false)));
    }

    @Test
    public void binaryDetection() {
        assertTrue(TextSearch.looksBinary(new byte[] {'P', 'K', 0, 3}));
        assertFalse(TextSearch.looksBinary("plain text".getBytes()));
    }
}
