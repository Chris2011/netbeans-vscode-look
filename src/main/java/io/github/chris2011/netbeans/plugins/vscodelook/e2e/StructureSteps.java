package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.explorer.Reveal;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.io.File;
import java.nio.file.Files;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.Node;
import org.openide.windows.WindowManager;

/** E2E: files of the explorer open and show their classes and functions. */
public final class StructureSteps extends E2ESupport {

    private static String print(Node n, String indent) {
        StringBuilder sb = new StringBuilder();
        for (Node c : n.getChildren().getNodes()) {
            sb.append(indent).append(c.getShortDescription()).append(';').append(print(c, indent + ">"));
        }
        return sb.toString();
    }

    private static NodeTree treeOf(Container in, FileObject file) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof NodeTree && c.isShowing()) {
                Node[] s = ((NodeTree) c).getExplorerManager().getSelectedNodes();
                DataObject d = s.length != 1 ? null : s[0].getLookup().lookup(DataObject.class);
                if (d != null && d.getPrimaryFile().equals(file)) {
                    return (NodeTree) c;
                }
            }
            NodeTree deeper = c instanceof Container ? treeOf((Container) c, file) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    /** Selects the file in a section and opens it there. */
    private static Node open(String section, FileObject file) throws Exception {
        onEdt(() -> {
            Reveal.file(section, file);
            return null;
        });
        NodeTree[] tree = new NodeTree[1];
        if (!waitFor(() -> (tree[0] = treeOf((Container) WindowManager.getDefault().getMainWindow(), file)) != null)) {
            throw new AssertionError(file.getNameExt() + " is not selected in " + section);
        }
        return onEdt(() -> {
            Node n = tree[0].getExplorerManager().getSelectedNodes()[0];
            tree[0].expand(n);
            return n;
        });
    }

    private static void expect(Node file, String lines) throws Exception {
        String is = waitForValue(() -> onEdt(() -> print(file, "")), lines::equals);
        if (!is.equals(lines)) {
            throw new AssertionError(file.getName() + ": " + is);
        }
    }

    public Boolean filesOpen() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        File python = new File(b, "probe.py");
        File css = new File(b, "probe.css");
        Files.writeString(python.toPath(), "class Probe:\n    def go(self, n: int) -> str:\n        return ''\n");
        Files.writeString(css.toPath(), ".probe { color: red; }\n");
        FileUtil.refreshFor(b);
        long copies = copies();
        try {
            FileObject java = FileUtil.toFileObject(FileUtil.normalizeFile(new File(b, "src/main/java/demo/PaletteProbe.java")));
            FileObject py = FileUtil.toFileObject(FileUtil.normalizeFile(python));
            expect(open(Reveal.PROJECTS, java), "demo;PaletteProbe;>probeMethod() : void;");
            Node probe = open(Reveal.FILES, py);
            expect(probe, "Probe;>go(self, n: int) : str;");
            Node go = onEdt(() -> {
                Node type = probe.getChildren().getNodes()[0];
                treeOf((Container) WindowManager.getDefault().getMainWindow(), py).expand(type);
                return type.getChildren().getNodes()[0];
            });
            Thread.sleep(700);
            snapshot(WindowManager.getDefault().getMainWindow(), "file-structure.png");
            onEdt(() -> {
                go.getPreferredAction().actionPerformed(new ActionEvent(go, ActionEvent.ACTION_PERFORMED, ""));
                return null;
            });
            String caret = waitForValue(() -> onEdt(() -> {
                JTextComponent t = EditorRegistry.lastFocusedComponent();
                return t == null ? "none" : t.getText().substring(Math.min(t.getCaretPosition(), t.getText().length()));
            }), t -> t.startsWith("go(self"));
            if (!caret.startsWith("go(self")) {
                throw new AssertionError("caret before: " + caret.substring(0, Math.min(40, caret.length())));
            }
            // saved by somebody else: the tree follows
            Files.writeString(python.toPath(), "X = 1\nclass Probe:\n    def stop(self): pass\n");
            py.refresh();
            expect(probe, "X;Probe;>stop(self);");
            // file types without a grammar: NetBeans' public API
            String rules = StructureNodes.provided(FileUtil.toFileObject(FileUtil.normalizeFile(css)));
            if (!rules.contains("probe")) {
                throw new AssertionError("NetBeans' structure of a CSS file: " + rules);
            }
            onEdt(() -> {
                Settings.prefs().putBoolean(StructureNodes.OPTION, false);
                return null;
            });
            boolean off = waitFor(() -> probe.isLeaf());
            onEdt(() -> {
                Settings.prefs().remove(StructureNodes.OPTION);
                return null;
            });
            boolean on = waitFor(() -> !probe.isLeaf());
            if (!off || !on || copies() != copies) {
                throw new AssertionError("switched off " + off + ", on again " + on + ", libraries in the temp folder " + copies + " / " + copies());
            }
            return true;
        } finally {
            for (File f : new File[] {python, css}) {
                FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(f));
                if (fo != null) {
                    DataObject d = DataObject.find(fo);
                    onEdt(() -> {
                        org.openide.cookies.CloseCookie c = d.getLookup().lookup(org.openide.cookies.CloseCookie.class);
                        return c == null || c.close();
                    });
                    fo.delete();
                }
            }
        }
    }

    /** package-lock.json in package.json, CSS in SCSS; found by Select in Files; switched off and back. */
    public Boolean filesNest() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        File web = new File(b, "web");
        web.mkdirs();
        String[][] files = {{"package.json", "{\"name\": \"x\"}"}, {"package-lock.json", "{}"}, {"a.scss", ".a { .b { top: 0 } }"},
            {"a.css", ".a .b { top: 0 }"}, {"a.css.map", "{}"}};
        for (String[] f : files) {
            Files.writeString(new File(web, f[0]).toPath(), f[1]);
        }
        FileUtil.refreshFor(b);
        FileObject folder = FileUtil.toFileObject(FileUtil.normalizeFile(web));
        try {
            Node map = open(Reveal.FILES, folder.getFileObject("a.css.map"));
            Node lock = open(Reveal.FILES, folder.getFileObject("package-lock.json"));
            String where = onEdt(() -> path(map) + " " + path(lock));
            Thread.sleep(700);
            snapshot(WindowManager.getDefault().getMainWindow(), "file-nesting.png");
            onEdt(() -> {
                Settings.prefs().putBoolean(io.github.chris2011.netbeans.plugins.vscodelook.structure.FileNesting.OPTION, false);
                return null;
            });
            String flat = waitForValue(() -> {
                Node n = open(Reveal.FILES, folder.getFileObject("package-lock.json"));
                return onEdt(() -> path(n));
            }, "web/package-lock.json"::equals);
            onEdt(() -> {
                Settings.prefs().remove(io.github.chris2011.netbeans.plugins.vscodelook.structure.FileNesting.OPTION);
                return null;
            });
            if (!where.equals("web/a.scss/a.css/a.css.map web/package.json/package-lock.json") || !flat.equals("web/package-lock.json")) {
                throw new AssertionError(where + ", switched off: " + flat);
            }
            // a file that comes later
            for (int i = 0; folder.getFileObject("package-lock.json") != null; i++) {
                try {
                    folder.getFileObject("package-lock.json").delete();
                } catch (java.io.IOException ex) { // NetBeans is reading it just now
                    if (i == 20) {
                        throw ex;
                    }
                    Thread.sleep(500);
                }
            }
            folder.createData("package-lock.json");
            Node again = open(Reveal.FILES, folder.getFileObject("package-lock.json"));
            String later = onEdt(() -> path(again));
            if (!later.equals("web/package.json/package-lock.json")) {
                throw new AssertionError("made later: " + later);
            }
            return true;
        } finally {
            folder.delete();
        }
    }

    private static String path(Node n) {
        StringBuilder sb = new StringBuilder(n.getDisplayName());
        for (Node p = n.getParentNode(); p != null && p.getParentNode() != null && p.getParentNode().getParentNode() != null; p = p.getParentNode()) {
            sb.insert(0, p.getDisplayName() + "/");
        }
        return sb.toString();
    }

    /** Copies of tree-sitter's library the binding made because NetBeans did not find the module's own. */
    private static long copies() {
        String[] names = new File(System.getProperty("java.io.tmpdir")).list((d, n) -> n.startsWith("ktreesitter"));
        return names == null ? 0 : names.length;
    }
}
