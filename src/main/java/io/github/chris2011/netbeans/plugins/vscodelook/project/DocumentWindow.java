package io.github.chris2011.netbeans.plugins.vscodelook.project;

import org.openide.loaders.DataObject;
import org.openide.util.lookup.ServiceProvider;
import org.openide.windows.Mode;
import org.openide.windows.ModeSelector;
import org.openide.windows.TopComponent;

/**
 * The window a document opens in: the one of its project, else the one in use. NetBeans takes the main window, also for
 * what is opened from another one ({@link ProjectWindows#place} would move it from there, with the main window in front).
 */
@ServiceProvider(service = ModeSelector.class)
public final class DocumentWindow implements ModeSelector {

    @Override
    public Mode selectModeForOpen(TopComponent tc, Mode preselected) {
        DataObject d = tc.getLookup().lookup(DataObject.class);
        return d == null ? null : ProjectWindows.modeForOpen(d.getPrimaryFile(), preselected);
    }
}
