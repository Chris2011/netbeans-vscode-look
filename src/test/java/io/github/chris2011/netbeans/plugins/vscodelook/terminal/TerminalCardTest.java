package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** What the card of a terminal says: the command line and whether the shell sends prompt marks. */
public class TerminalCardTest {

    @Test
    public void commandLineQuotesArgumentsWithSpaces() {
        assertEquals("C:\\WINDOWS\\System32\\cmd.exe", TerminalSession.commandLine(List.of("C:\\WINDOWS\\System32\\cmd.exe")));
        assertEquals("\"C:\\Program Files\\Git\\bin\\bash.exe\" --login -i",
                TerminalSession.commandLine(List.of("C:\\Program Files\\Git\\bin\\bash.exe", "--login", "-i")));
    }

    @Test
    public void promptMarksAreShellIntegration() {
        assertTrue("VS Code's", TerminalSession.Connector.marks("x\u001b]633;A\u0007PS C:\\>"));
        assertTrue("FinalTerm's", TerminalSession.Connector.marks("\u001b]133;B\u0007"));
        assertFalse("a title is not", TerminalSession.Connector.marks("\u001b]0;cmd\u0007C:\\>"));
    }
}
