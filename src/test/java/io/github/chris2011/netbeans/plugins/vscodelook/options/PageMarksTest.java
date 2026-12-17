package io.github.chris2011.netbeans.plugins.vscodelook.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import org.junit.Test;

/** The options search marks what a page shows of the query and opens the tab it is on. */
public class PageMarksTest {

    private static List<String> texts(List<JComponent> found) {
        return found.stream().map(c -> c instanceof JPanel ? "panel " + PageMarks.text(c) : PageMarks.text(c))
                .collect(Collectors.toList());
    }

    @Test
    public void labelsBoxesFrameTitlesAndTabsWithEveryWord() {
        JPanel indentation = new JPanel();
        indentation.setBorder(BorderFactory.createTitledBorder("Indentation"));
        indentation.add(new JLabel("<html>Number of Spaces per <b>Indent</b>:"));
        indentation.add(new JCheckBox("&Expand Tabs to Spaces"));
        JPanel other = new JPanel();
        other.add(new JLabel("Line Wrap"));
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("General", indentation);
        tabs.addTab("Wrapping", other);
        JPanel page = new JPanel();
        page.add(tabs);

        assertEquals(List.of("Number of Spaces per Indent :", "Expand Tabs to Spaces"),
                texts(PageMarks.find(page, PageMarks.words("spaces"))).stream().map(t -> t.replaceAll("\\s+", " ").trim())
                        .collect(Collectors.toList()));
        assertEquals("every word, in any order", List.of("Expand Tabs to Spaces"),
                texts(PageMarks.find(page, PageMarks.words("spaces expand"))));
        assertEquals("a frame title", List.of("panel Indentation"), texts(PageMarks.find(page, PageMarks.words("indentation"))));

        PageMarks marks = new PageMarks();
        List<JComponent> marked = marks.mark(page, "wrap");
        assertTrue("the tab with it is opened", tabs.getSelectedIndex() == 1);
        assertEquals("the tab found by its title is not framed, its label is", List.of("Line Wrap"), texts(marked));
        assertTrue("nothing for a blank query", marks.mark(page, " ").isEmpty());
    }
}
