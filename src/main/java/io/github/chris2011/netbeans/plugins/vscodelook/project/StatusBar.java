package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.beans.PropertyChangeListener;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.event.CaretListener;
import javax.swing.event.ChangeListener;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import org.openide.awt.StatusDisplayer;
import org.openide.util.RequestProcessor;

/**
 * Status bar of a project window (VS Code: bottom line of every window): the Git branch of the window's project on the
 * left, NetBeans' status text in the middle, then the running task ({@link ProgressLine}) and line and column of the
 * caret of the editor in this window on the right.
 */
final class StatusBar extends JPanel {

    private static final RequestProcessor RP = new RequestProcessor(StatusBar.class);

    private final ProjectFrame frame;
    private final JLabel branch = new JLabel();
    private final JLabel text = new JLabel();
    private final JLabel caret = new JLabel();
    private final io.github.chris2011.netbeans.plugins.vscodelook.language.LanguagePicker.Button language =
            new io.github.chris2011.netbeans.plugins.vscodelook.language.LanguagePicker.Button();
    private final ProgressLine progress = new ProgressLine();
    private JTextComponent editor;
    private final CaretListener caretListener = e -> showCaret();
    private final ChangeListener statusListener = e -> SwingUtilities.invokeLater(
            () -> text.setText(StatusDisplayer.getDefault().getStatusText()));
    private final PropertyChangeListener focusListener = e -> follow(e.getNewValue());

    StatusBar(ProjectFrame frame) {
        super(new BorderLayout(12, 0));
        this.frame = frame;
        setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 10));
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(this,
                () -> setBackground(Colors.color("StatusBar.background", "#181818", "#FAFAFD")));
        for (JLabel l : new JLabel[] {branch, text, caret, language}) {
            io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(l,
                    () -> l.setForeground(Colors.color("StatusBar.foreground", "#CCCCCC", "#202020")));
        }
        add(branch, BorderLayout.WEST);
        add(text, BorderLayout.CENTER);
        JPanel east = new JPanel(new BorderLayout(16, 0));
        east.setOpaque(false);
        east.add(progress, BorderLayout.CENTER);
        JPanel right = new JPanel(new BorderLayout(16, 0));
        right.setOpaque(false);
        right.add(caret, BorderLayout.CENTER);
        right.add(language, BorderLayout.EAST);
        east.add(right, BorderLayout.EAST);
        add(east, BorderLayout.EAST);
        StatusDisplayer.getDefault().addChangeListener(statusListener);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("permanentFocusOwner", focusListener);
        refreshBranch();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(super.getPreferredSize().width, 24);
    }

    void dispose() {
        StatusDisplayer.getDefault().removeChangeListener(statusListener);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removePropertyChangeListener("permanentFocusOwner", focusListener);
        follow(null);
    }

    /** Reads the branch in the background (on window activation: a checkout elsewhere may have changed it). */
    void refreshBranch() {
        org.netbeans.api.project.Project p = frame.scope.mainProject();
        java.io.File dir = p == null ? null : org.openide.filesystems.FileUtil.toFile(p.getProjectDirectory());
        if (dir == null) {
            branch.setText("");
            return;
        }
        RP.post(() -> {
            String b = GitChanges.branchOf(dir);
            SwingUtilities.invokeLater(() -> branch.setText(b.isEmpty() ? "" : "⎇ " + b));
        });
    }

    /** The focused editor of this window is the one whose caret is shown. */
    private void follow(Object focused) {
        JTextComponent next = focused instanceof JTextComponent
                && SwingUtilities.getWindowAncestor((Component) focused) == frame.window ? (JTextComponent) focused : null;
        if (next == null && focused != null) {
            return; // focus elsewhere: keep showing the last editor of this window
        }
        if (editor != null) {
            editor.removeCaretListener(caretListener);
        }
        editor = next;
        if (editor != null) {
            editor.addCaretListener(caretListener);
        }
        showCaret();
        language.follow(editor);
    }

    private void showCaret() {
        if (editor == null) {
            caret.setText("");
            return;
        }
        int dot = editor.getCaretPosition();
        Element root = editor.getDocument().getDefaultRootElement();
        int line = root.getElementIndex(dot);
        int col = dot - root.getElement(line).getStartOffset();
        caret.setText("Ln " + (line + 1) + ", Col " + (col + 1));
    }

    /** Shown text (tests, E2E). */
    String branchText() {
        return branch.getText();
    }
}
