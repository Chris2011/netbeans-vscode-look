package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.netbeans.api.autoupdate.InstallSupport;
import org.netbeans.api.autoupdate.OperationContainer;
import org.netbeans.api.autoupdate.OperationException;
import org.netbeans.api.autoupdate.OperationSupport;
import org.netbeans.api.autoupdate.UpdateElement;
import org.netbeans.api.autoupdate.UpdateManager;
import org.netbeans.api.autoupdate.UpdateUnit;
import org.netbeans.api.autoupdate.UpdateUnitProvider;
import org.netbeans.api.autoupdate.UpdateUnitProviderFactory;
import org.netbeans.modules.autoupdate.ui.api.PluginManager;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.modules.InstalledFileLocator;

/** Reads plugins from the autoupdate API and runs install/update/enable/disable/delete (SPEC.md 2.5b). */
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
        OperationContainer<OperationSupport> enable = OperationContainer.createForEnable();
        OperationContainer<OperationSupport> disable = OperationContainer.createForDisable();
        OperationContainer<OperationSupport> delete = OperationContainer.createForUninstall();
        for (UpdateUnit u : units) {
            UpdateElement installed = u.getInstalled();
            UpdateElement newest = u.getAvailableUpdates().isEmpty() ? null : u.getAvailableUpdates().get(0);
            UpdateElement shown = installed != null ? installed : newest;
            if (shown == null) {
                continue;
            }
            PluginModel.Entry row = new PluginModel.Entry(u.getCodeName(), shown.getDisplayName(), shown.getDescription(),
                    shown.getCategory(), installed == null ? null : installed.getSpecificationVersion(),
                    newest == null ? null : newest.getSpecificationVersion(),
                    installed != null && installed.isEnabled(), u);
            row.pending = u.isPending();
            PluginPortal.Plugin listed = PluginPortal.known.find(row.codeName, row.name);
            row.downloads = listed == null ? -1 : listed.downloads;
            row.portalId = listed == null ? 0 : listed.id;
            row.added = installed != null ? installTime(row.codeName) : listed == null ? 0 : listed.id;
            if (installed != null && !row.pending) {
                row.canSwitch = (row.enabled ? disable : enable).canBeAdded(u, installed);
                row.canDelete = delete.canBeAdded(u, installed);
            }
            rows.add(row);
        }
        return rows;
    }

    /** When this version was installed (NetBeans' own note), 0: not known. */
    private static long installTime(String codeName) {
        File f = InstalledFileLocator.getDefault().locate("update_tracking/" + codeName.replace('.', '-') + ".xml", null, false);
        try {
            Matcher m = Pattern.compile("<module_version\\s[^>]*>").matcher(f == null ? "" : Files.readString(f.toPath()));
            while (m.find()) {
                String time = PluginPortal.attribute(m.group(), "install_time");
                if ("true".equals(PluginPortal.attribute(m.group(), "last")) && !time.isEmpty()) {
                    return Long.parseLong(time);
                }
            }
        } catch (IOException | NumberFormatException ex) {
            // not known
        }
        return 0;
    }

    /** The catalog of the Apache NetBeans Plugin Portal, null without it. */
    static URL portalCatalog() {
        for (UpdateUnitProvider p : UpdateUnitProviderFactory.getDefault().getUpdateUnitProviders(true)) {
            if (p.getName().contains("pluginportal") && p.getProviderURL() != null) {
                return p.getProviderURL();
            }
        }
        return null;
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

    public enum Direct { ENABLE, DISABLE, DELETE }

    /** What {@code op} changes: the plugin and the modules that cannot do without it (or it without them). Not on the EDT. */
    static OperationContainer<OperationSupport> prepare(Direct op, UpdateUnit unit) {
        OperationContainer<OperationSupport> c = op == Direct.ENABLE ? OperationContainer.createForEnable()
                : op == Direct.DISABLE ? OperationContainer.createForDisable() : OperationContainer.createForUninstall();
        UpdateElement installed = unit.getInstalled();
        if (installed == null || unit.isPending() || !c.canBeAdded(unit, installed)) {
            throw new IllegalStateException("NetBeans does not allow it for " + unit.getCodeName());
        }
        for (UpdateElement needed : c.add(unit, installed).getRequiredElements()) {
            UpdateUnit u = needed.getUpdateUnit();
            if (!u.isPending() && c.canBeAdded(u, needed)) {
                c.add(u, needed);
            }
        }
        return c;
    }

    /** Runs what {@link #prepare} collected; asks for a restart when NetBeans needs one. Not on the EDT. */
    static void run(Direct op, String name, OperationContainer<OperationSupport> c) throws OperationException {
        OperationSupport support = c.getSupport();
        OperationSupport.Restarter restarter = support.doOperation(null);
        if (restarter != null) {
            support.doRestartLater(restarter); // done by the restart, see PendingPlugins
            ThemeInstaller.askForRestart("Restart NetBeans to finish: " + op.name().toLowerCase() + " " + name,
                    "Click to restart now.");
        }
    }
}
