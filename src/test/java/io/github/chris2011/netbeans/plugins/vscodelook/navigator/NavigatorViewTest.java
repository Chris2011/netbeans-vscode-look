package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import static org.junit.Assert.assertEquals;

import javax.swing.SwingUtilities;
import org.junit.Test;
import org.openide.loaders.DataObject;

/** The Navigator without NetBeans' panels. */
public class NavigatorViewTest {

    /** Was a NullPointerException: an empty List.of() cannot be asked for null. */
    @Test
    public void noFileIsOpen() throws Exception {
        SwingUtilities.invokeAndWait(() -> assertEquals("none", new NavigatorView((DataObject) null, () -> { }).state()));
    }
}
