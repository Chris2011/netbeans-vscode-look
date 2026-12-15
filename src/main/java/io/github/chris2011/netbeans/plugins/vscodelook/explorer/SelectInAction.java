package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.SwingUtilities;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.LookupListener;
import org.openide.util.Utilities;
import org.openide.util.WeakListeners;

/** Select in Projects, Files or Favorites: the file of the context (editor, tab, selected node) in our section. */
final class SelectInAction extends AbstractAction implements ContextAwareAction {

    private final String section;
    private final Object name;
    private final Lookup.Result<FileObject> files;
    private final Lookup.Result<DataObject> objects;
    /** Strong reference: the results hold it weakly. */
    private final LookupListener listener = e -> SwingUtilities.invokeLater(this::update);

    SelectInAction(String section, Object name) {
        this(section, name, Utilities.actionsGlobalContext());
    }

    private SelectInAction(String section, Object name, Lookup context) {
        this.section = section;
        this.name = name;
        putValue(Action.NAME, name);
        files = context.lookupResult(FileObject.class);
        objects = context.lookupResult(DataObject.class);
        files.addLookupListener(WeakListeners.create(LookupListener.class, listener, files));
        objects.addLookupListener(WeakListeners.create(LookupListener.class, listener, objects));
        update();
    }

    private void update() {
        setEnabled(file() != null);
    }

    private FileObject file() {
        for (FileObject f : files.allInstances()) {
            return f;
        }
        for (DataObject d : objects.allInstances()) {
            return d.getPrimaryFile();
        }
        return null;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        FileObject f = file();
        if (f != null) {
            Reveal.file(section, f);
        }
    }

    @Override
    public Action createContextAwareInstance(Lookup context) {
        return new SelectInAction(section, name, context);
    }
}
