package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.structure.SyntaxColors;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QuickEditorTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static void press(QuickEditor e, int code) {
        Object key = e.text.getInputMap().get(KeyStroke.getKeyStroke(code, InputEvent.CTRL_DOWN_MASK));
        e.text.getActionMap().get(key).actionPerformed(new ActionEvent(e.text, 0, null));
    }

    @Test
    public void editUndoSaveWithColors() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        Path p = folder.newFile("A.java").toPath();
        Files.writeString(p, "class A {\r\n}\r\n");
        QuickEditor[] e = new QuickEditor[1];
        SwingUtilities.invokeAndWait(() -> {
            QuickEditor.setUpLook(true);
            try {
                e[0] = new QuickEditor(TextFile.read(p), true);
            } catch (java.io.IOException ex) {
                throw new AssertionError(ex);
            }
        });
        try {
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(e[0].saveButton.isEnabled());
                e[0].text.insert("// x\n", 0);
                assertTrue(e[0].getTitle().startsWith("\u25CF A.java"));
                press(e[0], KeyEvent.VK_Z);
                assertEquals("class A {\n}\n", e[0].text.getText());
                press(e[0], KeyEvent.VK_Y);
                press(e[0], KeyEvent.VK_S);
                assertFalse(e[0].saveButton.isEnabled());
            });
            assertEquals("// x\r\nclass A {\r\n}\r\n", Files.readString(p));
            Assume.assumeTrue("no grammars for this machine", SyntaxColors.of("", "A.java") != null);
            byte[] kinds = new byte[2];
            for (long end = System.currentTimeMillis() + 10_000; System.currentTimeMillis() < end && kinds[0] != SyntaxColors.COMMENT;) {
                Thread.sleep(20);
                SwingUtilities.invokeAndWait(() -> {
                    kinds[0] = e[0].text.kindAt(0);
                    kinds[1] = e[0].text.kindAt(5);
                });
            }
            assertEquals(SyntaxColors.COMMENT, kinds[0]);
            assertEquals(SyntaxColors.KEYWORD, kinds[1]);
        } finally {
            SwingUtilities.invokeAndWait(e[0]::dispose);
        }
    }

    /** Pictures of files for a look by eye: -Dquick.pictures=folder with files. */
    @Test
    public void pictures() throws Exception {
        Assume.assumeTrue(System.getenv("QUICK_PICTURES") != null);
        for (File f : new File(System.getenv("QUICK_PICTURES")).listFiles(x -> !x.getName().endsWith(".png"))) {
            for (boolean dark : new boolean[] {true, false}) {
                QuickEditor[] e = new QuickEditor[1];
                SwingUtilities.invokeAndWait(() -> {
                    System.setProperty(QuickEditor.USERDIR, System.getenv("APPDATA") + "/NetBeans/31");
                    System.setProperty(QuickEditor.NETBEANS, "x");
                    QuickEditor.setUpLook(dark);
                    try {
                        e[0] = new QuickEditor(TextFile.read(f.toPath()), dark);
                    } catch (java.io.IOException ex) {
                        throw new AssertionError(ex);
                    }
                    e[0].setVisible(true);
                });
                Thread.sleep(700);
                SwingUtilities.invokeAndWait(() -> {
                    BufferedImage img = new BufferedImage(e[0].getWidth(), e[0].getHeight(), BufferedImage.TYPE_INT_RGB);
                    e[0].paint(img.getGraphics());
                    try {
                        javax.imageio.ImageIO.write(img, "png", new File(f.getPath() + (dark ? "-dark" : "-light") + ".png"));
                    } catch (java.io.IOException ex) {
                        throw new AssertionError(ex);
                    }
                    e[0].dispose();
                });
            }
        }
    }
}
