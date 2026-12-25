package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class TerminalLinksTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    /** The link at the text "@" stands before, as "its text>target:line:column". */
    private String at(String marked) {
        int at = marked.indexOf('@');
        String line = marked.substring(0, at) + marked.substring(at + 1);
        TerminalLinks.Link l = TerminalLinks.at(line, at, List.of(folder.getRoot()));
        return l == null ? null : line.substring(l.start(), l.end()) + ">" + (l.web() != null ? l.web().toString()
                : folder.getRoot().toPath().relativize(l.file().toPath()).toString().replace('\\', '/') + ":" + l.line() + ":" + l.column());
    }

    @Test
    public void webAddresses() {
        assertEquals("http://localhost:4200/>http://localhost:4200/", at("Local: http://loc@alhost:4200/"));
        assertEquals("https://x.org/a_(b)?q=1>https://x.org/a_(b)?q=1", at("(see https://x.@org/a_(b)?q=1)."));
        assertNull(at("@see https://x.org"));
        assertNull(TerminalLinks.uri("javascript:alert(1)", 0, 1));
        assertNull(TerminalLinks.uri("file://server/share/x", 0, 1));
    }

    @Test
    public void files() throws Exception {
        File src = folder.newFolder("my project", "src");
        Files.writeString(new File(src, "App.java").toPath(), "");
        Files.writeString(new File(folder.getRoot(), "main.py").toPath(), "");
        Files.writeString(new File(src.getParentFile(), "pom.xml").toPath(), "");
        assertEquals("main.py>main.py:0:0", at("modified:   ma@in.py"));
        assertEquals("main.py:12:5>main.py:12:5", at("ma@in.py:12:5: error"));
        assertEquals("main.py(3,4)>main.py:3:4", at("main@.py(3,4): error"));
        assertEquals("main.py\", line 7>main.py:7:0", at("  File \"main@.py\", line 7, in x"));
        assertEquals("b/main.py>main.py:0:0", at("+++ b/m@ain.py"));
        assertEquals("main.py>main.py:0:0", at("Look at mai@n.py."));
        assertNull(at("no@thing.py:3"));
        assertNull(at("my pro@ject"));
        String app = new File(src, "App.java").getPath();
        Assume.assumeTrue(TerminalProfiles.isWindows());
        assertEquals("spaces in the path", app + ":490>my project/src/App.java:490:0", at("e: " + app.replace("App.java", "A@pp.java") + ":490: Warnung: [x] y"));
        assertEquals("on its first word", app + ":490>my project/src/App.java:490:0", at("@" + app + ":490: Warnung"));
        assertNull("another computer is not asked", at("\\\\ser@ver\\share\\x.txt"));
    }

    @Test
    public void folderOfThePrompt() {
        Assume.assumeTrue(TerminalProfiles.isWindows());
        String dir = folder.getRoot().getPath();
        assertEquals(folder.getRoot(), TerminalLinks.promptFolder(dir + ">git status"));
        assertEquals(folder.getRoot(), TerminalLinks.promptFolder("PS " + dir + "> "));
        assertEquals(folder.getRoot(), TerminalLinks.promptFolder("me@pc MINGW64 /" + dir.charAt(0) + dir.substring(2).replace('\\', '/') + " (main)"));
        assertNull(TerminalLinks.promptFolder(dir + "\\nothing>"));
        assertNull(TerminalLinks.promptFolder("a > b"));
    }
}
