package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import org.junit.Assume;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** One set of rules colors all languages: a sample of each family. */
public class SyntaxColorsTest {

    /** The kinds as letters: comment, string, number, keyword, type, function, field, - text. */
    private static String kinds(String file, String text) {
        Assume.assumeTrue("no grammars for this machine", Grammars.of(file) != null);
        StringBuilder s = new StringBuilder();
        for (byte b : SyntaxColors.of(text, file)) {
            s.append("-csnktfa".charAt(b));
        }
        return s.toString();
    }

    private static void check(String file, String text, String kinds) {
        assertEquals(file + ": " + text, kinds, kinds(file, text));
    }

    @Test
    public void languages() {
        check("A.java", "class Foo { int go() { return 12; } } // x", "kkkkk-ttt---kkk-ff-----kkkkkk-nn------cccc");
        check("a.js", "const a = b.call('x', `y${z}`);", "kkkkk-------ffff-sss--ss----s--");
        check("a.json", "{\"key\": [\"v\", 1, true]}", "-aaaaa---sss--n--kkkk--");
        check("a.yaml", "key: value # x", "aaa--sssss-ccc");
        check("a.html", "<p class=\"x\"><script>let a = 1</script>", "-k-aaaaa-sss--kkkkkk-kkk-----n--kkkkkk-");
        check("a.xml", "<a b=\"c\"/><!-- x -->", "-k-a-sss--cccccccccc");
        check("a.css", "p { color: #fff; } /* x */", "k---aaaaa--nnnn----ccccccc");
        check("a.py", "def go(a): return 'x' # y", "kkk-ff-----kkkkkk-sss-ccc");
    }

    @Test
    public void everyGrammarAndDeepTreesWork() {
        for (String e : Grammars.extensions()) {
            Assume.assumeTrue(Grammars.of("a." + e) != null);
            String text = "x = 1\n# a\n<a b='c'>d</a>";
            assertEquals(e, text.length(), SyntaxColors.of(text, "a." + e).length);
        }
        assertTrue(kinds("A.java", "class A { int a = 1" + "+1".repeat(20_000) + "; }").endsWith("n---"));
        assertNull(SyntaxColors.of("x", "a.unknown"));
    }
}
