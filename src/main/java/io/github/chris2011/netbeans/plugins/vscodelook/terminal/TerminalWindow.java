package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import java.awt.BorderLayout;
import org.openide.windows.TopComponent;

/** The terminals of the main window, as a window of NetBeans' bottom area. */
@TopComponent.Description(preferredID = TerminalWindow.ID, persistenceType = TopComponent.PERSISTENCE_NEVER)
@TopComponent.Registration(mode = "output", openAtStartup = false)
public final class TerminalWindow extends TopComponent {

    /** Not the id of earlier versions: profiles remember another class for that one. */
    public static final String ID = "vscodelook-terminal-window";

    /** Set while the window opens for the main window, also when a project window is in front. */
    public static final String STAYS = "vscodelook.staysInMainWindow";

    public final TerminalPanel panel = new TerminalPanel();

    public TerminalWindow() {
        setName("Terminal");
        setLayout(new BorderLayout());
        add(panel);
        panel.setHost(new TerminalPanel.Host() {
            @Override
            public boolean isShown() {
                return isOpened();
            }

            @Override
            public void show(boolean activate) {
                if (activate) {
                    open();
                    requestActive();
                } else {
                    putClientProperty(STAYS, true);
                    open();
                    requestVisible();
                    putClientProperty(STAYS, null);
                }
            }

            @Override
            public void hide() {
                close();
            }
        });
        TerminalStore.attach(TerminalStore.MAIN, panel);
    }

    @Override
    public boolean requestFocusInWindow() {
        TerminalSession s = panel.focused();
        return s != null ? s.component.requestFocusInWindow() : super.requestFocusInWindow();
    }
}
