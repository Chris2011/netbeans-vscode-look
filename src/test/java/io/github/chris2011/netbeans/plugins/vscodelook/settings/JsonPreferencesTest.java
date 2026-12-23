package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.prefs.PreferenceChangeListener;
import org.junit.After;
import org.junit.Test;
import org.openide.filesystems.FileLock;
import org.openide.filesystems.FileObject;

/** settings.json (SPEC.md 2e.3): categories, round trip, edits by hand reach the listeners. */
public class JsonPreferencesTest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void formatGroupsSettingsByCategoryAndKeepsStateApart() throws Exception {
        Map<String, String> v = new HashMap<>();
        v.put(Settings.MULTIPLE_VIEWS, "true");
        v.put("terminal.defaultProfile", "PowerShell");
        v.put("expanded.explorer.files", "false");
        String json = JsonPreferences.format(v);
        assertTrue(json, json.contains("\"sideBar\": {\n    \"multipleViews\": true,"));
        assertTrue(json, json.contains("\"terminal\": {\n    \"defaultProfile\": \"PowerShell\""));
        assertTrue(json, json.contains("\"state\": {\n    \"expanded.explorer.files\": \"false\"\n  }"));
        Map<String, String> back = JsonPreferences.parse(json);
        assertEquals("true", back.get(Settings.MULTIPLE_VIEWS));
        assertEquals("PowerShell", back.get("terminal.defaultProfile"));
        assertEquals("false", back.get("expanded.explorer.files"));
        assertEquals("burger", back.get(Settings.MENU)); // defaults are written out, too
    }

    @Test
    public void preferencesWriteTheFile() throws Exception {
        Settings.prefs().putBoolean(Settings.MULTIPLE_VIEWS, true);
        String text = JsonPreferences.get().file().asText("UTF-8");
        assertTrue(text, text.contains("\"multipleViews\": true"));
        SettingDef multiple = SettingsRegistry.byKey(Settings.MULTIPLE_VIEWS);
        assertTrue(multiple.isModified());
        multiple.set("false"); // the default: removed, as if never set
        assertFalse(multiple.isModified());
    }

    @Test
    public void editingTheFileByHandReachesListeners() throws Exception {
        CountDownLatch changed = new CountDownLatch(1);
        PreferenceChangeListener l = e -> {
            if (Settings.MENU.equals(e.getKey()) && "full".equals(e.getNewValue())) {
                changed.countDown();
            }
        };
        Settings.prefs().addPreferenceChangeListener(l);
        try {
            FileObject f = JsonPreferences.get().file();
            String text = f.asText("UTF-8").replace("\"menu\": \"burger\"", "\"menu\": \"full\"");
            FileLock lock = f.lock();
            try (OutputStream out = f.getOutputStream(lock)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            } finally {
                lock.releaseLock();
            }
            assertTrue("listener told", changed.await(5, TimeUnit.SECONDS));
            assertEquals(Settings.MENU_FULL, Settings.menu());
        } finally {
            Settings.prefs().removePreferenceChangeListener(l);
        }
    }

    @Test
    public void theOldOptionOfTheMenuIsTakenOver() throws Exception {
        assertEquals("full", JsonPreferences.parse("{\"titleBar\": {\"burgerMenu\": false}}").get(Settings.MENU));
        Map<String, String> burger = JsonPreferences.parse("{\"titleBar\": {\"burgerMenu\": true}}");
        assertTrue(burger.toString(), burger.isEmpty());
        assertEquals("overflow", JsonPreferences.parse("{\"titleBar\": {\"burgerMenu\": false, \"menu\": \"overflow\"}}").get(Settings.MENU));
    }

    @Test
    public void everyCategoryHasSettingsAndATitle() {
        for (String c : SettingsRegistry.CATEGORIES.keySet()) {
            assertFalse(c, SettingsRegistry.inCategory(c).isEmpty());
        }
        for (SettingDef d : SettingsRegistry.ALL) {
            assertTrue(d.key, SettingsRegistry.CATEGORIES.containsKey(d.category));
            assertFalse(d.key, d.title.isEmpty() || d.description.isEmpty());
        }
    }

    /** Every step of a dragged edge stores its size: written once, later, and never replaced by the older file. */
    @Test
    public void manyChangesAreWrittenOnceInTheBackground() throws Exception {
        FileObject f = JsonPreferences.get().file();
        java.util.concurrent.atomic.AtomicInteger writes = new java.util.concurrent.atomic.AtomicInteger();
        org.openide.filesystems.FileChangeAdapter count = new org.openide.filesystems.FileChangeAdapter() {
            @Override
            public void fileChanged(org.openide.filesystems.FileEvent fe) {
                writes.incrementAndGet();
            }
        };
        f.addFileChangeListener(count);
        for (int i = 0; i <= 200; i++) {
            Settings.prefs().putInt("sectionSize.test", i);
        }
        JsonPreferences.get().reload(); // the file still has the old values
        assertTrue("kept", Settings.prefs().getInt("sectionSize.test", -1) == 200);
        Settings.prefs().flush();
        f.removeFileChangeListener(count);
        assertTrue(f.asText("UTF-8"), f.asText("UTF-8").contains("\"sectionSize.test\": \"200\""));
        assertTrue("writes: " + writes, writes.get() <= 2);
        Settings.prefs().remove("sectionSize.test");
        Settings.prefs().flush();
    }
}
