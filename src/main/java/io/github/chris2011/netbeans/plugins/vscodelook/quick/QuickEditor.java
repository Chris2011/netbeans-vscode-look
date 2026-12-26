package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.Grammars;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.TimeUnit;
import javax.swing.AbstractAction;
import javax.swing.JEditorPane;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileSystemView;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import org.netbeans.api.editor.completion.Completion;
import org.netbeans.api.editor.fold.FoldHierarchy;
import org.netbeans.editor.BaseKit;
import org.netbeans.editor.Utilities;

/**
 * A small editor for one file that opens at once, a program of its own: {@link QuickEditorSetup} puts it into "Open
 * with" of Windows. While NetBeans runs, the file goes there instead; its button starts NetBeans with the file.
 * The editor in it is that of NetBeans, with its modules but without the IDE around it; what the IDE's languages know of a
 * file comes from tree-sitter ({@link QuickCode}).
 */
public class QuickEditor extends javax.swing.JFrame {

    /** System properties {@link QuickEditorSetup} starts it with, besides {@link Grammars#QUICK_DIR}. */
    static final String NETBEANS = "vscodelook.quick.netbeans";
    static final String USERDIR = "vscodelook.quick.userdir";
    static final String DARK = "vscodelook.quick.dark";
    static final String FONT = "vscodelook.quick.font";
    /** In the folder of the Quick Editor: NetBeans writes it when its window is there. */
    static final String READY = "ready";

    /** The launcher's exit code when a running NetBeans took the file (CLIHandler.Status.CONNECTED). */
    private static final int TAKEN = -252;

    private final TextFile file;
    final JEditorPane text = new JEditorPane();
    private boolean modified;

