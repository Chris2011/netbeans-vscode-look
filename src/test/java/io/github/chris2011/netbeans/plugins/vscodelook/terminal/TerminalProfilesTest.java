package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

public class TerminalProfilesTest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void wslListIsUtf16WithBomAndNuls() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {(byte) 0xFF, (byte) 0xFE});
        out.write("Ubuntu-24.04\r\ndocker-desktop\r\n\r\n".getBytes(StandardCharsets.UTF_16LE));
        assertEquals(List.of("Ubuntu-24.04", "docker-desktop"), TerminalProfiles.parseWslList(out.toByteArray()));
    }

    @Test
    public void etcShellsWithoutCommentsAndBlanks() {
        assertEquals(List.of("/bin/sh", "/bin/bash", "/usr/bin/fish"),
                TerminalProfiles.parseShells("# List of acceptable shells\n/bin/sh\n\n/bin/bash\n  /usr/bin/fish  \n"));
    }

    @Test
    public void windowsProfiles() {
        Assume.assumeTrue(TerminalProfiles.isWindows());
        List<TerminalProfiles.Profile> list = TerminalProfiles.windows(p -> null, () -> List.of("Ubuntu", "Debian"));
        assertEquals("CMD", list.get(0).name);
        assertEquals("its name before", "CMD", TerminalProfiles.named("Command Prompt").name);
        assertTrue(list.stream().anyMatch(p -> p.name.equals("Windows PowerShell")));
        if (new File(System.getenv().getOrDefault("SystemRoot", "C:\\Windows"), "System32\\wsl.exe").isFile()) {
            TerminalProfiles.Profile ubuntu = list.stream().filter(p -> p.name.equals("Ubuntu (WSL)")).findFirst().orElseThrow();
            assertEquals(List.of("-d", "Ubuntu"), ubuntu.command.subList(1, 3));
        }
    }

    @Test
    public void sshHostsAreRememberedNewestFirst() {
        TerminalProfiles.rememberSshHost("a@one");
        TerminalProfiles.rememberSshHost("b@two");
        TerminalProfiles.rememberSshHost("a@one");
        assertEquals(List.of("a@one", "b@two"), TerminalProfiles.sshHosts());
        assertEquals("SSH: b@two", TerminalProfiles.ssh("b@two").name);
        assertEquals("b@two", TerminalProfiles.ssh("b@two").command.get(1));
    }
}
