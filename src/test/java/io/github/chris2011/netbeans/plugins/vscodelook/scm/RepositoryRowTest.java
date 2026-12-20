package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/** Rows of the repository list: VS Code's buttons, each where it is drawn. */
public class RepositoryRowTest {

    private static GitChanges.State repo(String name, String branch, String upstream, int ahead, int behind, boolean pullRequest, boolean dirty) {
        File root = new File("/r/" + name);
        GitChanges.State s = new GitChanges.State(root, branch, List.of(),
                dirty ? List.of(new GitChanges.Entry(new File(root, "x"), "x", 'M')) : List.of());
        s.tracking = true;
        s.upstream = upstream;
        s.ahead = ahead;
        s.behind = behind;
        s.pullRequest = pullRequest ? new PullRequest(branch, "main", 2, "origin", true, "https://github.com/o/" + name) : null;
        return s;
    }

    @Test
    public void buttonsAreWhereTheyAreDrawn() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            DefaultListModel<GitChanges.State> model = new DefaultListModel<>();
            model.addElement(repo("PowerToys", "feature/#16645-growing-find-my-mouse-circle", "origin/x", 0, 0, true, true));
            model.addElement(repo("sketchup-vue-pro-shapes", "main", "origin/main", 10, 0, false, true));
            model.addElement(repo("christian-lenz.dev", "new-page", null, 0, 0, true, true));
            model.addElement(repo("one-fusion", "main", "origin/main", 0, 0, false, false));
            JList<GitChanges.State> list = new JList<>(model);
            list.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            list.setBackground(new Color(0x18, 0x18, 0x18));
            list.setForeground(new Color(0xCC, 0xCC, 0xCC));
            list.setSelectionBackground(new Color(0x37, 0x37, 0x3D));
            list.setSelectionForeground(Color.WHITE);
            list.setSelectedIndex(1);
            RepositoryRow row = new RepositoryRow();
            row.hoverRow = 2;
            row.hover = RepositoryRow.Part.SYNC;
            list.setCellRenderer(row);
            list.setPrototypeCellValue(model.get(0));
            list.setSize(400, 4 * row.getListCellRendererComponent(list, model.get(0), 0, false, false).getPreferredSize().height);
            BufferedImage img = new BufferedImage(list.getWidth() * 2, list.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.scale(2, 2);
            list.paint(g);
            g.dispose();
            try {
                javax.imageio.ImageIO.write(img, "png", new File("build/repository-rows.png"));
            } catch (java.io.IOException ex) {
                throw new java.io.UncheckedIOException(ex);
            }
            for (GitChanges.State s : java.util.Collections.list(model.elements())) {
                java.util.Set<RepositoryRow.Part> seen = new java.util.LinkedHashSet<>();
                for (int x = 0; x < 400; x++) {
                    RepositoryRow.Part p = RepositoryRow.partAt(s, list, x, 400, 24);
                    if (p != null) {
                        seen.add(p);
                        assertTrue(RepositoryRow.boundsOf(p, s, list, 400, 24).contains(x, 10));
                    }
                }
                assertEquals(s.pullRequest != null ? 4 : 3, seen.size());
                assertNull("the name selects", RepositoryRow.partAt(s, list, 30, 400, 24));
            }
        });
    }
}