    public static void main(String[] args) {
        if (args.length == 0) {
            System.exit(2);
        }
        Path path = Path.of(args[0]).toAbsolutePath();
        if (isNetBeansRunning() && handOver(path, 0)) {
            return;
        }
        QuickPlatform.setUpAddresses();
        EventQueue.invokeLater(() -> {
            setUpLook(Boolean.getBoolean(DARK));
            try {
                show(path);
            } catch (IOException | OutOfMemoryError ex) {
                JOptionPane.showMessageDialog(null, "Could not open " + path + "\n" + ex, "Quick Editor", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
        });
        QuickPlatform.warmUp(path.getFileName().toString());
    }

    private static void show(Path path) throws IOException {
        QuickEditor e = new QuickEditor(TextFile.read(path));
        e.setLocationRelativeTo(null);
        e.setVisible(true);
        e.text.requestFocusInWindow();
        Completion.get().hideAll(); // it follows the editor from its first use on
        String netbeans = System.getProperty(NETBEANS);
        if (netbeans != null) { // after the window is there: asking Windows for the icon takes a moment
            EventQueue.invokeLater(() -> {
                javax.swing.Icon icon = FileSystemView.getFileSystemView().getSystemIcon(new File(netbeans), 32, 32);
                if (icon instanceof javax.swing.ImageIcon) {
                    e.setIconImage(((javax.swing.ImageIcon) icon).getImage());
                }
            });
        }
    }

    /** The look of the IDE: FlatLaf with the same file of settings. */
    static void setUpLook(boolean dark) {
        String userdir = System.getProperty(USERDIR);
        File look = userdir == null ? null : new File(userdir, "config/LookAndFeel");
        if (look != null && look.isDirectory()) {
            FlatLaf.registerCustomDefaultsSource(look);
        }
        if (dark) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
        UIManager.put("nb.dark.theme", dark); // what NetBeans' own look and feels say
    }

    QuickEditor(TextFile file) {
        this.file = file;
        initComponents();
        QuickKit kit = new QuickKit(file.path.getFileName().toString());
        Document doc = kit.createDefaultDocument();
        try {
            doc.insertString(0, file.text, null);
        } catch (BadLocationException ex) {
            throw new IllegalStateException(ex);
        }
        text.setEditorKit(kit);
        FoldHierarchy.get(text); // before the text is laid out: this is what teaches the editor to draw closed folds
        text.setDocument(doc);
        text.setCaretPosition(0);
        editor.add(Utilities.getEditorUI(text).getExtComponent());
        if (file.isBinary()) {
            text.setEditable(false);
            status.setText("Not a text file: read only");
        }
        netbeansButton.setVisible(System.getProperty(NETBEANS) != null);
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                setModified(true);
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                setModified(true);
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        key(KeyEvent.VK_S, 0, () -> save());
        // in the IDE these are keys of its menus
        key(KeyEvent.VK_Z, 0, () -> perform(BaseKit.undoAction));
        Runnable redo = () -> perform(BaseKit.redoAction);
        key(KeyEvent.VK_Y, 0, redo);
        key(KeyEvent.VK_Z, InputEvent.SHIFT_DOWN_MASK, redo);
        setModified(false);
    }

    /** Ctrl and a key, and {@code more} modifiers. */
    private void key(int code, int more, Runnable action) {
        KeyStroke stroke = KeyStroke.getKeyStroke(code, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() | more);
        text.getInputMap().put(stroke, stroke.toString());
        text.getActionMap().put(stroke.toString(), new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    void perform(String action) {
        text.getActionMap().get(action).actionPerformed(new ActionEvent(text, ActionEvent.ACTION_PERFORMED, null));
    }

    private void setModified(boolean modified) {
        this.modified = modified;
        saveButton.setEnabled(modified);
        setTitle((modified ? "\u25CF " : "") + file.path.getFileName() + " - " + file.path.getParent());
    }

    /** False: not saved, the user was told why or did not want to. */
    private boolean save() {
        if (!modified) {
            return true;
        }
        if (file.isChangedOnDisk() && !confirm("The file was changed or deleted by another program.\nOverwrite it?")) {
            return false;
        }
        String s = QuickCode.text(text.getDocument());
        boolean utf8 = !file.canWrite(s);
        if (utf8 && !confirm("The encoding of the file does not have all these characters.\nSave it in UTF-8?")) {
            return false;
        }
        try {
            file.write(s, utf8);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not save " + file.path + "\n" + ex, "Quick Editor", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        setModified(false);
        status.setText("Saved");
        return true;
    }

    private boolean confirm(String question) {
        return JOptionPane.showConfirmDialog(this, question, "Quick Editor", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
    }

    /** Asks about unsaved changes; false: stay. */
    private boolean mayLeave() {
        if (!modified) {
            return true;
        }
        int answer = JOptionPane.showOptionDialog(this, "Save the changes to " + file.path.getFileName() + "?", "Quick Editor",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, new Object[] {"Save", "Don't Save", "Cancel"}, "Save");
        return answer == 0 ? save() : answer == 1;
    }

    // ---- NetBeans ---------------------------------------------------------------------------------------

    /** NetBeans holds a lock on this file as long as it runs, the same its own launcher looks at. */
    static boolean isNetBeansRunning() {
        Path lock = Path.of(System.getProperty(USERDIR, ""), "lock");
        if (!Files.isRegularFile(lock)) {
            return false;
        }
        try (FileChannel c = FileChannel.open(lock, StandardOpenOption.WRITE); FileLock l = c.tryLock(333, 1, false)) {
            return l == null;
        } catch (IOException ex) {
            return false;
        }
    }

    /**
     * NetBeans' launcher with the file, at {@code line} (from 1; 0: anywhere). The JDK is the one of NetBeans, which runs
     * this editor, too: left alone the launcher may find another one that does not know the options of netbeans.conf.
     */
    private static Process launch(Path path, int line) throws IOException {
        return new ProcessBuilder(System.getProperty(NETBEANS), "--jdkhome", System.getProperty("java.home"),
                "--userdir", System.getProperty(USERDIR), "--open", path + (line > 0 ? ":" + line : ""))
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    }

    /** Gives the file to the NetBeans that runs; false: it did not take it in time. */
    private static boolean handOver(Path path, int line) {
        try {
            Process p = launch(path, line);
            if (p.waitFor(10, TimeUnit.SECONDS)) {
                return p.exitValue() == TAKEN;
            }
            p.destroy(); // still starting, or busy: the file opens here
            return false;
        } catch (IOException ex) {
            return false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Starts NetBeans with the file at the line of the cursor; this window goes when the one of NetBeans is there. */
    private void openInNetBeans() {
        if (!mayLeave()) {
            return;
        }
        long start = System.currentTimeMillis();
        int line = text.getDocument().getDefaultRootElement().getElementIndex(text.getCaretPosition()) + 1;
        Process p;
        try {
            p = launch(file.path, line);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not start NetBeans\n" + ex, "Quick Editor", JOptionPane.ERROR_MESSAGE);
            return;
        }
        modified = false; // saved, or not wanted
        text.setEditable(false); // the file is NetBeans' now
        netbeansButton.setEnabled(false);
        saveButton.setEnabled(false);
        status.setText("Opening in NetBeans\u2026");
        File ready = new File(System.getProperty(Grammars.QUICK_DIR, ""), READY);
        new Timer(300, e -> {
            if (!p.isAlive() && p.exitValue() == TAKEN) {
                System.exit(0);
            } else if (ready.lastModified() >= start) {
                try {
                    launch(file.path, line); // again: the start page of NetBeans came to the front after the file
                } catch (IOException ex) {
                    // the file is open, only not in front
                }
                System.exit(0);
            } else if (!p.isAlive()) { // it could not start
                ((Timer) e.getSource()).stop();
                text.setEditable(!file.isBinary());
                netbeansButton.setEnabled(true);
                status.setText("NetBeans did not open the file");
            }
        }).start();
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        toolBar = new javax.swing.JToolBar();
        netbeansButton = new javax.swing.JButton();
        saveButton = new javax.swing.JButton();
        filler = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(32767, 0));
        status = new javax.swing.JLabel();
        editor = new javax.swing.JPanel();

        setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent evt) {
                closing(evt);
            }
        });

        toolBar.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 6, 12));
        toolBar.setFloatable(false);

        netbeansButton.setText("Open in NetBeans");
        netbeansButton.setToolTipText("Start the IDE with this file");
        netbeansButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                netbeansClicked(evt);
            }
        });
        toolBar.add(netbeansButton);

