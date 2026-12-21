package io.github.chris2011.netbeans.plugins.vscodelook.language;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.awt.StatusLineElementProvider;
import org.openide.util.lookup.ServiceProvider;
import org.openide.windows.WindowManager;

/**
 * Select Language Mode, like VS Code's: the language of the editor in the status bar; a click (or View › Change Language
 * Mode…) opens the list to type in. Choosing one switches the open document only ({@link LanguageMode}); the file's own
 * type is marked and switches back.
 */
public final class LanguagePicker {

    /** The list shown last (tests, E2E). */
    static JPopupMenu shown;

    private LanguagePicker() {
    }

    /** For the layer: View › Change Language Mode… for the editor in use. */
    public static Action action() {
        return new AbstractAction("Change Language Mode…") {
            @Override
            public void actionPerformed(ActionEvent e) {
                JTextComponent pane = EditorRegistry.lastFocusedComponent();
                if (pane != null && pane.isShowing()) {
                    open(pane, null);
                }
            }
        };
    }

    /** Opens the list over {@code anchor} (the status bar entry), else at the top of the editor. */
    public static JPopupMenu open(JTextComponent pane, Component anchor) {
        List<LanguageMode.Lang> all = LanguageMode.languages();
        String current = LanguageMode.mime(pane.getDocument());
        String own = LanguageMode.own(pane.getDocument());
        JPopupMenu popup = new JPopupMenu();
        popup.setLayout(new BorderLayout(0, Zoom.scale(4)));
        popup.setBorder(BorderFactory.createCompoundBorder(popup.getBorder(),
                BorderFactory.createEmptyBorder(Zoom.scale(4), Zoom.scale(4), Zoom.scale(4), Zoom.scale(4))));
        JTextField filter = new JTextField();
        filter.setName("language.filter");
        filter.putClientProperty("JTextField.placeholderText", "Select Language Mode");
        filter.getAccessibleContext().setAccessibleName("Select Language Mode");
        DefaultListModel<LanguageMode.Lang> rows = new DefaultListModel<>();
        JList<LanguageMode.Lang> list = new JList<>(rows);
        list.setName("language.list");
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(14);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean sel, boolean focus) {
                LanguageMode.Lang lang = (LanguageMode.Lang) value;
                String text = lang.name() + "  (" + lang.mime() + ")" + (lang.mime().equals(own) ? " — the file's own" : "")
                        + (lang.mime().equals(current) ? "  ✓" : "");
                return super.getListCellRendererComponent(l, text, index, sel, false);
            }
        });
        Runnable fill = () -> {
            rows.clear();
            for (LanguageMode.Lang lang : LanguageMode.filter(all, filter.getText())) {
                rows.addElement(lang);
            }
            int at = 0;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).mime().equals(current)) {
                    at = i;
                }
            }
            if (!rows.isEmpty()) {
                list.setSelectedIndex(filter.getText().isBlank() ? at : 0);
                list.ensureIndexIsVisible(list.getSelectedIndex());
            }
        };
        Runnable choose = () -> {
            LanguageMode.Lang lang = list.getSelectedValue();
            popup.setVisible(false);
            if (lang != null) {
                LanguageMode.set(pane, lang.mime());
                pane.repaint();
            }
            pane.requestFocusInWindow();
        };
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                fill.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                fill.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                fill.run();
            }
        });
        filter.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int i = list.getSelectedIndex();
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_DOWN -> list.setSelectedIndex(Math.min(rows.size() - 1, i + 1));
                    case KeyEvent.VK_UP -> list.setSelectedIndex(Math.max(0, i - 1));
                    case KeyEvent.VK_ENTER -> choose.run();
                    case KeyEvent.VK_ESCAPE -> popup.setVisible(false);
                    default -> {
                        return;
                    }
                }
                list.ensureIndexIsVisible(list.getSelectedIndex());
                e.consume();
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                choose.run();
            }
        });
        fill.run();
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        popup.add(filter, BorderLayout.NORTH);
        popup.add(scroll, BorderLayout.CENTER);
        Dimension size = new Dimension(Zoom.scale(460), popup.getPreferredSize().height);
        popup.setPreferredSize(size);
        if (anchor != null && anchor.isShowing()) {
            popup.show(anchor, anchor.getWidth() - size.width, -size.height);
        } else {
            Rectangle seen = pane.getVisibleRect();
            popup.show(pane, seen.x + (seen.width - size.width) / 2, seen.y);
        }
        SwingUtilities.invokeLater(filter::requestFocusInWindow);
        shown = popup;
        return popup;
    }

    /** The language of an editor, in a status bar; a click opens the list. */
    public static final class Button extends JLabel {
        private JTextComponent editor;
        private final ChangeListener switched = e -> SwingUtilities.invokeLater(this::showLanguage);

        public Button() {
            setName("language.mode");
            setToolTipText("Select Language Mode");
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            getAccessibleContext().setAccessibleName("Select Language Mode");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (editor != null && editor.isShowing()) {
                        open(editor, Button.this);
                    }
                }
            });
            LanguageMode.addChangeListener(switched);
        }

        /** Shows the language of this editor; null: none. */
        public void follow(JTextComponent editor) {
            this.editor = editor;
            showLanguage();
        }

        private void showLanguage() {
            boolean shows = editor != null && editor.getDocument().getProperty(LanguageMode.MIME) != null;
            setText(shows ? LanguageMode.label(LanguageMode.mime(editor.getDocument())) : "");
            setVisible(shows);
        }
    }

    /** The entry in the main window's status bar: the editor last in use there. */
    @ServiceProvider(service = StatusLineElementProvider.class, position = 200)
    public static final class Status implements StatusLineElementProvider {
        private Button button;

        @Override
        public synchronized Component getStatusLineElement() {
            if (button == null) {
                button = new Button();
                EditorRegistry.addPropertyChangeListener(e -> SwingUtilities.invokeLater(this::follow));
                follow();
            }
            return button;
        }

        private void follow() {
            JTextComponent c = EditorRegistry.lastFocusedComponent();
            if (c == null || SwingUtilities.getWindowAncestor(c) == WindowManager.getDefault().getMainWindow()) {
                button.follow(c);
            }
        }
    }
}
