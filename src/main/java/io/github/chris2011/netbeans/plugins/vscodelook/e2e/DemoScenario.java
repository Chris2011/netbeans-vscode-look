package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ChangeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.RootPaneContainer;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.LifecycleManager;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Screenshots and slow GIFs for the README ({@code gradlew :vscode-look:demo}). Runs only when started with
 * {@code -Dvscodelook.demo=<output dir>} and {@code -Dvscodelook.demo.project=<project dir>}; the windows are painted
 * offscreen, so the IDE may lie behind other windows. {@code -Dvscodelook.demo.stage=install|dark|light}.
 */
public final class DemoScenario extends E2ESupport {

    static final String PROP = "vscodelook.demo";
    private static final int WIDTH = 1440, HEIGHT = 900, GIF_WIDTH = 1200;

    private final File out = new File(System.getProperty(PROP));
    private final List<BufferedImage> frames = new ArrayList<>();
    private final List<Integer> holds = new ArrayList<>();

    public static void runIfRequested() {
        if (System.getProperty(PROP) != null) {
            RequestProcessor.getDefault().post(() -> {
                try {
                    new DemoScenario().run(System.getProperty(PROP + ".stage", "dark"));
                } catch (Throwable t) {
                    org.openide.util.Exceptions.printStackTrace(t);
                } finally {
                    LifecycleManager.getDefault().exit();
                }
            }, 3000);
        }
    }

    private void run(String stage) throws Exception {
        out.mkdirs();
        if (stage.equals("install")) { // first start: the theme files are written, they apply after the restart
            waitFor(() -> FileUtil.getConfigFile("LookAndFeel/FlatLaf.properties") != null);
            Thread.sleep(2000);
            editorColors("FlatLaf Dark");
            return;
        }
        prepare();
        if (stage.equals("light")) {
            png("overview-light.png");
            onEdt(() -> {
                SideBar.show("scm", false);
                return null;
            });
            Thread.sleep(4000);
            png("source-control-light.png");
            options("options-light.png");
            return;
        }
        png("overview-dark.png");

        // side bar views
        frame(1800);
        SideBar.searchFor("ActivityBar");
        for (int i = 0; i < 300 && !onEdt(() -> { // the first search waits for the index
            SearchView v = find(WindowManager.getDefault().getMainWindow(), SearchView.class);
            return v != null && v.fileCount() > 0 && v.status.getText().contains("result");
        }); i++) {
            Thread.sleep(300);
        }
        Thread.sleep(1500);
        frame(2600);
        png("search.png");
        onEdt(() -> {
            ChangeTree.setTreeMode(false);
            SideBar.show("scm", false);
            return null;
        });
        waitFor(() -> SideBar.isShowing("scm"));
        Thread.sleep(3000);
        frame(2200);
        onEdt(() -> {
            ChangeTree.setTreeMode(true);
            ScmView.instance().reshow();
            return null;
        });
        Thread.sleep(1500);
        frame(2600);
        png("source-control.png");
        onEdt(() -> {
            SideBar.show("plugins", false);
            return null;
        });
        Thread.sleep(4000);
        frame(2200);
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
        Thread.sleep(1500);
        frame(1800);
        gif("side-bar.gif");

        // command palette: commands, then files
        type(Palette.Mode.COMMANDS, ">open pro");
        type(Palette.Mode.FILES, "SideBar");
        gif("command-palette.gif");

        options("options.png");
        editorColors("FlatLaf Light"); // for the third start
    }

    /**
     * The editor's color profile for the next start. NetBeans sets it when the user picks a look and feel in the
     * options; the demo picks it on the command line, which leaves the editor in NetBeans' white default colors.
     */
    private static void editorColors(String profile) throws Exception {
        FileUtil.getConfigFile("Editors").setAttribute("currentFontColorProfile", profile);
    }

