package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import org.openide.modules.Places;
import org.openide.util.RequestProcessor;

/**
 * Downloads and age of plugins, from the list of the Apache NetBeans Plugin Portal (SPEC.md 2zl). It has no interface for
 * programs and its catalog does not hold them: the pages of the list are read, once a day while the Plugins view is used.
 * A plugin is found by the file its catalog offers (the portal's artifact with a version), else by its name.
 */
final class PluginPortal {

    static final String SITE = "https://plugins.netbeans.apache.org/";
    private static final long DAY = 24 * 60 * 60 * 1000L;
    private static final RequestProcessor RP = new RequestProcessor(PluginPortal.class.getName(), 1);
    private static final Pattern ROW = Pattern.compile("<h4[^>]*><a href=\"/catalogue/\\?id=(\\d+)\">(.*?)</a></h4>"
            + ".*?ArtifactId:</td><td><b>(.*?)</b>.*?fa-download\"></i>\\s*([\\d,]+)", Pattern.DOTALL);
    private static final Pattern FOUND = Pattern.compile("Found (\\d+) plugins");
    private static final Pattern MODULE = Pattern.compile("<module\\s[^>]*>");

    static volatile PluginPortal known = new PluginPortal(List.of(), Map.of());
    /** The last attempt of this session, also one that failed. */
    private static long tried;

    static final class Plugin {
        final int id;
        final int downloads;
        final String artifact;
        final String name;

        Plugin(int id, int downloads, String artifact, String name) {
            this.id = id;
            this.downloads = downloads;
            this.artifact = artifact;
            this.name = name;
        }
    }

    final List<Plugin> plugins;
    /** Code name of a plugin to the file its catalog offers. */
    final Map<String, String> files;

    PluginPortal(List<Plugin> plugins, Map<String, String> files) {
        this.plugins = plugins;
        this.files = files;
    }

    Plugin find(String codeName, String name) {
        String file = files.get(codeName);
        Plugin best = null;
        for (Plugin p : plugins) { // "nb-java" and "nb-java-decompiler": the longer one fits better
            if (file != null && file.startsWith(p.artifact + "-") && (best == null || p.artifact.length() > best.artifact.length()
                    || p.artifact.equals(best.artifact) && p.downloads > best.downloads)) {
                best = p;
            }
        }
        for (int i = 0; best == null && i < plugins.size(); i++) {
            best = plugins.get(i).name.equalsIgnoreCase(name) ? plugins.get(i) : null;
        }
        return best;
    }

    /** The plugins on one page of the list. */
    static List<Plugin> parse(String html) {
        List<Plugin> out = new ArrayList<>();
        for (Matcher m = ROW.matcher(html); m.find();) {
            out.add(new Plugin(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(4).replace(",", "")), text(m.group(3)), text(m.group(2))));
        }
        return out;
    }

    private static String text(String html) {
        return html.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")
                .replaceAll("\\s+", " ").trim();
    }

    /** Code names and files of an update center's catalog. */
    static Map<String, String> files(String catalog) {
        Map<String, String> out = new HashMap<>();
        for (Matcher m = MODULE.matcher(catalog); m.find();) {
            String file = attribute(m.group(), "distribution");
            out.put(attribute(m.group(), "codenamebase"), file.substring(file.lastIndexOf('/') + 1));
        }
        return out;
    }

    static String attribute(String tag, String name) {
        Matcher m = Pattern.compile("\\b" + name + "=\"([^\"]*)\"").matcher(tag);
        return m.find() ? m.group(1) : "";
    }

    /** One line for each plugin and file. */
    List<String> lines() {
        List<String> out = new ArrayList<>();
        plugins.forEach(p -> out.add(String.join("\t", "plugin", "" + p.id, "" + p.downloads, p.artifact, p.name)));
        files.forEach((code, file) -> out.add(String.join("\t", "file", code, file)));
        return out;
    }

    static PluginPortal of(List<String> lines) {
        PluginPortal out = new PluginPortal(new ArrayList<>(), new HashMap<>());
        for (String line : lines) {
            String[] f = line.split("\t", -1);
            if (f.length == 5) {
                out.plugins.add(new Plugin(Integer.parseInt(f[1]), Integer.parseInt(f[2]), f[3], f[4]));
            } else if (f.length == 3) {
                out.files.put(f[1], f[2]);
            }
        }
        return out;
    }

    /** In the background: what is known from before, then a newer list when it is a day old; {@code changed} after each. */
    static void refresh(URL catalog, Runnable changed) {
        RP.post(() -> {
            File cache = Places.getCacheSubfile("vscodelook-plugin-portal.txt");
            try {
                if (known.plugins.isEmpty() && cache.exists()) {
                    known = of(Files.readAllLines(cache.toPath()));
                    changed.run();
                }
                long now = System.currentTimeMillis();
                if (now - cache.lastModified() > DAY && now - tried > DAY / 24) {
                    tried = now;
                    PluginPortal read = read(catalog);
                    if (!read.plugins.isEmpty()) {
                        known = read;
                        Files.write(cache.toPath(), read.lines());
                        changed.run();
                    }
                }
            } catch (IOException | RuntimeException ex) { // offline, or the portal looks different: without numbers
                Logger.getLogger(PluginPortal.class.getName()).log(Level.INFO, "Plugin Portal not read", ex);
            }
        });
    }

    private static PluginPortal read(URL catalog) throws IOException {
        String first = get(new URL(SITE));
        List<Plugin> all = new ArrayList<>(parse(first));
        Matcher found = FOUND.matcher(first);
        int pages = all.isEmpty() || !found.find() ? 1 : Math.min(100, (Integer.parseInt(found.group(1)) - 1) / all.size() + 1);
        for (int page = 2; page <= pages; page++) {
            all.addAll(parse(get(new URL(SITE + "?page=" + page))));
        }
        return new PluginPortal(all, catalog == null ? Map.of() : files(get(catalog)));
    }

    /** The portal lets a request hang now and then: a second try. */
    private static String get(URL url) throws IOException {
        for (int attempt = 0;; attempt++) {
            try {
                URLConnection c = url.openConnection();
                c.setConnectTimeout(15_000);
                c.setReadTimeout(20_000);
                byte[] b;
                try (java.io.InputStream in = c.getInputStream()) {
                    b = in.readAllBytes();
                }
                if (b.length > 1 && b[0] == 0x1f && b[1] == (byte) 0x8b) {
                    b = new GZIPInputStream(new ByteArrayInputStream(b)).readAllBytes();
                }
                return new String(b, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                if (attempt > 0) {
                    throw ex;
                }
            }
        }
    }
}
