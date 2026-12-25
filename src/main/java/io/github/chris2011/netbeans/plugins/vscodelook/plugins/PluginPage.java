package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Dimension;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JScrollPane;
import javax.swing.event.HyperlinkEvent;
import org.netbeans.api.autoupdate.UpdateElement;
import org.openide.awt.HtmlBrowser;
import org.openide.util.ImageUtilities;
import org.openide.windows.TopComponent;

/** The page of a plugin in the editor area, like VS Code's page of an extension (SPEC.md 2zl). */
public final class PluginPage extends TopComponent {

    private final PluginsView view;
    PluginModel.Entry shown;

    PluginPage(PluginsView view) {
        this.view = view;
        initComponents();
        setIcon(ImageUtilities.icon2Image(ActivityIcons.text("plugins", 16)));
        iconLabel.setIcon(ActivityIcons.text("plugins", 64));
        nameLabel.putClientProperty("FlatLaf.styleClass", "h1");
        primaryButton.putClientProperty("FlatLaf.style", Colors.ACCENT_BUTTON);
        for (JButton b : new JButton[] {primaryButton, switchButton, deleteButton}) {
            b.addActionListener(e -> view.act(b.getName(), shown));
        }
        for (JScrollPane s : new JScrollPane[] {descriptionScroll, detailsScroll}) {
            s.setBorder(BorderFactory.createEmptyBorder());
            s.setOpaque(false); // the page's color, in every theme
            s.getViewport().setOpaque(false);
        }
        for (JEditorPane p : new JEditorPane[] {descriptionPane, detailsPane}) {
            p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
            p.setOpaque(false);
            p.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
            p.addHyperlinkListener(e -> {
                if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) {
                    HtmlBrowser.URLDisplayer.getDefault().showURL(e.getURL());
                }
            });
        }
    }

    void show(PluginModel.Entry e) {
        boolean same = shown != null && shown.codeName.equals(e.codeName);
        shown = e;
        setName(e.name);
        setToolTipText(e.codeName);
        nameLabel.setText(e.name);
        String version = !e.installed() ? e.availableVersion : e.hasUpdate() ? e.installedVersion + " → " + e.availableVersion : e.installedVersion;
        infoLabel.setText(Stream.of(version, PluginDetails.of(e, UpdateElement::getAuthor), e.category, !e.installed() ? "Not installed"
                : e.pending ? "Waits for the restart" : e.enabled ? "Installed" : "Disabled").filter(s -> !s.isBlank()).collect(Collectors.joining("  ·  ")));
        downloadsLabel.setIcon(e.downloads < 0 ? null : ActivityIcons.text("download", 14));
        downloadsLabel.setText(e.downloads < 0 ? "" : String.format("%,d downloads", e.downloads));
        summaryLabel.setText(e.summary);
        button(primaryButton, e.primaryAction(), "Update".equals(e.primaryAction()) ? "Update to " + e.availableVersion : e.primaryAction(), true);
        button(switchButton, e.switchAction(), e.switchAction(), e.canSwitch);
        button(deleteButton, e.deleteAction(), e.deleteAction(), e.canDelete);
        switchButton.setIcon(ActivityIcons.text(e.enabled ? "disable" : "enable", 16));
        deleteButton.setIcon(ActivityIcons.text("trash", 16));
        switchButton.setToolTipText(e.canSwitch ? null : PluginsView.NEEDED);
        deleteButton.setToolTipText(e.canDelete ? null : PluginsView.NOT_DELETABLE);
        html(descriptionPane, e.description.isBlank() ? "No description" : PluginModel.safeHtml(e.description), same);
        html(detailsPane, PluginDetails.html(e), same);
        detailsScroll.setPreferredSize(new Dimension(Zoom.scale(360), 0));
    }

    private static void button(JButton b, String action, String text, boolean possible) {
        b.setName(action);
        b.setText(text);
        b.setEnabled(possible);
        b.setVisible(!action.isEmpty());
    }

    /** The colors are in the text: Swing shares one style sheet between all HTML views. */
    private static void html(JEditorPane pane, String body, boolean stay) {
        int at = pane.getCaretPosition();
        pane.setText("<html><head><style>body {color: " + Colors.hex("Label.foreground", "#CCCCCC", "#3B3B3B") + "} a {color: "
                + Colors.hex("Component.linkColor", "#4DAAFC", "#0069CC") + "}</style></head><body>" + body + "</body></html>");
        pane.setCaretPosition(stay ? Math.min(at, pane.getDocument().getLength()) : 0);
    }

    /** Another theme: its colors. */
    @Override
    public void updateUI() {
        super.updateUI();
        if (shown != null) {
            java.awt.EventQueue.invokeLater(() -> show(shown)); // after its components have theirs
        }
    }

    @Override
    public int getPersistenceType() {
        return PERSISTENCE_NEVER;
    }

    @Override
    protected String preferredID() {
        return "vscodelook-plugin";
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        header = new javax.swing.JPanel();
        iconLabel = new javax.swing.JLabel();
        nameLabel = new javax.swing.JLabel();
        infoLabel = new javax.swing.JLabel();
        downloadsLabel = new javax.swing.JLabel();
        summaryLabel = new javax.swing.JLabel();
        actions = new javax.swing.JPanel();
        primaryButton = new javax.swing.JButton();
        switchButton = new javax.swing.JButton();
        deleteButton = new javax.swing.JButton();
        descriptionScroll = new javax.swing.JScrollPane();
        descriptionPane = new javax.swing.JEditorPane();
        detailsScroll = new javax.swing.JScrollPane();
        detailsPane = new javax.swing.JEditorPane();

        setLayout(new java.awt.BorderLayout());

        header.setLayout(new java.awt.GridBagLayout());
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridheight = 4;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new java.awt.Insets(20, 24, 16, 16);
        header.add(iconLabel, gridBagConstraints);

        nameLabel.setText("Name");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 5;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.WEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(18, 0, 2, 16);
        header.add(nameLabel, gridBagConstraints);

        infoLabel.setText("1.0  ·  Author");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.WEST;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 12);
        header.add(infoLabel, gridBagConstraints);

        downloadsLabel.setText("1,000");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 4;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.WEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 16);
        header.add(downloadsLabel, gridBagConstraints);

        summaryLabel.setText("Summary");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.WEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 8, 16);
        header.add(summaryLabel, gridBagConstraints);

        actions.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 0));

        primaryButton.setText("Install");
        actions.add(primaryButton);

        switchButton.setText("Disable");
        actions.add(switchButton);

        deleteButton.setText("Delete");
        actions.add(deleteButton);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 5;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.WEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, -8, 16, 16);
        header.add(actions, gridBagConstraints);

        add(header, java.awt.BorderLayout.NORTH);

        descriptionPane.setEditable(false);
        descriptionPane.setContentType("text/html"); // NOI18N
        descriptionScroll.setViewportView(descriptionPane);

        add(descriptionScroll, java.awt.BorderLayout.CENTER);

        detailsPane.setEditable(false);
        detailsPane.setContentType("text/html"); // NOI18N
        detailsScroll.setViewportView(detailsPane);

        add(detailsScroll, java.awt.BorderLayout.EAST);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    javax.swing.JPanel header;
    javax.swing.JLabel iconLabel;
    javax.swing.JLabel nameLabel;
    javax.swing.JLabel infoLabel;
    javax.swing.JLabel downloadsLabel;
    javax.swing.JLabel summaryLabel;
    javax.swing.JPanel actions;
    javax.swing.JButton primaryButton;
    javax.swing.JButton switchButton;
    javax.swing.JButton deleteButton;
    javax.swing.JScrollPane descriptionScroll;
    javax.swing.JEditorPane descriptionPane;
    javax.swing.JScrollPane detailsScroll;
    javax.swing.JEditorPane detailsPane;
    // End of variables declaration//GEN-END:variables
}
