package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The block at the cursor in languages without folds. */
public class BlocksTest {

    private static final String GO = "package main\n\nimport \"fmt\"\n\nfunc one() {\n\tfmt.Println(1)\n}\n\n"
            + "func two(n int) int {\n\tif n > 1 {\n\t\tn--\n\t}\n\n\treturn n\n}\n";
    private static final String CS = "namespace Demo\n{\n    class A\n    {\n        void One()\n        {\n#if DEBUG\n            Log(1);\n#endif\n"
            + "            Run();\n        }\n\n        void Two()\n        {\n            Log(2);\n        }\n    }\n}\n";

    private static String at(String text, String place) {
        int[] b = Blocks.around(text, text.indexOf(place));
        return b == null ? null : text.substring(b[0], b[1]);
    }

    @Test
    public void go() {
        assertEquals("func one() {\n\tfmt.Println(1)\n}\n", at(GO, "Println"));
        assertEquals("on its first line", "func one() {\n\tfmt.Println(1)\n}\n", at(GO, "func one"));
        String two = GO.substring(GO.indexOf("func two"));
        assertEquals(two, at(GO, "return"));
        assertEquals("the empty line in it", two, at(GO, "\n\treturn"));
        assertEquals("on its last line", two, GO.substring(Blocks.around(GO, GO.length() - 2)[0]));
        assertEquals("the inner one", "\tif n > 1 {\n\t\tn--\n\t}\n", at(GO, "n--"));
        assertEquals("in no block", null, at(GO, "import"));
        assertEquals(null, Blocks.around("", 0));
    }

    @Test
    public void braceOnItsOwnLine() {
        String one = "        void One()\n        {\n#if DEBUG\n            Log(1);\n#endif\n            Run();\n        }\n";
        for (String place : new String[] {"void One", "Log(1)", "Run()", "#endif"}) {
            assertEquals(place, one, at(CS, place));
        }
        assertEquals("        void Two()\n        {\n            Log(2);\n        }\n", at(CS, "Log(2)"));
        assertEquals("on the brace", one, CS.substring(Blocks.around(CS, CS.indexOf("{\n#if"))[0], Blocks.around(CS, CS.indexOf("{\n#if"))[1]));
    }

    @Test
    public void withoutBraces() {
        String py = "import os\n\ndef a(x):\n    if x:\n        go()\n    return x\n\ndef b():\n    pass\n";
        assertEquals("def a(x):\n    if x:\n        go()\n    return x\n", at(py, "return"));
        assertEquals("def b():\n    pass\n", at(py, "pass"));
        assertEquals("a call named end closes nothing", "def c():\n    go()\n    end()\n", at("def c():\n    go()\n    end()\n", "end"));
        assertEquals("def a\n  b\nend\n", at("x = 1\ndef a\n  b\nend\ny = 2\n", "b\n"));
    }
}
