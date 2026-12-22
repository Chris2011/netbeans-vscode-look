package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.openide.awt.HtmlBrowser;
import org.openide.awt.StatusDisplayer;

/**
 * The card of the text behind the line ({@link LineBlame}), like VS Code's: who and when exactly, the whole message, how much
 * the commit changed, and links to the changes in this file, for the commit's ID and to GitHub.
 */
final class BlameCard {

    private static final int COLUMNS = 90;
    private static final int LINES = 14;

    private BlameCard() {
    }

    /** What the line's own blame does not tell. */
    static final class Details {
        List<String> parents = List.of();
        String message = "";
        /** "3 files changed, 40 insertions(+), 5 deletions(-)". */
        String changed = "";
        /** GitHub page of the repository, or null. */
        String web;
    }

    /** Not on the EDT. */
    static Details read(File root, LineBlame.Origin o) {
        if (!o.committed()) {
            return new Details();
        }
        Details d;
        try {
            d = parse(GitStatusCommand.output(root, "show", "-m", "--first-parent", "--shortstat", "--format=%P%x00%B%x00", o.id));
        } catch (IOException ex) { // the short message is known
            d = new Details();
            d.message = o.summary;
        }
        d.web = GitChanges.webPage(root);
        return d;
    }

    static Details parse(String out) {
        Details d = new Details();
        String[] f = out.split("\0", -1);
        d.parents = f[0].isBlank() ? List.of() : List.of(f[0].trim().split(" "));
        d.message = f.length > 1 ? f[1].strip() : "";
        d.changed = f.length > 2 ? f[2].strip() : "";
        return d;
    }

    /** The message in lines of at most {@code columns}, at most {@code max} of them. */
    static List<String> wrap(String message, int columns, int max) {
        List<String> out = new ArrayList<>();
        for (String line : message.split("\\R")) {
            String rest = line.stripTrailing();
            while (rest.length() > columns) {
                int at = rest.lastIndexOf(' ', columns);
                at = at <= 0 || rest.substring(0, at).isBlank() ? columns : at;
                out.add(rest.substring(0, at));
                rest = rest.substring(at).stripLeading();
            }
            out.add(rest);
        }
        if (out.size() > max) {
            out = new ArrayList<>(out.subList(0, max - 1));
            out.add("\u2026");
        }
        return out;
    }

    static JComponent content(File root, File file, LineBlame.Origin o, Details d) {
        JPanel card = HoverCard.card("blame.card");
        if (!o.committed()) {
            card.add(HoverCard.title("blame.card.author", "You"));
            card.add(HoverCard.text("blame.card.message", "Uncommitted changes"));
            card.add(HoverCard.line());
            String path = root.toPath().relativize(file.toPath()).toString().replace('\\', '/');
            card.add(HoverCard.links(HoverCard.link("blame.card.changes", "Open Changes",
                    () -> ScmOpen.diff(root, new GitChanges.Entry(file, path, 'M')))));
            return card;
        }
        card.add(HoverCard.title("blame.card.author", o.author + (o.mail.isEmpty() ? "" : " <" + o.mail + ">")));
        card.add(HoverCard.text("blame.card.date", LineBlame.ago(System.currentTimeMillis() / 1000 - o.time) + " ("
                + DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(new Date(o.time * 1000)) + ")"));
        card.add(HoverCard.line());
        for (String line : wrap(d.message, COLUMNS, LINES)) {
            card.add(HoverCard.text("blame.card.message", line.isEmpty() ? " " : line));
        }
        card.add(HoverCard.line());
        if (!d.changed.isEmpty()) {
            card.add(HoverCard.text("blame.card.changed", d.changed));
            card.add(HoverCard.line());
        }
        String id = o.id.substring(0, Math.min(8, o.id.length()));
        List<JLabel> links = new ArrayList<>();
        links.add(HoverCard.link("blame.card.changes", "Open Changes " + id, () -> ScmOpen.diff(root,
                new GitGraph.Commit(GitGraph.Kind.COMMIT, o.id, d.parents), new GitChanges.Entry(file, o.path, 'M'))));
        links.add(HoverCard.link("blame.card.copy", "Copy Commit ID", () -> java.awt.Toolkit.getDefaultToolkit()
                .getSystemClipboard().setContents(new StringSelection(o.id), null)));
        if (d.web != null) {
            links.add(HoverCard.link("blame.card.github", "Open on GitHub", () -> {
                try {
                    HtmlBrowser.URLDisplayer.getDefault().showURL(new java.net.URI(d.web + "/commit/" + o.id).toURL());
                } catch (java.net.URISyntaxException | java.net.MalformedURLException ex) {
                    StatusDisplayer.getDefault().setStatusText("No page for " + id);
                }
            }));
        }
        card.add(HoverCard.links(links.toArray(new JLabel[0])));
        return card;
    }
}
