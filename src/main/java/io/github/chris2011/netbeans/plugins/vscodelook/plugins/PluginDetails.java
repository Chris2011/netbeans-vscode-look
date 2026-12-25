package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.netbeans.api.autoupdate.UpdateElement;
import org.netbeans.api.autoupdate.UpdateUnit;

/** The column at the right of the page of a plugin: versions, dates, size, license, links. */
final class PluginDetails {

    private PluginDetails() {
    }

    /** What the installed version says, else the one in the catalog; "" when neither does. */
    static String of(PluginModel.Entry plugin, Function<UpdateElement, String> value) {
        UpdateUnit u = (UpdateUnit) plugin.unit;
        List<UpdateElement> all = new ArrayList<>(u.getAvailableUpdates());
        if (u.getInstalled() != null) {
            all.add(0, u.getInstalled());
        }
        return all.stream().map(value).filter(s -> s != null && !s.isBlank()).findFirst().orElse("");
    }

    /** As HTML. */
    static String html(PluginModel.Entry shown) {
        StringBuilder out = new StringBuilder("<h3>Details</h3>");
        row(out, "Identifier", shown.codeName);
        row(out, "Installed version", shown.installedVersion);
        row(out, "Newest version", shown.availableVersion);
        row(out, "Released", of(shown, UpdateElement::getDate));
        if (shown.installed() && shown.added > 0) {
            row(out, "Installed on", java.time.format.DateTimeFormatter.ISO_LOCAL_DATE.format(
                    java.time.Instant.ofEpochMilli(shown.added).atZone(java.time.ZoneId.systemDefault())));
        }
        UpdateUnit u = (UpdateUnit) shown.unit;
        if (!u.getAvailableUpdates().isEmpty() && u.getAvailableUpdates().get(0).getDownloadSize() > 0) {
            row(out, "Download size", String.format("%,d KB", u.getAvailableUpdates().get(0).getDownloadSize() / 1024));
        }
        String license = of(shown, UpdateElement::getLicence).strip().lines().findFirst().orElse("").strip(); // the id is a checksum
        row(out, "License", license.length() > 60 || license.startsWith("<") ? "" : license);
        row(out, "Source", of(shown, UpdateElement::getSource));
        String home = of(shown, UpdateElement::getHomepage);
        if (home.matches("https?://[^\\s\"<>]+")) {
            out.append("<p><a href=\"").append(home).append("\">Homepage</a></p>");
        }
        if (shown.portalId > 0) {
            out.append("<p><a href=\"").append(PluginPortal.SITE).append("catalogue/?id=").append(shown.portalId).append("\">NetBeans Plugin Portal</a></p>");
        }
        return out.toString();
    }

    private static void row(StringBuilder out, String name, String value) {
        if (value != null && !value.isBlank()) {
            out.append("<p><b>").append(name).append("</b><br>").append(value.replace("&", "&amp;").replace("<", "&lt;")).append("</p>");
        }
    }
}
