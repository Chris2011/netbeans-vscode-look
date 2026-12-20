package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Action;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataObjectNotFoundException;
import org.openide.util.Lookup;
import org.openide.util.lookup.Lookups;

/**
 * Header actions of the Source Control sections (SPEC.md 2j), after VS Code. Repositories: Refresh; "..." sorts
 * (Discovery Time, Name, Path) and clones. Changes: Commit, Refresh, View as Tree/List; "..." holds all Git actions
 * of NetBeans for the selected repository, grouped like VS Code's menu (Commit, Changes, Pull/Push, Branch,
 * Remote, Stash, Tags, History). The Git actions are NetBeans' own (registered under {@code Actions/Git}), given
 * the repository folder as their context.
 */
public final class ScmHeaderActions {

    /** Repository order: discovery (as found in the open projects), name or path. */
    static final String SORT = "scm.repositories.sort";

    private ScmHeaderActions() {
    }

    public static void register() {
        HeaderActions.register("scm.repositories", scope -> new HeaderActions(
                List.of(HeaderActions.action("Refresh", "refresh", () -> ScmView.of(scope).refresh())),
                () -> java.util.Arrays.asList( // asList: Clone is null without the Git module, fill() skips it
                        HeaderActions.sortBy(sort(), new String[] {"discovery", "name", "path"},
                                new String[] {"Discovery Time", "Name", "Path"}, v -> {
                                    Settings.prefs().put(SORT, v);
                                    ScmView.of(scope).reshow();
                                }),
                        HeaderActions.SEPARATOR,
                        git("clone-CloneAction", "Clone...", null))));
        HeaderActions.register("scm.changes", scope -> new HeaderActions(List.of(
                HeaderActions.action("Commit", "check", () -> ScmView.of(scope).commitCurrent()),
                HeaderActions.action("Refresh", "refresh", () -> ScmView.of(scope).refresh()),
                viewAs(scope)), () -> gitMenu(ScmView.of(scope))));
        HeaderActions.register("scm.graph", scope -> new HeaderActions(List.of(
                HeaderActions.action("Go to Current Commit", "target", () -> ScmView.of(scope).graph.current()),
                HeaderActions.action("Fetch From All Remotes", "cloud-download", () -> ScmView.of(scope).graph.remote("Fetch")),
                HeaderActions.action("Pull", "pull", () -> ScmView.of(scope).graph.remote("Pull")),
                HeaderActions.action("Push", "push", () -> ScmView.of(scope).graph.remote("Push")),
                HeaderActions.action("Refresh", "refresh", () -> ScmView.of(scope).graph.read())), () -> {
                    boolean all = "all".equals(Settings.prefs().get(GraphView.BRANCHES, "auto"));
                    List<Object> items = new ArrayList<>(List.of(
                            HeaderActions.choice("Auto: Current and Remote Branch", !all,
                                    () -> Settings.prefs().remove(GraphView.BRANCHES)),
                            HeaderActions.choice("All Branches", all, () -> Settings.prefs().put(GraphView.BRANCHES, "all")),
                            HeaderActions.SEPARATOR));
                    items.addAll(gitMenu(ScmView.of(scope)));
                    return items;
                }));
    }

    static String sort() {
        return Settings.prefs().get(SORT, "discovery");
    }

    /** Repositories in the chosen order. */
    static List<GitChanges.State> sorted(List<GitChanges.State> states) {
        List<GitChanges.State> out = new ArrayList<>(states);
        switch (sort()) {
            case "name":
                out.sort(java.util.Comparator.comparing(s -> s.root.getName(), String.CASE_INSENSITIVE_ORDER));
                break;
            case "path":
                out.sort(java.util.Comparator.comparing(s -> s.root.getPath(), String.CASE_INSENSITIVE_ORDER));
                break;
            default: // discovery: as found
        }
        return out;
    }

    /** Toggle between tree and list; the button shows what a click switches to. */
    private static Action viewAs(ProjectScope scope) {
        Action[] self = new Action[1];
        self[0] = HeaderActions.action("", null, () -> {
            ChangeTree.setTreeMode(!ChangeTree.treeMode());
            label(self[0]);
            ScmView.of(scope).reshow();
        });
        label(self[0]);
        return self[0];
    }

    private static void label(Action a) {
        boolean tree = ChangeTree.treeMode();
        a.putValue(Action.NAME, tree ? "View as List" : "View as Tree");
        a.putValue(Action.SMALL_ICON, ActivityIcons.text(tree ? "list-flat" : "list-tree", 16));
    }

    /** A Git action of NetBeans on {@code context}; null when the Git module is not there. */
    private static Action git(String action, String label, Lookup context) {
        return HeaderActions.layer("org-netbeans-modules-git-ui-" + action, label, context);
    }

