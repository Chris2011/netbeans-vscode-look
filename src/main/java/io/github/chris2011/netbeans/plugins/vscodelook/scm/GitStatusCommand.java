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
    private static File git;
    private static boolean searched;

    private GitStatusCommand() {
    }

    static GitChanges.State read(File root) {
        File exe = git();
        if (exe == null) {
            return null;
        }
        // no locks: reading must not write the index; no fsmonitor: a repository's settings could name a program
        ProcessBuilder b = new ProcessBuilder(exe.getPath(), "--no-optional-locks", "-c", "core.fsmonitor=false", "status",
                "--porcelain", "-z", "--untracked-files=all", "--no-renames").directory(root)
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
        for (String line : out.split("\0")) {
            if (line.length() < 4 || line.endsWith("/")) { // a repository in this one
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
        return new GitChanges.State(root, branch, staged, changes);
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
