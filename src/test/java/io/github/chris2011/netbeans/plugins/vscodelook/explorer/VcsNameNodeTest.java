package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VcsNameNodeTest {

    /** A plain display name with an HTML label is cut before the tags; plain names stay as they are. */
    @Test
    public void plainNameDropsAnHtmlLabel() {
        assertEquals("vscode-look", VcsNameNode.plainName("vscode-look<font color=\"#ffffff\"> [main]</font>"));
        assertEquals("vscode-look", VcsNameNode.plainName("vscode-look"));
        assertEquals("a < b", VcsNameNode.plainName("a < b"));
        assertEquals("<b>", VcsNameNode.plainName("<b>"));
    }
}
