package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.netbeans.api.autoupdate.InstallSupport;
import org.netbeans.api.autoupdate.OperationContainer;
import org.netbeans.api.autoupdate.OperationException;
import org.netbeans.api.autoupdate.OperationSupport;
import org.netbeans.api.autoupdate.UpdateElement;
import org.netbeans.api.autoupdate.UpdateManager;
import org.netbeans.api.autoupdate.UpdateUnit;
import org.netbeans.api.autoupdate.UpdateUnitProviderFactory;
import org.netbeans.modules.autoupdate.ui.api.PluginManager;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;

/** Reads plugins from the autoupdate API and runs install/update/enable/disable/uninstall (SPEC.md 2.5b). */
public final class Plugins {

    private Plugins() {
    }

    /**
     * All user-visible plugins as rows: kit modules, one per plugin like VS Code lists extensions (the Plugins dialog's
     * detail view). Features would group several plugins into one row and hide third-party ones.
     */
    static List<PluginModel.Entry> entries() {
        return entries(UpdateManager.getDefault().getUpdateUnits(UpdateManager.TYPE.KIT_MODULE));
    }

    static List<PluginModel.Entry> entries(List<UpdateUnit> units) {
        List<PluginModel.Entry> rows = new ArrayList<>();
        for (UpdateUnit u : units) {
            UpdateElement installed = u.getInstalled();
            UpdateElement newest = u.getAvailableUpdates().isEmpty() ? null : u.getAvailableUpdates().get(0);
            UpdateElement shown = installed != null ? installed : newest;
            if (shown == null) {
                continue;
            }
            rows.add(new PluginModel.Entry(u.getCodeName(), shown.getDisplayName(), shown.getDescription(),
                    shown.getCategory(), installed == null ? null : installed.getSpecificationVersion(),
                    newest == null ? null : newest.getSpecificationVersion(),
                    installed != null && installed.isEnabled(), u));
        }
        return rows;
    }

    /** Reloads the catalogs of all update centers (network); afterwards {@link #entries()} sees new versions. */
    static void refreshCatalogs() throws IOException {
        UpdateUnitProviderFactory.getDefault().refreshProviders(null, true);
    }

    /** The plugins inside local .nbm files, as the Plugins dialog's "Downloaded" tab reads them. */
    public static List<UpdateUnit> unitsFromFiles(File... nbms) {
        return UpdateUnitProviderFactory.getDefault().create("vscodelook-local-" + System.nanoTime(), nbms)
                .getUpdateUnits();
    }

    /**
     * Install or update through the standard NetBeans wizard (licenses, download, restart), all in one go. With several
     * plugins, one whose dependencies are missing is left out and named, so it does not hold up the others. On the EDT.
     */
    static void installOrUpdate(List<UpdateUnit> units) {
        OperationContainer<InstallSupport> install = OperationContainer.createForInstall();
        OperationContainer<InstallSupport> update = OperationContainer.createForUpdate();
        for (UpdateUnit u : units) {
            if (u.getAvailableUpdates().isEmpty()) {
                continue;
            }
            UpdateElement newest = u.getAvailableUpdates().get(0);
            OperationContainer<InstallSupport> c = u.getInstalled() == null ? install : update;
            if (c.canBeAdded(u, newest)) {
                c.add(u, newest);
            }
        }
        List<String> skipped = new ArrayList<>();
        if (units.size() > 1) {
            removeBroken(install, skipped); // after adding all: one update may bring what another one needs
            removeBroken(update, skipped);
        }
        if (!install.listAll().isEmpty()) {
            PluginManager.openInstallWizard(install);
        }
        if (!update.listAll().isEmpty()) {
            PluginManager.openInstallWizard(update);
        }
        if (!skipped.isEmpty()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                    "Not updated, dependencies are missing:\n" + String.join("\n", skipped)));
        } else if (install.listAll().isEmpty() && update.listAll().isEmpty()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message("Nothing to install: the plugins are "
                    + "already installed in this version or need missing dependencies."));
        }
    }

    private static void removeBroken(OperationContainer<InstallSupport> c, List<String> skipped) {
        for (OperationContainer.OperationInfo<InstallSupport> info : new ArrayList<>(c.listAll())) {
            if (!info.getBrokenDependencies().isEmpty()) {
                skipped.add(info.getUpdateElement().getDisplayName());
                c.remove(info);
            }
        }
    }

    public enum Direct { ENABLE, DISABLE, UNINSTALL }

    /** Enable, disable or uninstall right away; asks for a restart when NetBeans needs one. Not on the EDT. */
    static void run(Direct op, UpdateUnit unit) throws OperationException {
        OperationContainer<OperationSupport> c = op == Direct.ENABLE ? OperationContainer.createForEnable()
                : op == Direct.DISABLE ? OperationContainer.createForDisable() : OperationContainer.createForUninstall();
        UpdateElement installed = unit.getInstalled();
        if (installed == null || !c.canBeAdded(unit, installed)) {
            throw new IllegalStateException(op.name().toLowerCase() + " is not possible for " + unit.getCodeName());
        }
        c.add(unit, installed);
        OperationSupport support = c.getSupport();
        OperationSupport.Restarter restarter = support.doOperation(null);
        if (restarter != null) {
            support.doRestartLater(restarter);
            ThemeInstaller.askForRestart("Restart NetBeans to finish: " + op.name().toLowerCase() + " "
                    + installed.getDisplayName(), "Click to restart now.");
        }
    }
}
