package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.stream.Collectors;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/** The first lines of the blocks at the top of an editor. */
public class EditorStickyTest {

    private static final String JAVA = "class A {\n\n    /**\n     * Text.\n     */\n    @Deprecated\n    void one(int a,\n            int b) {\n"
            + "        // note\n        if (a > b) {\n            go();\n        } else {\n            stop();\n        }\n    }\n\n"
            + "    void two() {\n        end();\n    }\n}\n";
    private static final String CS = "class A\n{\n    void One()\n    {\n#if DEBUG\n        Log(1);\n#endif\n    }\n}\n";

    private static String heads(String text, String place) {
        String[] lines = text.split("\n", -1);
        return new BlockLines(text).heads((int) text.substring(0, text.indexOf(place)).chars().filter(c -> c == '\n').count())
                .stream().map(i -> lines[i].strip()).collect(Collectors.joining(" | "));
    }

    @Test
    public void blocksOfALine() {
        assertEquals("class A { | void one(int a, | if (a > b) {", heads(JAVA, "go()"));
        assertEquals("class A { | void one(int a, | } else {", heads(JAVA, "stop()"));
        assertEquals("a comment", "class A { | void one(int a,", heads(JAVA, "// note"));
        assertEquals("a comment between methods", "class A {", heads(JAVA, "* Text"));
        assertEquals("its own line", "class A { | void two() {", heads(JAVA, "void two"));
        assertEquals("class A | void One()", heads(CS, "Log(1)"));
        assertEquals("on the brace", "class A | void One()", heads(CS, "{\n#if"));
        assertEquals("def a(): | if x:", heads("def a():\n    if x:\n        go()\n", "go"));
        assertEquals("<a> | <b>", heads("<a>\n  <!-- <x>\n y -->\n  <b>\n    c\n  </b>\n</a>\n", "c\n"));
        assertEquals("#main { | a {", heads("#main {\n  a {\n    b: c;\n  }\n}\n", "b:"));
        assertEquals("", heads("", ""));
        BlockLines java = new BlockLines(JAVA);
        assertEquals("with the closing brace", 14, java.end(6));
        assertEquals(19, java.end(0));
        assertEquals("the else ends the if", 11, java.end(9));
        assertEquals(7, new BlockLines(CS).end(2));
        assertEquals("a last block without an end", 2, new BlockLines("a:\n b:\n  c").end(0));
    }

    @Test
    public void staysAtTheTopAndGoesThere() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        StringBuilder text = new StringBuilder("class A {\n    void one() {\n");
        for (int i = 0; i < 60; i++) {
            text.append("        go(").append(i).append(");\n");
        }
        text.append("    }\n    void two() {\n");
        text.append("        end();\n".repeat(60)).append("    }\n}\n");
        JTextArea editor = new JTextArea(text.toString());
        JFrame frame = new JFrame();
        try {
            edt(() -> {
                EditorSticky.attach(editor);
                frame.add(new JScrollPane(editor));
                frame.setSize(500, 400);
                frame.setVisible(true);
                return null;
            });
            int row = edt(() -> editor.getFontMetrics(editor.getFont()).getHeight());
            assertEquals("at the top nothing", List.of(), at(editor, 0));
            assertEquals("from the first pixel on", List.of("class A {", "void one() {"), waitFor(editor, 1, 2));
            assertEquals(List.of("class A {", "void one() {"), at(editor, 20 * row));
            assertEquals("the end of one below the class", List.of("class A {"), at(editor, 62 * row + 1).subList(0, 1));
            assertEquals(List.of("class A {", "void two() {"), at(editor, 80 * row));

            // a click goes to the line of the method
            edt(() -> {
                Component sticky = editor.getComponent(0);
                sticky.dispatchEvent(new MouseEvent(sticky, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, 5, row + 2, 1,
                        false, MouseEvent.BUTTON1));
                return null;
            });
            assertEquals(text.indexOf("void two"), (int) edt(editor::getCaretPosition));
            assertEquals("the line is where it was", 63 * row - row, (int) edt(() -> editor.getVisibleRect().y));

            // the cursor below the lines comes into the open
            at(editor, 20 * row);
            edt(() -> {
                editor.setCaretPosition(text.indexOf("go(18)")); // line 20, the first of the view
                return null;
            });
            edt(() -> null);
            int caret = edt(() -> editor.modelToView2D(editor.getCaretPosition()).getBounds().y - editor.getVisibleRect().y);
            assertTrue("cursor at " + caret, caret >= 2 * row);

            Settings.prefs().putBoolean(EditorSticky.KEY, false);
            long end = System.currentTimeMillis() + 5000; // preferences tell their listeners in the background
            while (System.currentTimeMillis() < end && !at(editor, 20 * row).isEmpty()) {
                Thread.sleep(30);
            }
            assertEquals("off", List.of(), at(editor, 20 * row));
        } finally {
            Settings.prefs().remove(EditorSticky.KEY);
            edt(() -> {
                frame.dispose();
                return null;
            });
        }
    }

    private static List<String> waitFor(JTextArea editor, int y, int lines) throws Exception {
        long end = System.currentTimeMillis() + 5000; // the text is read in the background
        while (System.currentTimeMillis() < end && at(editor, y).size() < lines) {
            Thread.sleep(30);
        }
        return at(editor, y);
    }

    private static List<String> at(JTextArea editor, int y) throws Exception {
        return edt(() -> {
            ((javax.swing.JViewport) editor.getParent()).setViewPosition(new Point(0, y));
            return EditorSticky.shown(editor);
        });
    }

    private static <T> T edt(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<>(c);
        SwingUtilities.invokeAndWait(t);
        return t.get();
    }
}
