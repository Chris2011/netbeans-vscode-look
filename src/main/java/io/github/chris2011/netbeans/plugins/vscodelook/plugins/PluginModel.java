package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.openide.modules.SpecificationVersion;

/** The rows of the Plugins view and how they are grouped and filtered (SPEC.md 2.5b), free of the autoupdate runtime. */
public final class PluginModel {

    /** One plugin: what is installed and the newest version a catalog offers (either may be null). */
    public static final class Entry {
        public final String codeName;
        final String name;
        final String description;
        /** The description as one line of plain text, " " without one. */
        final String summary;
        final String category;
        final String installedVersion;
        final String availableVersion;
        final boolean enabled;
        /** The autoupdate unit behind it; null in tests. */
        final Object unit;
        /** NetBeans lets it be disabled or enabled; deleted. */
        boolean canSwitch = true;
        boolean canDelete = true;
        /** Already changed, the restart is still to come. */
        boolean pending;
        /** On the Plugin Portal, -1: not known there. */
        int downloads = -1;
        /** Its number there, 0: not known there. */
        int portalId;
        /** For "Recently Added": when it was installed; for others the number the portal gave it. */
        long added;

        Entry(String codeName, String name, String description, String category, String installedVersion,
                String availableVersion, boolean enabled, Object unit) {
            this.codeName = codeName;
            this.name = name == null || name.isBlank() ? codeName : name;
            this.description = description == null ? "" : description;
            String text = this.description.replaceAll("<[^>]*>|&nbsp;", " ").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
            this.summary = text.isEmpty() ? " " : text.length() > 200 ? text.substring(0, 200) : text;
            this.category = category == null ? "" : category;
            this.installedVersion = installedVersion;
            this.availableVersion = availableVersion;
            this.enabled = enabled;
            this.unit = unit;
        }

        boolean installed() {
            return installedVersion != null;
        }

        /** Installed and a catalog has a higher specification version. */
        boolean hasUpdate() {
            return installed() && availableVersion != null && newer(availableVersion, installedVersion);
        }

        /** Label of the main action on the right of the row. */
        String primaryAction() {
            if (pending) {
                return "Restart";
            }
            if (hasUpdate()) {
                return "Update";
            }
            return installed() ? "" : "Install";
        }

        String switchAction() {
            return !installed() || pending ? "" : enabled ? "Disable" : "Enable";
        }

        String deleteAction() {
            return !installed() || pending ? "" : "Delete";
        }
    }

    /** The three sections of the view. */
    public static final class Groups {
        public final List<Entry> installed = new ArrayList<>();
        final List<Entry> updates = new ArrayList<>();
        final List<Entry> available = new ArrayList<>();
    }

    private PluginModel() {
    }

    /** 257196 as "257K". */
    static String shortCount(int n) {
        return n < 1000 ? String.valueOf(n) : n < 1_000_000 ? n / 1000 + "K" : n / 100_000 / 10.0 + "M";
    }

    static boolean newer(String candidate, String current) {
        try {
            return new SpecificationVersion(candidate).compareTo(new SpecificationVersion(current)) > 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean matches(Entry e, String query) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String q = query.trim().toLowerCase(Locale.ROOT);
        return (e.name + "\n" + e.codeName + "\n" + e.category + "\n" + e.description).toLowerCase(Locale.ROOT).contains(q);
    }

    static Groups group(List<Entry> entries, String query) {
        return group(entries, query, "name");
    }

    /** Installed plugins, those of them with an update, and plugins not installed yet; each in the order {@code sort}. */
    static Groups group(List<Entry> entries, String query, String sort) {
        Groups g = new Groups();
        for (Entry e : entries) {
            if (!matches(e, query)) {
                continue;
            }
            if (e.installed()) {
                g.installed.add(e);
                if (e.hasUpdate()) {
                    g.updates.add(e);
                }
            } else if (e.availableVersion != null) {
                g.available.add(e);
            }
        }
        Comparator<Entry> byName = Comparator.comparing(e -> e.name, String.CASE_INSENSITIVE_ORDER);
        Comparator<Entry> order = switch (sort) {
            case "downloads" -> Comparator.comparingInt((Entry e) -> -e.downloads).thenComparing(byName);
            case "added" -> Comparator.comparingLong((Entry e) -> -e.added).thenComparing(byName);
            case "enabled" -> Comparator.comparing((Entry e) -> e.installed() && !e.enabled).thenComparing(byName);
            case "disabled" -> Comparator.comparing((Entry e) -> e.enabled).thenComparing(byName);
            default -> byName;
        };
        g.installed.sort(order);
        g.updates.sort(order);
        g.available.sort(order);
        return g;
    }
}
