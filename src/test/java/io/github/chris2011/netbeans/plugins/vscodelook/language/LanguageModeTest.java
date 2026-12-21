package io.github.chris2011.netbeans.plugins.vscodelook.language;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import javax.swing.text.PlainDocument;
import org.junit.Test;

/** The language mode of one document: switch, back to its own type, names and the list filter. */
public class LanguageModeTest {

    @Test
    public void switchesTheDocumentAndBackToItsOwnType() {
        PlainDocument doc = new PlainDocument();
        doc.putProperty(LanguageMode.MIME, "text/markdown");
        LanguageMode.set(doc, "text/html");
        assertEquals("text/html", LanguageMode.mime(doc));
        assertEquals("text/markdown", LanguageMode.own(doc));
        LanguageMode.set(doc, "text/x-java");
        assertEquals("the first type stays the own one", "text/markdown", LanguageMode.own(doc));
        LanguageMode.set(doc, "text/markdown");
        assertEquals("text/markdown", LanguageMode.mime(doc));
        assertNull("nothing kept after going back", doc.getProperty(LanguageMode.OWN));
    }

    @Test
    public void namesFromTheType() {
        assertEquals("Plain Text", LanguageMode.name("text/plain"));
        assertEquals("Java", LanguageMode.pretty("text/x-java"));
        assertEquals("Markdown", LanguageMode.pretty("text/markdown"));
        assertEquals("MD", LanguageMode.pretty("text/x-ext-md"));
        assertEquals("HTML", LanguageMode.pretty("text/html"));
        assertEquals("JSON", LanguageMode.pretty("text/x-json"));
    }

    @Test
    public void filterByNameOrType() {
        List<LanguageMode.Lang> all = List.of(new LanguageMode.Lang("text/html", "HTML"),
                new LanguageMode.Lang("text/x-java", "Java"), new LanguageMode.Lang("text/markdown", "Markdown"));
        assertEquals(List.of(all.get(0)), LanguageMode.filter(all, "htm"));
        assertEquals(List.of(all.get(1)), LanguageMode.filter(all, "x-ja"));
        assertEquals(all, LanguageMode.filter(all, " "));
        List<LanguageMode.Lang> many = List.of(new LanguageMode.Lang("text/x-ext-cshtml", "CSHTML"),
                new LanguageMode.Lang("text/html", "HTML"), new LanguageMode.Lang("text/xhtml", "XHTML"),
                new LanguageMode.Lang("text/x-htmlish", "Other"));
        assertEquals("the name as typed first, then inside, then the type", List.of(many.get(1), many.get(0), many.get(2),
                many.get(3)), LanguageMode.filter(many, "html"));
    }
}
