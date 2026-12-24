package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * The shells the integrated terminal can start (SPEC.md 2c): found on this machine once, then cached.
 * Windows: cmd, Windows PowerShell, PowerShell 7, Git Bash, every WSL distribution, MSYS2, Cygwin, zsh/fish on the PATH.
 * Linux/macOS: /etc/shells and $SHELL. Remote: SSH to remembered hosts, plus "SSH…" which asks for a host.
 */
public final class TerminalProfiles {

    /** One way to start a shell. {@code command} null means "ask for an SSH host". */
    public static final class Profile {
        public final String name;
        public final List<String> command;
        final Map<String, String> env;

        Profile(String name, List<String> command, Map<String, String> env) {
            this.name = name;
            this.command = command;
            this.env = env;
        }

        boolean asksForHost() {
            return command == null;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final String CMD = "CMD";
    static final String SSH_ASK = "SSH\u2026";
    private static final String SSH_PREFIX = "SSH: ";
    static final String PREF_DEFAULT = "terminal.defaultProfile";
    static final String PREF_SSH_HOSTS = "terminal.sshHosts";
    private static volatile List<Profile> detected;

    private TerminalProfiles() {
    }

    /** All profiles: local shells (detected once) plus the SSH ones. */
    public static List<Profile> all() {
        List<Profile> local = detected;
        if (local == null) {
            local = detected = isWindows() ? windows(TerminalProfiles::which, TerminalProfiles::wslDistributions) : unix();
        }
        List<Profile> list = new ArrayList<>(local);
        if (which("ssh") != null || isWindows() && new File(System.getenv().getOrDefault("SystemRoot", "C:\\Windows"),
                "System32\\OpenSSH\\ssh.exe").isFile()) {
            for (String host : sshHosts()) {
                list.add(ssh(host));
            }
            list.add(new Profile(SSH_ASK, null, Map.of()));
        }
        return list;
    }

    /** The user's default profile, else the first one (cmd / $SHELL). */
    public static Profile preferred() {
        String name = current(Settings.prefs().get(PREF_DEFAULT, null));
        List<Profile> all = all();
        for (Profile p : all) {
            if (p.name.equals(name) && !p.asksForHost()) {
                return p;
            }
        }
        return all.get(0);
    }

    /** The profile a terminal of the last session had; the default one when it is gone. */
    static Profile named(String name) {
        if (name.startsWith(SSH_PREFIX)) {
            return ssh(name.substring(SSH_PREFIX.length()));
        }
        for (Profile p : all()) {
            if (p.name.equals(current(name)) && !p.asksForHost()) {
                return p;
            }
        }
        return preferred();
    }

    /** A name kept in the settings or with the terminals: cmd had another one before. */
    private static String current(String name) {
        return "Command Prompt".equals(name) ? CMD : name;
    }

    /** Names of the local shells, for the "Default Profile" setting. */
    public static java.util.Map<String, String> names() {
        java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
        for (Profile p : all()) {
            if (!p.asksForHost()) {
                m.put(p.name, p.name);
            }
        }
        return m;
    }

    static Profile ssh(String host) {
        return new Profile(SSH_PREFIX + host, List.of(isWindows() ? "ssh.exe" : "ssh", host), Map.of());
    }

    static List<String> sshHosts() {
        String v = Settings.prefs().get(PREF_SSH_HOSTS, "");
        return v.isBlank() ? List.of() : Arrays.asList(v.split(","));
    }

    /** Remembers a host, newest first, at most eight. */
    static void rememberSshHost(String host) {
        Set<String> hosts = new LinkedHashSet<>();
        hosts.add(host.trim());
        hosts.addAll(sshHosts());
        Settings.prefs().put(PREF_SSH_HOSTS, String.join(",", hosts.stream().limit(8).toArray(String[]::new)));
    }

    public static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Windows shells; {@code which} finds a program on the PATH, {@code wsl} lists the WSL distributions. */
    static List<Profile> windows(Function<String, File> which, java.util.function.Supplier<List<String>> wsl) {
        String root = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
        String programFiles = System.getenv().getOrDefault("ProgramFiles", "C:\\Program Files");
        List<Profile> list = new ArrayList<>();
        String comspec = System.getenv().getOrDefault("ComSpec", root + "\\System32\\cmd.exe");
        list.add(new Profile(CMD, List.of(comspec), Map.of()));
        addIfFile(list, "Windows PowerShell", new File(root, "System32\\WindowsPowerShell\\v1.0\\powershell.exe"), "-NoLogo");
        File pwsh = which.apply("pwsh.exe");
        if (pwsh == null) {
            pwsh = new File(programFiles, "PowerShell\\7\\pwsh.exe");
        }
        addIfFile(list, "PowerShell", pwsh, "-NoLogo");
        addIfFile(list, "Git Bash", new File(programFiles, "Git\\bin\\bash.exe"), "--login", "-i");
        if (new File(root, "System32\\wsl.exe").isFile()) {
            for (String distro : wsl.get()) {
                list.add(new Profile(distro + " (WSL)", List.of(root + "\\System32\\wsl.exe", "-d", distro), Map.of()));
            }
        }
        File msys = new File("C:\\msys64\\usr\\bin\\bash.exe");
        if (msys.isFile()) {
            list.add(new Profile("MSYS2", List.of(msys.getPath(), "-l", "-i"),
                    Map.of("MSYSTEM", "MINGW64", "CHERE_INVOKING", "1")));
        }
        File cygwin = new File("C:\\cygwin64\\bin\\bash.exe");
        if (cygwin.isFile()) {
            list.add(new Profile("Cygwin", List.of(cygwin.getPath(), "--login", "-i"), Map.of("CHERE_INVOKING", "1")));
        }
        for (String shell : new String[] {"zsh.exe", "fish.exe", "nu.exe"}) {
            File f = which.apply(shell);
            if (f != null) {
                list.add(new Profile(shell.substring(0, shell.length() - 4), List.of(f.getPath()), Map.of()));
            }
        }
        return list;
    }

    private static void addIfFile(List<Profile> list, String name, File exe, String... args) {
        if (exe != null && exe.isFile()) {
            List<String> cmd = new ArrayList<>();
            cmd.add(exe.getPath());
            cmd.addAll(Arrays.asList(args));
            list.add(new Profile(name, cmd, Map.of()));
        }
    }

    /** Linux/macOS: $SHELL first, then every shell of /etc/shells (as login shells). */
    static List<Profile> unix() {
        Map<String, Profile> byName = new LinkedHashMap<>();
        String shell = System.getenv("SHELL");
        List<String> paths = new ArrayList<>();
        if (shell != null) {
            paths.add(shell);
        }
        try {
            paths.addAll(parseShells(Files.readString(Path.of("/etc/shells"))));
        } catch (IOException ex) {
            paths.add("/bin/sh");
        }
        for (String p : paths) {
            String name = p.substring(p.lastIndexOf('/') + 1);
            if (new File(p).canExecute() && !byName.containsKey(name)) {
                byName.put(name, new Profile(name, "sh".equals(name) ? List.of(p) : List.of(p, "-l"), Map.of()));
            }
        }
        return new ArrayList<>(byName.values());
    }

    /** The paths in /etc/shells, without comments and blank lines. */
    static List<String> parseShells(String etcShells) {
        List<String> out = new ArrayList<>();
        for (String line : etcShells.split("\\R")) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) {
                out.add(t);
            }
        }
        return out;
    }

    /** `wsl -l -q` prints UTF-16LE (often with a BOM and NULs); one distribution per line. */
    static List<String> parseWslList(byte[] output) {
        String text = new String(output, StandardCharsets.UTF_16LE).replace("\uFEFF", "").replace("\u0000", "");
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String t = line.trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    private static List<String> wslDistributions() {
        try {
            String root = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
            Process p = new ProcessBuilder(root + "\\System32\\wsl.exe", "-l", "-q").redirectErrorStream(true).start();
            byte[] out;
            try (InputStream in = p.getInputStream()) {
                out = in.readAllBytes();
            }
            if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() != 0) {
                p.destroyForcibly();
                return List.of();
            }
            return parseWslList(out);
        } catch (IOException | InterruptedException ex) {
            return List.of();
        }
    }

    /** The program on the PATH, or null. */
    static File which(String program) {
        String path = System.getenv("PATH");
        if (path == null) {
            return null;
        }
        for (String dir : path.split(File.pathSeparator)) {
            File f = new File(dir.trim(), program);
            if (f.isFile()) {
                return f;
            }
        }
        return null;
    }
}
