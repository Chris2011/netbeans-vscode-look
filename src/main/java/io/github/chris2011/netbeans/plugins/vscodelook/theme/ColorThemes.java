package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.IntelliJTheme;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import javax.swing.UIDefaults;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/**
 * The themes to choose from (SPEC.md 2z): VS Code's, those of FlatLaf itself, and the IntelliJ themes FlatLaf shows in its
 * demo, as {@code *.theme.json} files. VS Code's colors come from {@code config/LookAndFeel/FlatLaf.properties}, which NetBeans
 * gives to FlatLaf for every theme; it is taken away while another theme is used.
 */
public final class ColorThemes {

    /** Option: the id of the theme; {@link #VS_CODE}: dark or light, as the button in the title bar says. */
    public static final String KEY = "colorTheme";
    public static final String VS_CODE = "";
    private static final String FLATLAF = "FlatLaf ";
    private static final String FOLDER = "flatlaf/";
    /** Colors with a meaning, which are not of a theme. */
    private static final String[] MEANING = {"VSCodeLook.git.", "VSCodeLook.findMatchBackground", "nb.versioning.", "nb.diff.", "nb.debugger."};

    private ColorThemes() {
    }

    /** Id and name. */
    public static Map<String, String> choices() {
        Map<String, String> all = new LinkedHashMap<>();
        all.put(VS_CODE, "VS Code (dark or light)");
        for (String name : new String[] {"Light", "Dark", "IntelliJ", "Darcula", "macOS Light", "macOS Dark"}) {
            all.put(FLATLAF + name, FLATLAF + name);
        }
        Map<String, String> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        read(FOLDER + "themes.properties").forEach((file, name) -> files.put((String) name, (String) file));
        files.forEach((name, file) -> all.put(file, name));
        return all;
    }

    /** A new look and feel for the theme; {@code dark} counts only for VS Code's. Null: there is no such theme. */
    static FlatLaf create(String id, boolean dark) {
        if (id.equals(VS_CODE)) {
            return dark ? new FlatDarkLaf() : new FlatLightLaf();
        }
        FlatLaf laf = id.startsWith(FLATLAF) ? own(id.substring(FLATLAF.length())) : fromFile(id);
        if (laf != null) {
            laf.setExtraDefaults(extra(laf.isDark()));
        }
        return laf;
    }

    /** All values of a theme that need not be the one in use; null: there is no such theme. Call on the EDT. */
    static UIDefaults defaults(String id, boolean dark) {
        FlatLaf laf = create(id, dark);
        if (laf == null) {
            return null;
        }
        boolean shown = ThemeSwitch.shown().equals(VS_CODE);
        if (id.equals(VS_CODE) == shown) {
            return laf.getDefaults();
        }
        vsCodeColors(!shown);
        try {
            return laf.getDefaults();
        } finally {
            vsCodeColors(shown);
        }
    }

    private static FlatLaf own(String name) {
        switch (name) {
            case "Light":
                return new FlatLightLaf();
            case "Dark":
                return new FlatDarkLaf();
            case "IntelliJ":
                return new FlatIntelliJLaf();
            case "Darcula":
                return new FlatDarculaLaf();
            case "macOS Light":
                return new FlatMacLightLaf();
            case "macOS Dark":
                return new FlatMacDarkLaf();
            default:
                return null;
        }
    }

    private static FlatLaf fromFile(String id) {
        if (!read(FOLDER + "themes.properties").containsKey(id)) {
            return null;
        }
        try (InputStream in = ColorThemes.class.getResourceAsStream(FOLDER + id + ".theme.json")) {
            return in == null ? null : IntelliJTheme.createLaf(in);
        } catch (IOException ex) {
            throw new IllegalStateException(id, ex); // in our own module
        }
    }

    /** What the VS Code Look needs beside the colors of the theme: its sizes, and its own keys. */
    static Map<String, String> extra(boolean dark) {
        Map<String, String> extra = new HashMap<>();
        String prefix = dark ? "[dark]" : "[light]";
        read("LookAndFeel/FlatLaf.properties").forEach((k, v) -> {
            String key = (String) k;
            String value = (String) v;
            if (key.startsWith(prefix)) {
                key = key.substring(prefix.length());
                boolean color = value.matches(".*[#@$].*");
                if (!color || value.startsWith("#") && !key.contains("tooltip") && startsWithOne(key, MEANING)) {
                    extra.put(key, value);
                }
            }
        });
        read("ThemeKeys.properties").forEach((k, v) -> extra.put((String) k, (String) v));
        return extra;
    }

    private static boolean startsWithOne(String key, String[] starts) {
        for (String s : starts) {
            if (key.startsWith(s)) {
                return true;
            }
        }
        return false;
    }

    private static Properties read(String resource) {
        Properties p = new Properties();
        try (InputStream in = ColorThemes.class.getResourceAsStream(resource)) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new IllegalStateException(resource, ex); // in our own module
        }
        return p;
    }

    /** VS Code's colors for the next look and feel, or not. The same places that NetBeans tells FlatLaf at its start. */
    static void vsCodeColors(boolean on) {
        try {
            FileObject folder = FileUtil.getConfigFile("LookAndFeel");
            URL[] places = {folder == null ? null : folder.toURL(), URI.create("nbfs://nbhost/SystemFileSystem/LookAndFeel/").toURL()};
            for (URL place : places) {
                if (place != null) {
                    FlatLaf.unregisterCustomDefaultsSource(place);
                    if (on) {
                        FlatLaf.registerCustomDefaultsSource(place);
                    }
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
