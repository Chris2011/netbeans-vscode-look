package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import javax.swing.text.PlainDocument;
import org.junit.After;
import org.junit.Test;

/** The part in focus and the dim color. */
public class FocusModeTest {

    @After
    public void tearDown() {
        Settings.prefs().remove(FocusMode.COLOR);
    }

    @Test
    public void thePartIsWholeLines() throws Exception {
        PlainDocument doc = new PlainDocument();
        doc.insertString(0, "class A {\n    void m() {\n        x();\n    }\n}\n", null);
        int open = doc.getText(0, doc.getLength()).indexOf("{", 10);
        int close = doc.getText(0, doc.getLength()).indexOf("}") + 1;
        int[] part = FocusMode.wholeLines(doc, open, close);
        assertEquals("    void m() {\n        x();\n    }\n", doc.getText(part[0], part[1] - part[0]));
        assertArrayEquals("the last line", new int[] {doc.getLength() - 2, doc.getLength()}, FocusMode.wholeLines(doc, doc.getLength() - 2, doc.getLength()));
    }

    @Test
    public void dimColor() {
        assertEquals("between text and background", new Color(0x74, 0x74, 0x74), Colors.mix(Color.WHITE, new Color(0x1F, 0x1F, 0x1F), 0.38));
        assertEquals("without an own color", Colors.mix(Color.WHITE, Color.BLACK, 0.38), FocusMode.color(Color.WHITE, Color.BLACK));
        Settings.prefs().put(FocusMode.COLOR, "#123456");
        assertEquals(new Color(0x12, 0x34, 0x56), FocusMode.color(Color.WHITE, Color.BLACK));
        Settings.prefs().put(FocusMode.COLOR, "abcdef");
        assertEquals(new Color(0xAB, 0xCD, 0xEF), FocusMode.color(Color.WHITE, Color.BLACK));
        Settings.prefs().put(FocusMode.COLOR, "red");
        assertEquals("not a color: made from the editor", Colors.mix(Color.WHITE, Color.BLACK, 0.38), FocusMode.color(Color.WHITE, Color.BLACK));
    }
}
