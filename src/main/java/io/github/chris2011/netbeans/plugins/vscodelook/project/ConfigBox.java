package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.Component;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.Project;
import org.netbeans.spi.project.ProjectConfiguration;
import org.netbeans.spi.project.ProjectConfigurationProvider;
import org.openide.util.WeakListeners;

/**
 * The configuration box of a project window's tool bar, for the window's project (NetBeans' own box is one component
 * for the main project): the configurations of its {@link ProjectConfigurationProvider}, public SPI.
 */
final class ConfigBox extends JComboBox<ProjectConfiguration> {

    private static final Logger LOG = Logger.getLogger(ConfigBox.class.getName());

    private final ProjectScope scope;
    private ProjectConfigurationProvider<?> provider;
    private boolean updating;
    private final PropertyChangeListener configs = e -> SwingUtilities.invokeLater(this::update);
    private final ChangeListener projects = e -> SwingUtilities.invokeLater(this::follow);

    ConfigBox(ProjectScope scope) {
        this.scope = scope;
        setFocusable(false);
        setToolTipText("Project Configuration");
        setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                Object shown = value instanceof ProjectConfiguration ? ((ProjectConfiguration) value).getDisplayName()
                        : "<default config>";
                return super.getListCellRendererComponent(list, shown, index, sel, focus);
            }
        });
        addActionListener(e -> choose());
        ProjectScope.addChangeListener(WeakListeners.change(projects, ProjectScope.class));
        follow();
    }

    /** The window's (main) project may be another one now. */
    private void follow() {
        Project p = scope.mainProject();
        ProjectConfigurationProvider<?> next = p == null ? null : p.getLookup().lookup(ProjectConfigurationProvider.class);
        if (next != provider) {
            if (provider != null) {
                provider.removePropertyChangeListener(configs);
            }
            provider = next;
            if (provider != null) {
                provider.addPropertyChangeListener(configs);
            }
        }
        update();
    }

    private void update() {
        updating = true;
        try {
            DefaultComboBoxModel<ProjectConfiguration> model = new DefaultComboBoxModel<>();
            if (provider != null) {
                provider.getConfigurations().forEach(model::addElement);
                model.setSelectedItem(provider.getActiveConfiguration());
            }
            setModel(model);
            setEnabled(model.getSize() > 0);
        } finally {
            updating = false;
        }
    }

    private void choose() {
        Object chosen = getSelectedItem();
        if (!updating && provider != null && chosen instanceof ProjectConfiguration && chosen != provider.getActiveConfiguration()) {
            try {
                activate(provider, (ProjectConfiguration) chosen);
            } catch (IOException | IllegalArgumentException ex) {
                LOG.log(Level.INFO, "Configuration not set: " + chosen, ex);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <C extends ProjectConfiguration> void activate(ProjectConfigurationProvider<C> p, ProjectConfiguration c)
            throws IOException {
        p.setActiveConfiguration((C) c);
    }
}
