package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.language.LanguageMode;
import io.github.chris2011.netbeans.plugins.vscodelook.language.LanguagePicker;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.ListModel;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.netbeans.api.editor.completion.Completion;
import org.netbeans.api.lexer.TokenHierarchy;
import org.netbeans.api.lexer.TokenSequence;
import org.netbeans.spi.editor.completion.CompletionItem;
import org.openide.cookies.EditorCookie;
import org.openide.cookies.OpenCookie;
import org.openide.cookies.SaveCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.WindowManager;

/** Change Language Mode (SPEC.md 2z): a Markdown file as HTML, without closing it; another Markdown file stays. */
final class LanguageSteps extends E2ESupport {

    /** The language the lexer gives the whole document. */
    private static String lexed(Document doc) {
        String[] out = {"none"};
        doc.render(() -> {
            TokenSequence<?> ts = TokenHierarchy.get(doc).tokenSequence();
            out[0] = ts == null ? "none" : ts.language().mimeType();
        });
        return out[0];
    }

    /** Painting failed: NetBeans' Markdown grammar has a pattern its regex library rejects (TextMate, Markdown only). */
    private static int failedPaints;

    /** Colors in the painted editor. */
    private static Set<Integer> colors(JTextComponent editor) {
        try {
            return paintedColors(editor);
        } catch (RuntimeException e) {
            failedPaints++;
            return new TreeSet<>();
        }
    }

    private static Set<Integer> paintedColors(JTextComponent editor) {
        BufferedImage i = new BufferedImage(Math.max(1, editor.getWidth()), Math.min(400, Math.max(1, editor.getHeight())),
                BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = i.createGraphics();
        editor.paint(g);
        g.dispose();
        Set<Integer> out = new TreeSet<>();
        for (int y = 0; y < i.getHeight(); y++) {
            for (int x = 0; x < i.getWidth(); x++) {
                out.add(i.getRGB(x, y) & 0xFFFFFF);
            }
        }
        return out;
    }

    /** What the shown completion offers. */
    private static String completion() {
        Set<String> out = new TreeSet<>();
        for (Window w : Window.getWindows()) {
            if (w.isShowing()) {
                items(w, out);
            }
        }
        return out.toString();
    }

    private static void items(Container c, Set<String> out) {
        for (Component child : c.getComponents()) {
            if (child instanceof JList && child.isShowing()) {
                ListModel<?> m = ((JList<?>) child).getModel();
                for (int i = 0; i < m.getSize(); i++) {
                    if (m.getElementAt(i) instanceof CompletionItem) {
                        out.add(String.valueOf(((CompletionItem) m.getElementAt(i)).getInsertPrefix()));
                    }
                }
            }
            if (child instanceof Container) {
                items((Container) child, out);
            }
        }
    }

    private static JTextComponent open(FileObject fo) throws Exception {
        onEdt(() -> {
            DataObject.find(fo).getLookup().lookup(OpenCookie.class).open();
            return null;
        });
        waitFor(() -> {
            JTextComponent e = EditorRegistry.lastFocusedComponent();
            Object source = e == null ? null : e.getDocument().getProperty(Document.StreamDescriptionProperty);
            return source instanceof DataObject && fo.equals(((DataObject) source).getPrimaryFile());
        });
        return onEdt(EditorRegistry::lastFocusedComponent);
    }

    private static String phase = "";

    /** Our frames and the editor's of a failure. */
    private static String frames(Throwable e) {
        StringBuilder out = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            for (StackTraceElement f : t.getStackTrace()) {
                String c = f.getClassName();
                if (c.contains("vscodelook") || c.startsWith("org.netbeans.lib.lexer") || c.startsWith("org.netbeans.modules.editor")
                        || c.startsWith("javax.swing.JEditorPane") || c.startsWith("javax.swing.text.JTextComponent")) {
                    out.append("\n    ").append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(f.getMethodName())
                            .append(':').append(f.getLineNumber());
                }
            }
        }
        return out.toString();
    }

    public Boolean languageMode() throws Exception {
        try {
            return switched();
        } catch (Exception | Error e) {
            throw new AssertionError("at " + phase + ": " + e.toString().replaceAll("\\s+", " ").substring(0,
                    Math.min(200, e.toString().length())) + frames(e), e);
        }
    }

