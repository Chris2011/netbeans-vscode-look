package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VcsNameNodeTest {

    private static final String LABEL = "<font color=\"#8c8c8c\"> [main \u2191\u0032]</font>";

    /** The label goes behind the real name once, whatever HTML the name has; no label keeps the name. */
    @Test
    public void labelGoesBehindTheNameOnce() {
        String annotated = "\u0001name\u0001" + LABEL;
        assertEquals("vscode-look" + LABEL, VcsNameNode.label("vscode-look", annotated));
        assertEquals("<i>a &lt; b</i>" + LABEL, VcsNameNode.label("<i>a &lt; b</i>", annotated));
        assertEquals("vscode-look" + LABEL, VcsNameNode.label("vscode-look" + LABEL, annotated));
        assertEquals("vscode-look", VcsNameNode.label("vscode-look", null));
        assertEquals("vscode-look", VcsNameNode.label("vscode-look", "\u0001name\u0001"));
    }
}