    /** Window size, one open project, one Java file in the editor, the Explorer at the left. */
    private void prepare() throws Exception {
        onEdt(() -> {
            JFrame f = (JFrame) WindowManager.getDefault().getMainWindow();
            f.setExtendedState(Frame.NORMAL);
            f.setBounds(40, 40, WIDTH, HEIGHT);
            return null;
        });
        File dir = new File(System.getProperty(PROP + ".project"));
        FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(dir));
        Project p = ProjectManager.getDefault().findProject(fo);
        if (OpenProjects.getDefault().getOpenProjects().length == 0) {
            OpenProjects.getDefault().open(new Project[] {p}, false, true);
        }
        for (int i = 0; i < 600 && OpenProjects.getDefault().getOpenProjects().length == 0; i++) {
            Thread.sleep(300); // a restart reopens the project slowly
        }
        Thread.sleep(45000); // Maven loads the project, the index is built
        onEdt(() -> { // no start page or other documents
            for (TopComponent tc : new ArrayList<>(TopComponent.getRegistry().getOpened())) {
                if (WindowManager.getDefault().isEditorTopComponent(tc)) {
                    tc.close();
                }
            }
            return null;
        });
        FileObject file = fo.getFileObject("src/main/java/io/github/chris2011/netbeans/plugins/vscodelook/palette/Fuzzy.java");
        org.openide.loaders.DataObject.find(file).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
        Thread.sleep(15000); // project nodes, Git status and editor colors settle
        onEdt(() -> { // again: NetBeans may have activated Services meanwhile
            SideBar.show("explorer", false);
            return null;
        });
        waitFor(() -> SideBar.isShowing("explorer"));
        Thread.sleep(1500);
        onEdt(() -> { // the project and its source folder open, as after a few clicks
            javax.swing.JTree tree = find(WindowManager.getDefault().getMainWindow(), javax.swing.JTree.class);
            if (tree != null) {
                tree.expandRow(0);
                tree.expandRow(1);
            }
            return null;
        });
        Thread.sleep(3000);
    }

    private void type(Palette.Mode mode, String text) throws Exception {
        onEdt(() -> {
            Palette.open(mode);
            // the demo IDE runs in the background without focus: keep the palette open anyway
            Window dialog = javax.swing.SwingUtilities.getWindowAncestor(Palette.current().field);
            for (java.awt.event.WindowFocusListener l : dialog.getWindowFocusListeners()) {
                dialog.removeWindowFocusListener(l);
            }
            return null;
        });
        Thread.sleep(1200);
        frame(1200);
        for (int i = 1; i <= text.length(); i++) {
            String part = text.substring(0, i);
            onEdt(() -> {
                Palette.current().field.setText(part);
                return null;
            });
            Thread.sleep(i == text.length() ? 2000 : 350);
            frame(i == text.length() ? 2800 : 260);
        }
        onEdt(() -> {
            Palette.current().close();
            return null;
        });
        Thread.sleep(600);
    }

    private void options(String picture) throws Exception {
        JDialog[] dialog = new JDialog[1];
        onEdt(() -> {
            OptionsWindow ow = new OptionsWindow();
            Window main = WindowManager.getDefault().getMainWindow();
            dialog[0] = new JDialog((Frame) main, "Options", false);
            dialog[0].setContentPane(ow.component());
            dialog[0].setBounds(main.getX() + 120, main.getY() + 80, 1200, 740);
            dialog[0].setVisible(true);
            ow.select("Editor");
            ow.tree().expandRow(0);
            return null;
        });
        Thread.sleep(3000);
        png(picture);
        onEdt(() -> {
            dialog[0].dispose();
            return null;
        });
    }

    /** The main window with its visible owned windows (palette, popups, dialogs) painted on top. */
    private static BufferedImage capture() throws Exception {
        return onEdt(() -> {
            Window main = WindowManager.getDefault().getMainWindow();
            BufferedImage img = new BufferedImage(main.getWidth(), main.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            paint(g, main, main);
            g.dispose();
            return img;
        });
    }

    private static void paint(Graphics2D g, Window w, Window main) {
        Point at = new Point(w.getX() - main.getX(), w.getY() - main.getY());
        java.awt.Container content = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : w;
        Point inner = w == content ? new Point() : javax.swing.SwingUtilities.convertPoint(content, 0, 0, w);
        Graphics2D c = (Graphics2D) g.create(at.x + inner.x, at.y + inner.y, content.getWidth(), content.getHeight());
        content.paint(c);
        c.dispose();
        for (Window owned : w.getOwnedWindows()) {
            if (owned.isShowing()) {
                paint(g, owned, main);
            }
        }
    }

    private void frame(int holdMs) throws Exception {
        frames.add(capture());
        holds.add(holdMs);
    }

    private void png(String name) throws Exception {
        ImageIO.write(capture(), "png", new File(out, name));
    }

    private void gif(String name) throws Exception {
        ImageWriter w = ImageIO.getImageWritersByFormatName("gif").next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(new File(out, name))) {
            w.setOutput(ios);
            w.prepareWriteSequence(null);
            for (int i = 0; i < frames.size(); i++) {
                BufferedImage img = scale(frames.get(i));
                IIOMetadata md = w.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(img), null);
                String format = md.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) md.getAsTree(format);
                IIOMetadataNode gce = child(root, "GraphicControlExtension");
                gce.setAttribute("disposalMethod", "none");
                gce.setAttribute("userInputFlag", "FALSE");
                gce.setAttribute("transparentColorFlag", "FALSE");
                gce.setAttribute("transparentColorIndex", "0");
                gce.setAttribute("delayTime", Integer.toString(holds.get(i) / 10));
                if (i == 0) { // loop forever
                    IIOMetadataNode app = new IIOMetadataNode("ApplicationExtension");
                    app.setAttribute("applicationID", "NETSCAPE");
                    app.setAttribute("authenticationCode", "2.0");
                    app.setUserObject(new byte[] {1, 0, 0});
                    child(root, "ApplicationExtensions").appendChild(app);
                }
                md.setFromTree(format, root);
                w.writeToSequence(new IIOImage(img, null, md), null);
            }
            w.endWriteSequence();
        } finally {
            w.dispose();
        }
        frames.clear();
        holds.clear();
    }

    private static IIOMetadataNode child(IIOMetadataNode root, String name) {
        for (int i = 0; i < root.getLength(); i++) {
            if (root.item(i).getNodeName().equals(name)) {
                return (IIOMetadataNode) root.item(i);
            }
        }
        IIOMetadataNode n = new IIOMetadataNode(name);
        root.appendChild(n);
        return n;
    }

    private static BufferedImage scale(BufferedImage src) {
        int h = Math.round(src.getHeight() * (GIF_WIDTH / (float) src.getWidth()));
        BufferedImage dst = new BufferedImage(GIF_WIDTH, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, GIF_WIDTH, h, null);
        g.dispose();
        return dst;
    }
}
