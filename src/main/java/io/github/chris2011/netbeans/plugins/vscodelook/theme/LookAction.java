package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import java.awt.event.ActionEvent;
import java.util.Map;
import javax.swing.AbstractAction;

/** View › Appearance: dark or light, and the zoom of the whole IDE. Made by the layer, whose attribute {@code what} says which. */
public final class LookAction extends AbstractAction {

    private final String what;

    private LookAction(String what, String title) {
        super(title);
        this.what = what;
    }

    /** For the layer ({@code instanceCreate}). */
    public static LookAction create(Map<String, ?> attributes) {
        return new LookAction((String) attributes.get("what"), (String) attributes.get("displayName"));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        switch (what) {
            case "theme":
                ThemeSwitch.toggle();
                break;
            case "zoomIn":
                Zoom.step(1);
                break;
            case "zoomOut":
                Zoom.step(-1);
                break;
            default:
                Zoom.step(0);
        }
    }
}
