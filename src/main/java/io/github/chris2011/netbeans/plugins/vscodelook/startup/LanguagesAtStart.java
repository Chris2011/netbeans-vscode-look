package io.github.chris2011.netbeans.plugins.vscodelook.startup;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import java.util.zip.CRC32;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.JSONValue;
import org.openide.filesystems.FileUtil;
import org.openide.modules.ModuleInfo;
import org.openide.modules.Modules;
import org.openide.util.NbPreferences;
import org.openide.util.lookup.ServiceProvider;

/**
 * NetBeans deletes and writes again the files of every language with a TextMate grammar at each start, and the start
 * waits for it: half a minute with a hundred languages. They stay in the user directory, so this does it only when the
 * languages, their grammars or NetBeans changed. It takes the place of NetBeans' task, which the layer keeps at
 * {@link #TASK}.
 */
@ServiceProvider(service = Runnable.class, path = "Modules/Start",
        supersedes = "org.netbeans.modules.lsp.client.options.LanguageStorage$StartupHandler")
public final class LanguagesAtStart implements Runnable {

    static final String TASK = "VSCodeLook/NetBeans/TextMateLanguages.instance";
    private static final String DONE = "textMateLanguages";
    private static final Logger LOG = Logger.getLogger(LanguagesAtStart.class.getName());

    @Override
    public void run() {
        String languages = languages();
        Preferences prefs = NbPreferences.forModule(LanguagesAtStart.class);
        String state = state(languages, writer());
        if (FastStart.isOn() && state.equals(prefs.get(DONE, "")) && isWritten(languages)) {
            LOG.info("TextMate languages are as at the last start");
            return;
        }
        Runnable task = FileUtil.getConfigObject(TASK, Runnable.class);
        if (task != null) {
            task.run();
            prefs.put(DONE, state(languages(), writer()));
        }
    }

    /** The version of the module that writes the files. */
    private static String writer() {
        ModuleInfo m = Modules.getDefault().findCodeNameBase("org.netbeans.modules.lsp.client");
        return m == null ? "" : m.getSpecificationVersion() + " " + m.getImplementationVersion();
    }

    /** As the options page of NetBeans (Editor, Language Servers) keeps them. */
    private static String languages() {
        return NbPreferences.root().node("org/netbeans/modules/lsp/client").get("language.descriptions", "[]");
    }

    /** Another one whenever a language, the content of a grammar or icon, or NetBeans is another one. */
    static String state(String languages, String writer) {
        CRC32 crc = new CRC32();
        crc.update(writer.getBytes(StandardCharsets.UTF_8));
        if (JSONValue.parse(languages) instanceof JSONArray all) {
            for (Object l : all) {
                crc.update(content(l).getBytes(StandardCharsets.UTF_8));
                for (String key : new String[] {"syntaxGrammar", "icon"}) {
                    Object path = l instanceof JSONObject o ? o.get(key) : null;
                    try {
                        if (path != null && new File(path.toString()).isFile()) {
                            crc.update(Files.readAllBytes(new File(path.toString()).toPath()));
                        }
                    } catch (IOException ex) {
                        LOG.log(Level.FINE, null, ex); // counts as missing
                    }
                }
            }
        }
        return Long.toHexString(crc.getValue());
    }

    /** The same for "", false and a missing value, and for any order: a plugin may write the list its own way. */
    private static String content(Object language) {
        Map<Object, Object> values = new TreeMap<>();
        if (language instanceof JSONObject o) {
            for (Object key : o.keySet()) {
                String value = String.valueOf(o.get(key));
                if (!List.of("", "null", "false").contains(value)) {
                    values.put(key, value);
                }
            }
        }
        return values.toString();
    }

    /** The files of every language are there. */
    private static boolean isWritten(String languages) {
        if (JSONValue.parse(languages) instanceof JSONArray all) {
            for (Object l : all) {
                if (l instanceof JSONObject o && FileUtil.getConfigFile("Services/MIMEResolver/" + o.get("id") + ".xml") == null) {
                    return false;
                }
            }
        }
        return true;
    }
}