    /** The repository folder's node: the context of the Git actions. */
    private static Lookup context(File root) {
        FileObject fo = root == null ? null : FileUtil.toFileObject(FileUtil.normalizeFile(root));
        if (fo == null) {
            return Lookup.EMPTY;
        }
        try {
            return Lookups.singleton(DataObject.find(fo).getNodeDelegate());
        } catch (DataObjectNotFoundException ex) {
            return Lookup.EMPTY;
        }
    }

    /** The "..." menu of Changes (also E2E). */
    public static List<Object> gitMenu() {
        return gitMenu(ScmView.instance());
    }

    private static List<Object> gitMenu(ScmView view) {
        return gitMenu(view, view.current());
    }

    /** NetBeans' "Switch to Branch" for a repository; null without the Git module. */
    static Action switchBranch(GitChanges.State state) {
        return git("checkout-SwitchBranchAction", "Checkout to...", context(state.root));
    }

    static List<Object> gitMenu(ScmView view, GitChanges.State state) {
        Lookup c = context(state == null ? null : state.root);
        Object S = HeaderActions.SEPARATOR;
        List<Object> items = new ArrayList<>(java.util.Arrays.asList( // asList: missing actions are null
                git("fetch-PullFromUpstreamAction", "Pull", c),
                git("push-PushToUpstreamAction", "Push", c),
                git("clone-CloneAction", "Clone...", null),
                git("checkout-SwitchBranchAction", "Checkout to...", c),
                git("fetch-FetchFromUpstreamAction", "Fetch", c),
                S));
        items.add(HeaderActions.submenu("Commit",
                git("commit-CommitAction", "Commit...", c),
                git("revert-RevertCommitAction", "Revert Commit...", c),
                git("reset-ResetAction", "Reset...", c),
                git("branch-CherryPickAction", "Cherry Pick...", c)));
        List<Object> changes = new ArrayList<>();
        if (state != null) {
            changes.add(HeaderActions.action("Stage All Changes", null, () -> ChangeTree.stage(view, state, state.changes)));
            changes.add(HeaderActions.action("Unstage All Changes", null,
                    () -> ChangeTree.unstage(view, state, state.staged)));
            changes.add(HeaderActions.action("Discard All Changes", null,
                    () -> ChangeTree.discard(view, state, state.changes)));
            changes.add(S);
        }
        changes.add(git("diff-DiffAction", "Open Diff", c));
        changes.add(git("conflicts-ResolveConflictsAction", "Resolve Conflicts...", c));
        changes.add(git("diff-ExportUncommittedChangesAction", "Export Uncommitted Changes...", c));
        changes.add(git("shelve-ShelveChangesAction", "Shelve Changes...", c));
        items.add(HeaderActions.submenu("Changes", changes.toArray()));
        items.add(HeaderActions.submenu("Pull, Push",
                git("fetch-PullFromUpstreamAction", "Pull", c),
                git("fetch-PullAction", "Pull from...", c),
                S,
                git("push-PushToUpstreamAction", "Push", c),
                git("push-PushAction", "Push to...", c),
                S,
                git("fetch-FetchFromUpstreamAction", "Fetch", c),
                git("fetch-FetchAction", "Fetch from...", c)));
        items.add(HeaderActions.submenu("Branch",
                git("merge-MergeRevisionAction", "Merge...", c),
                git("rebase-RebaseAction", "Rebase...", c),
                S,
                git("branch-CreateBranchAction", "Create Branch...", c),
                git("branch-RenameBranchAction", "Rename Branch...", c),
                git("branch-DeleteBranchAction", "Delete Branch...", c),
                git("branch-SetTrackingAction", "Set Upstream Branch...", c)));
        items.add(HeaderActions.submenu("Remote",
                git("repository-remote-AddRemoteAction", "Add Remote...", c),
                git("repository-remote-RemoveRemoteAction", "Remove Remote...", c)));
        items.add(HeaderActions.submenu("Stash",
                git("stash-SaveStashAction", "Stash...", c),
                git("stash-ApplyStashAction", "Apply Stash...", c)));
        items.add(HeaderActions.submenu("Tags",
                git("tag-CreateTagAction", "Create Tag...", c),
                git("tag-ManageTagsAction", "Manage Tags...", c)));
        items.add(HeaderActions.submenu("History",
                git("history-SearchHistoryAction", "Show History", c),
                git("history-SearchRepositoryHistoryAction", "Repository History", c),
                git("history-SearchIncomingAction", "Incoming Commits", c),
                git("history-SearchOutgoingAction", "Outgoing Commits", c),
                S,
                git("repository-RepositoryBrowserAction", "Repository Browser", c)));
        items.add(S);
        items.add(git("repository-OpenConfigurationAction", "Open Repository Configuration", c));
        items.add(git("output-OpenOutputAction", "Show Git Output", null));
        return items;
    }
}