    private Boolean switched() throws Exception {
        phase = "open";
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File dir = new File(dirs.split(";")[0]);
        File page = new File(dir, "PAGE.md");
        File other = new File(dir, "OTHER.md");
        Files.writeString(page.toPath(), "# Page\n\n<div class=\"box\">\n  <p>Hello <b>world</b></p>\n</div>\n");
        Files.writeString(other.toPath(), "# Other\n\n<p>stays Markdown</p>\n");
        FileObject pageFo = FileUtil.toFileObject(FileUtil.normalizeFile(page));
        FileObject otherFo = FileUtil.toFileObject(FileUtil.normalizeFile(other));
        JTextComponent otherEditor = open(otherFo);
        JTextComponent editor = open(pageFo);
        Document doc = onEdt(editor::getDocument);
        String own = onEdt(() -> LanguageMode.mime(doc)); // text/markdown, or a type of a plugin for .md files
        String before = waitForValue(() -> onEdt(() -> lexed(doc)), own::equals);
        Set<Integer> mdColors = onEdt(() -> colors(editor));
        int mdFailed = failedPaints;
        JFrame main = onEdt(() -> (JFrame) WindowManager.getDefault().getMainWindow());
        LanguagePicker.Button button = onEdt(() -> find(main.getRootPane(), LanguagePicker.Button.class));
        String buttonBefore = onEdt(() -> button == null ? "no entry in the status bar" : button.getText());

        // the caret at the end: the switch must not leave it past the end of a document (BadLocationException)
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.logging.Handler badLocations = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord r) {
                for (Throwable t = r.getThrown(); t != null; t = t.getCause()) {
                    if (t instanceof javax.swing.text.BadLocationException) {
                        bad.add(t.getMessage());
                    }
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        java.util.logging.Logger.getLogger("").addHandler(badLocations);
        onEdt(() -> {
            editor.setCaretPosition(doc.getLength());
            return null;
        });

        phase = "list";
        // as the user does it: the list, "html" typed, Enter
        JPopupMenu popup = onEdt(() -> LanguagePicker.open(editor, button));
        String first = onEdt(() -> {
            ((JTextField) ToastSteps.named(popup, "language.filter")).setText("html");
            Object v = ((JList<?>) ToastSteps.named(popup, "language.list")).getSelectedValue();
            return v == null ? "none" : ((LanguageMode.Lang) v).mime();
        });
        Thread.sleep(300);
        snapshot(main, "language-picker.png");
        phase = "enter";
        onEdt(() -> {
            JTextField f = (JTextField) ToastSteps.named(popup, "language.filter");
            f.dispatchEvent(new KeyEvent(f, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, '\n'));
            return null;
        });
        phase = "after";
        String after = waitForValue(() -> onEdt(() -> lexed(doc)), "text/html"::equals);
        String buttonAfter = waitForValue(() -> onEdt(() -> button == null ? "" : button.getText()), LanguageMode.label("text/html")::equals);
        Thread.sleep(800);
        Set<Integer> htmlColors = onEdt(() -> colors(editor));
        int htmlFailed = failedPaints - mdFailed;
        snapshot(main, "language-html.png");
        boolean sameFile = onEdt(() -> editor.isShowing() && editor.getDocument() == doc);
        String kit = onEdt(() -> ((javax.swing.JEditorPane) editor).getEditorKit().getContentType());

        phase = "completion";
        // completion of HTML, at "<d" below the text
        int end = onEdt(doc::getLength);
        onEdt(() -> {
            doc.insertString(doc.getLength(), "\n<d", null);
            editor.setCaretPosition(doc.getLength());
            Completion.get().showCompletion();
            return null;
        });
        String offered = waitForValue(() -> onEdt(LanguageSteps::completion), s -> s.contains("div"));
        onEdt(() -> {
            Completion.get().hideAll();
            doc.remove(end, doc.getLength() - end);
            SaveCookie save = DataObject.find(pageFo).getLookup().lookup(SaveCookie.class);
            if (save != null) {
                save.save();
            }
            return null;
        });

        // the other Markdown file keeps its type
        String otherType = onEdt(() -> LanguageMode.mime(otherEditor.getDocument()) + " " + lexed(otherEditor.getDocument()));

        phase = "back";
        // back to the file's own type
        onEdt(() -> {
            LanguageMode.set(editor, LanguageMode.own(doc));
            return null;
        });
        String back = waitForValue(() -> onEdt(() -> lexed(doc)), own::equals);
        phase = "no kit";
        // a type without an editor kit of its own (C++ without its module), the caret at the end
        String noKit = onEdt(() -> {
            editor.setCaretPosition(doc.getLength());
            LanguageMode.set(editor, "text/x-c++");
            String k = ((javax.swing.JEditorPane) editor).getEditorKit().getContentType();
            boolean same = editor.getDocument() == doc;
            LanguageMode.set(editor, own);
            return k + " " + same + " " + editor.getCaretPosition() + "/" + doc.getLength();
        });
        Thread.sleep(300);
        java.util.logging.Logger.getLogger("").removeHandler(badLocations);
        String ownAfter = onEdt(() -> LanguageMode.own(doc));
        for (FileObject fo : new FileObject[] {pageFo, otherFo}) {
            onEdt(() -> DataObject.find(fo).getLookup().lookup(EditorCookie.class).close());
        }
        Thread.sleep(500);
        for (FileObject fo : new FileObject[] {pageFo, otherFo}) { // other steps and starts see the project as it was
            onEdt(() -> {
                fo.delete();
                return null;
            });
        }
        Set<Integer> onlyHtml = new TreeSet<>(htmlColors);
        onlyHtml.removeAll(mdColors);
        if (!own.equals(before) || !LanguageMode.label(own).equals(buttonBefore) || !"text/html".equals(first)
                || !"text/html".equals(after) || !LanguageMode.label("text/html").equals(buttonAfter) || onlyHtml.isEmpty() || htmlFailed > 0 || !sameFile || !"text/html".equals(kit)
                || !offered.contains("div") || !(own + " " + own).equals(otherType)
                || !own.equals(back) || !own.equals(ownAfter) || !bad.isEmpty() || !noKit.contains(" true ")) {
            throw new AssertionError("before " + before + " [" + buttonBefore + "], first in the list " + first + ", after "
                    + after + " [" + buttonAfter + "], new colors " + onlyHtml.size() + ", failed paints " + mdFailed + "/" + htmlFailed
                    + ", same editor " + sameFile + ", kit " + kit
                    + ", completion " + offered + ", other file " + otherType + ", back " + back + " own " + ownAfter
                    + ", no kit " + noKit + ", bad locations " + bad);
        }
        return true;
    }
}
