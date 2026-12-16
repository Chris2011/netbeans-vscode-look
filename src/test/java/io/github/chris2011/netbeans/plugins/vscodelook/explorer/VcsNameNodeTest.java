package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    /** NetBeans' label counts only when it is there and names the branch; else the node shows the branch itself. */
    @Test
    public void labelIsUsedOnlyForTheCurrentBranch() {
        assertEquals("[main \u2191\u0032]", VcsNameNode.text("\u0001name\u0001" + LABEL));
        assertEquals("[main]", VcsNameNode.text("<font color=\"#1\">\u0001name\u0001</font><font color=\"#2\"> [main]</font>"));
        assertEquals("", VcsNameNode.text("\u0001name\u0001"));
        assertEquals("", VcsNameNode.text(null));
        assertTrue(VcsNameNode.isFor("[main \u2191\u0032]", "main"));
        assertTrue("another versioning system", VcsNameNode.isFor("[default]", ""));
        assertTrue("a tag", VcsNameNode.isFor("[v1.0]", "0a1b2c3"));
        assertFalse("after a checkout", VcsNameNode.isFor("[main]", "develop"));
        assertFalse("before the first commit", VcsNameNode.isFor("[0000000...]", "main"));
        assertFalse("not there yet", VcsNameNode.isFor("", "main"));
    }
}
