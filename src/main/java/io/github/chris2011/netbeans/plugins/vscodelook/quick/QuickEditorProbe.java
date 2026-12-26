package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.EventQueue;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.JEditorPane;
import javax.swing.JList;
import org.netbeans.api.editor.fold.Fold;
import org.netbeans.api.editor.fold.FoldHierarchy;
import org.netbeans.editor.ext.ExtKit;

/**
 * Looks at the Quick Editor from inside its own program, for the E2E step: the arguments are the file, a Java class that
 * step writes, and a folder for the report and the pictures. Ends with 0 when all is as expected.
 */
public final class QuickEditorProbe {

    private static PrintStream report;
    private static int failed;

    private QuickEditorProbe() {
    }

    public static void main(String[] args) throws Exception {
        try {
            look(args);
        } catch (Exception | Error ex) {
            ex.printStackTrace(report);
            System.exit(1);
        }
    }

    private static void look(String[] args) throws Exception {
        long start = ProcessHandle.current().info().startInstant().get().toEpochMilli();
        File dir = new File(args[1]);
        report = new PrintStream(new File(dir, "probe.txt"), "UTF-8");
        System.setErr(report);
        QuickEditor.main(new String[] {args[0]});
        QuickEditor[] e = new QuickEditor[1];
        check("window", () -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof QuickEditor && w.isShowing()) {
                    e[0] = (QuickEditor) w;
                }
            }
            return e[0] != null;
        });
        if (e[0] == null) {
            System.exit(1);
        }
        EventQueue.invokeAndWait(() -> {
        });
        report.println("shown after " + (System.currentTimeMillis() - start) + " ms");
        JEditorPane text = e[0].text;
        String before = QuickCode.text(text.getDocument());
        check("colors", () -> QuickCode.of(text.getDocument()).isText(before.indexOf("//") + 3));
        report.println("colored after " + (System.currentTimeMillis() - start) + " ms");
        FoldHierarchy folds = FoldHierarchy.get(text);
        check("folds", () -> inClass(folds) != null);
        for (String side : new String[] {"GlyphGutter", "CodeFoldingSideBar", "EditorOutline"}) {
            check(side, () -> find(e[0], side) != null && find(e[0], side).getWidth() > 0);
        }
        picture(e[0], new File(dir, "open.png"));

        Fold method = inClass(folds);
        EventQueue.invokeLater(() -> folds.collapse(method));
        check("fold closes", method::isCollapsed);
        picture(e[0], new File(dir, "folded.png"));
        EventQueue.invokeLater(() -> folds.expand(method));

        int word = before.indexOf("bas;") + 3;
        EventQueue.invokeLater(() -> text.setCaretPosition(word));
        press(text, KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK, ' ');
        JList<?>[] list = new JList<?>[1];
        check("completion", () -> {
            for (Window w : Window.getWindows()) {
                Component c = w.isShowing() ? find(w, "CompletionJList") : null;
                list[0] = c instanceof JList ? (JList<?>) c : list[0];
            }
            Component c = list[0] != null ? list[0] : find(e[0].getLayeredPane(), "CompletionJList");
            list[0] = c instanceof JList ? (JList<?>) c : null;
            return list[0] != null && list[0].isShowing() && list[0].getModel().getSize() > 0;
        });
        picture(e[0], new File(dir, "completion.png"));
        press(text, KeyEvent.VK_ENTER, 0, '\n');
        check("completed", () -> QuickCode.text(text.getDocument()).contains("return baseSize;"));

        press(text, KeyEvent.VK_END, InputEvent.CTRL_DOWN_MASK, KeyEvent.CHAR_UNDEFINED);
        type(text, "void n() {\n");
        check("brackets and new line", () -> QuickCode.text(text.getDocument()).matches("(?s).*\nvoid n\\(\\) \\{\n[ \t]+\n\\}\n?"));
        String typed = QuickCode.text(text.getDocument());
        EventQueue.invokeLater(() -> {
            text.setCaretPosition(0);
            e[0].perform(ExtKit.toggleCommentAction);
        });
        check("line is a comment", () -> QuickCode.text(text.getDocument()).equals("//" + typed));
        EventQueue.invokeLater(() -> e[0].perform(ExtKit.toggleCommentAction));
        check("line is none", () -> QuickCode.text(text.getDocument()).equals(typed));
        EventQueue.invokeLater(() -> e[0].perform(ExtKit.gotoAction));
        check("go to line", () -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof Dialog && w.isShowing()) {
                    w.dispose();
                    return true;
                }
            }
            return false;
        });
        check("modified", () -> e[0].saveButton.isEnabled());
        press(text, KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK, 's');
        check("saved", () -> !e[0].saveButton.isEnabled() && read(args[0]).contains("return baseSize;"));
        check("undo", () -> {
            press(text, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK, 'z');
            return QuickCode.text(text.getDocument()).equals(before);
        });
        press(text, KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK, 'f');
        check("find bar", () -> find(e[0], "SearchBar") != null && find(e[0], "SearchBar").isShowing());
        picture(e[0], new File(dir, "find.png"));
        report.println(failed + " failed");
        report.close();
        System.exit(failed == 0 ? 0 : 1);
    }

    /** The first fold in the one of the class. */
    private static Fold inClass(FoldHierarchy folds) {
        for (int i = 0; i < folds.getRootFold().getFoldCount(); i++) {
            if (folds.getRootFold().getFold(i).getFoldCount() > 0) {
                return folds.getRootFold().getFold(i).getFold(0);
            }
        }
        return null;
    }

    private static String read(String file) {
        try {
            return Files.readString(Path.of(file));
        } catch (java.io.IOException ex) {
            return "";
        }
    }

    private static void check(String what, BooleanSupplier ok) throws Exception {
        boolean[] is = {false};
        for (long end = System.currentTimeMillis() + 8000; !is[0] && System.currentTimeMillis() < end; Thread.sleep(20)) {
            EventQueue.invokeAndWait(() -> is[0] = ok.getAsBoolean());
        }
        failed += is[0] ? 0 : 1;
        report.println((is[0] ? "ok " : "FAILED ") + what);
    }

    private static void press(Component c, int code, int modifiers, char typed) {
        Runnable r = () -> {
            c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), modifiers, code, typed));
            if (modifiers == 0 && typed != KeyEvent.CHAR_UNDEFINED) {
                c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, typed));
            }
            c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), modifiers, code, typed));
        };
        if (EventQueue.isDispatchThread()) {
            r.run();
        } else {
            EventQueue.invokeLater(r);
        }
    }

    private static void type(Component c, String text) {
        for (char k : text.toCharArray()) {
            press(c, KeyEvent.getExtendedKeyCodeForChar(k), 0, k);
        }
    }

    /** By the simple name of its class. */
    private static Component find(Container in, String name) {
        for (Component c : in.getComponents()) {
            if (c.getClass().getSimpleName().equals(name)) {
                return c;
            }
            Component below = c instanceof Container ? find((Container) c, name) : null;
            if (below != null) {
                return below;
            }
        }
        return null;
    }

    private static void picture(QuickEditor e, File file) throws Exception {
        Thread.sleep(600); // the outline is painted in parts
        EventQueue.invokeAndWait(() -> {
            BufferedImage img = new BufferedImage(e.getWidth(), e.getHeight(), BufferedImage.TYPE_INT_RGB);
            e.paint(img.getGraphics());
            for (Window w : Window.getWindows()) {
                if (w != e && w.isShowing()) {
                    w.paint(img.getGraphics().create(w.getX() - e.getX(), w.getY() - e.getY(), w.getWidth(), w.getHeight()));
                }
            }
            try {
                ImageIO.write(img, "png", file);
            } catch (java.io.IOException ex) {
                ex.printStackTrace(report);
            }
        });
    }
}
