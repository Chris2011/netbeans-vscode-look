package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.util.Utilities;

/** File &gt; Project Groups..., in the place of NetBeans' own (layer.xml): our dialog. */
public final class GroupsAction extends AbstractAction {

    /** Null: the window in use. */
    private final ProjectScope scope;

    public GroupsAction() { // for the layer
        this(null);
    }

    private GroupsAction(ProjectScope scope) {
        super("Project Gro&ups...");
        this.scope = scope;
    }

    public static Action create(ProjectScope scope) {
        return new GroupsAction(scope);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        List<java.io.File> selected = new ArrayList<>(GroupsMenu.dirs(Utilities.actionsGlobalContext()));
        // one is selected nearly always; several were chosen
        GroupPanel.show(scope != null ? scope : ProjectScope.active(), null, selected.size() > 1 ? selected : List.of());
    }
}
