package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * The status of a repository from the installed {@code git}, as VS Code reads it. NetBeans' Git library visits every
 * file: a NetBeans checkout took it more than nine minutes, {@code git} a few seconds. Null without an installed
 * {@code git}, or when it fails: then the library reads it ({@link GitChanges#read}).
 */
final class GitStatusCommand {

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(GitStatusCommand.class.getName());
    private static final int LIMIT_MINUTES = 3;
    /** Option: the installed git reads the changes, not NetBeans' library. */
    static final String OPTION = "scm.installedGit";
    private static File git;
    private static boolean searched;

    private GitStatusCommand() {
    }

    /** The installed git when it reads the changes, or null: then NetBeans' library does, and writes the index. */
    static File inUse() {
        return io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().getBoolean(OPTION, true) ? git() : null;
    }

    static GitChanges.State read(File root) {
        File exe = inUse();
        if (exe == null) {
            return null;
        }
        // no locks: reading must not write the index; no fsmonitor: a repository's settings could name a program
        ProcessBuilder b = new ProcessBuilder(exe.getPath(), "--no-optional-locks", "-c", "core.fsmonitor=false", "status",
                "--porcelain", "--branch", "-z", "--untracked-files=all", "--no-renames").directory(root)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        b.environment().keySet().removeIf(k -> k.equals("GIT_DIR") || k.equals("GIT_WORK_TREE") || k.equals("GIT_INDEX_FILE"));
        try {
            Process p = b.start();
            p.getOutputStream().close();
            p.onExit().orTimeout(LIMIT_MINUTES, TimeUnit.MINUTES).exceptionally(ex -> {
                p.destroyForcibly();
                return p;
            });
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int exit = p.waitFor();
            if (exit == 0) {
                return parse(root, out, GitChanges.branchOf(root));
            }
            LOG.info("git status of " + root + " ended with " + exit);
        } catch (IOException ex) {
            LOG.log(java.util.logging.Level.INFO, "git status of " + root, ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    /** Entries "XY path", each ended by NUL: X is the index, Y the working tree. */
    static GitChanges.State parse(File root, String out, String branch) {
        List<GitChanges.Entry> staged = new ArrayList<>();
        List<GitChanges.Entry> changes = new ArrayList<>();
        java.util.regex.Matcher head = null;
        for (String line : out.split("\0")) {
            if (line.length() < 4 || line.endsWith("/")) { // a repository in this one
                continue;
            }
            if (line.startsWith("## ")) {
                head = HEAD.matcher(line);
                continue;
            }
            char x = line.charAt(0);
            char y = line.charAt(1);
            String path = line.substring(3);
            File file = new File(root, path);
            if (x == 'U' || y == 'U' || x == 'A' && y == 'A' || x == 'D' && y == 'D') {
                changes.add(new GitChanges.Entry(file, path, 'C'));
            } else if (x == '?') {
                changes.add(new GitChanges.Entry(file, path, 'U'));
            } else {
                if (x != ' ') {
                    staged.add(new GitChanges.Entry(file, path, x == 'A' || x == 'D' ? x : 'M'));
                }
                if (y != ' ') {
                    changes.add(new GitChanges.Entry(file, path, y == 'A' || y == 'D' ? y : 'M'));
                }
            }
        }
        staged.sort(GitChanges.BY_PATH);
        changes.sort(GitChanges.BY_PATH);
        GitChanges.State s = new GitChanges.State(root, branch, staged, changes);
        s.tracking = true;
        if (head != null && head.matches() && head.group(1) != null && head.group(4) == null) {
            s.upstream = head.group(1);
            s.ahead = head.group(2) == null ? 0 : Integer.parseInt(head.group(2));
            s.behind = head.group(3) == null ? 0 : Integer.parseInt(head.group(3));
        }
        return s;
    }

    /** "## main...origin/main [ahead 10, behind 1]"; "[gone]": the upstream branch was deleted. */
    private static final java.util.regex.Pattern HEAD = java.util.regex.Pattern.compile(
            "## .*?(?:\\.\\.\\.(\\S+)(?: \\[(?:ahead (\\d+))?(?:, )?(?:behind (\\d+))?(gone)?\\])?)?");

    /** True when {@link #run} works here. */
    static boolean available() {
        return git() != null;
    }

    /** Runs git in a repository, e.g. {@code push}; throws with what it printed when it fails. Not on the EDT. */
    static void run(File root, String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of(git().getPath()));
        command.addAll(List.of(args));
        ProcessBuilder b = new ProcessBuilder(command).directory(root).redirectErrorStream(true);
        b.environment().put("GIT_TERMINAL_PROMPT", "0"); // there is no terminal to ask in; a credential helper may ask
        Process p = b.start();
        p.getOutputStream().close();
        p.onExit().orTimeout(LIMIT_MINUTES, TimeUnit.MINUTES).exceptionally(ex -> {
            p.destroyForcibly();
            return p;
        });
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        try {
            if (p.waitFor() != 0) {
                throw new IOException("git " + String.join(" ", args) + "\n\n" + (out.length() > 1500 ? out.substring(out.length() - 1500) : out));
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /** What a reading git command prints; throws when it fails or there is no git. Not on the EDT. */
    static String output(File root, String... args) throws IOException {
        return output(root, new byte[0], args);
    }

    /** The same, with {@code input} for the command to read. */
    static String output(File root, byte[] input, String... args) throws IOException {
        if (git() == null) {
            throw new IOException("This needs an installed Git.");
        }
        List<String> command = new ArrayList<>(List.of(git().getPath(), "--no-optional-locks", "-c", "core.fsmonitor=false",
                "-c", "core.quotePath=false", "-c", "log.showSignature=false"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command).directory(root).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (java.io.OutputStream in = p.getOutputStream()) {
            in.write(input);
        } catch (IOException ex) {
            // it did not read all of it
        }
        p.onExit().orTimeout(LIMIT_MINUTES, TimeUnit.MINUTES).exceptionally(ex -> {
            p.destroyForcibly();
            return p;
        });
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (p.waitFor() != 0) {
                throw new IOException("git " + args[0] + " ended with " + p.exitValue());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return out;
    }

    private static synchronized File git() {
        if (!searched) {
            searched = true;
            boolean windows = File.separatorChar == '\\';
            List<File> places = new ArrayList<>();
            for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
                if (!dir.isBlank()) {
                    places.add(new File(dir.trim(), windows ? "git.exe" : "git"));
                }
            }
            if (windows) {
                places.add(new File(System.getenv().getOrDefault("ProgramFiles", "C:\\Program Files"), "Git\\cmd\\git.exe"));
            }
            for (File f : places) { // macOS: without the developer tools /usr/bin/git only offers to install them
                if (f.isAbsolute() && f.isFile() && (!f.getPath().equals("/usr/bin/git") || !new File("/System/Library").isDirectory()
                        || new File("/Library/Developer/CommandLineTools").isDirectory() || new File("/Applications/Xcode.app").isDirectory())) {
                    git = f;
                    break;
                }
            }
        }
        return git;
    }
}
