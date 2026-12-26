package io.github.chris2011.netbeans.plugins.vscodelook.startup;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class LanguagesAtStartTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void onlyAnotherContentIsAnotherState() throws Exception {
        Path grammar = Files.writeString(folder.getRoot().toPath().resolve("abap.json"), "{\"scopeName\":\"source.abap\"}");
        String languages = "[{\"id\":\"abap\",\"syntaxGrammar\":\"" + grammar.toString().replace('\\', '/') + "\"}]";
        String state = LanguagesAtStart.state(languages, "31");

        Files.writeString(grammar, "{\"scopeName\":\"source.abap\"}"); // a plugin copies its grammars at every start
        assertEquals(state, LanguagesAtStart.state(languages, "31"));

        assertEquals("NetBeans writes the list in another order", state, LanguagesAtStart.state(
                languages.replace("[{", "[{\"debugger\": false, \"icon\": \"\", ").replace("\"id\":\"abap\",", "")
                        .replace("}]", ",\"id\":\"abap\"}]"), "31"));

        assertNotEquals(state, LanguagesAtStart.state(languages, "32"));
        assertNotEquals(state, LanguagesAtStart.state(languages.replace("abap\",", "abc\","), "31"));
        Files.writeString(grammar, "{\"scopeName\":\"source.other\"}");
        assertNotEquals(state, LanguagesAtStart.state(languages, "31"));
        Files.delete(grammar);
        assertNotEquals(state, LanguagesAtStart.state(languages, "31"));
    }
}