        saveButton.setText("Save");
        saveButton.setToolTipText("Save (Ctrl+S)");
        saveButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                saveClicked(evt);
            }
        });
        toolBar.add(saveButton);
        toolBar.add(filler);
        toolBar.add(status);

        getContentPane().add(toolBar, java.awt.BorderLayout.NORTH);

        editor.setLayout(new java.awt.BorderLayout());
        getContentPane().add(editor, java.awt.BorderLayout.CENTER);

        setSize(new java.awt.Dimension(1000, 700));
    }// </editor-fold>//GEN-END:initComponents

    private void closing(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_closing
        if (mayLeave()) {
            dispose(); // gone at once; the JVM may still write its class archive
            System.exit(0);
        }
    }//GEN-LAST:event_closing

    private void netbeansClicked(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_netbeansClicked
        openInNetBeans();
    }//GEN-LAST:event_netbeansClicked

    private void saveClicked(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_saveClicked
        save();
        text.requestFocusInWindow();
    }//GEN-LAST:event_saveClicked

    // Variables declaration - do not modify//GEN-BEGIN:variables
    javax.swing.JPanel editor;
    javax.swing.Box.Filler filler;
    javax.swing.JButton netbeansButton;
    javax.swing.JButton saveButton;
    javax.swing.JLabel status;
    javax.swing.JToolBar toolBar;
    // End of variables declaration//GEN-END:variables
}
