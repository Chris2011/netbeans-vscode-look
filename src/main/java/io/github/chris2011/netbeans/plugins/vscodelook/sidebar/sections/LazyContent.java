package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import java.awt.BorderLayout;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Content of a collapsed section, built when the section is first shown (startup: Files and Favorites stay collapsed,
 * so their trees are not built). Stays the same component afterwards, so moving the section keeps its state.
 */
public final class LazyContent extends JPanel {

    private final Supplier<JComponent> factory;
    private JComponent real;

    public LazyContent(Supplier<JComponent> factory) {
        super(new BorderLayout());
        this.factory = factory;
    }

    /** Builds the content on first call. */
    public JComponent realize() {
        if (real == null) {
            real = factory.get();
            add(real, BorderLayout.CENTER);
            revalidate();
        }
        return real;
    }

    public boolean isRealized() {
        return real != null;
    }
}
