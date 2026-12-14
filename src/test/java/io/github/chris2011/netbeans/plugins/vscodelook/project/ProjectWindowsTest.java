package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertTrue;

import java.awt.Rectangle;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Document;

/** The project window is a separated editor mode of NetBeans' window system (SPEC.md 3). */
public class ProjectWindowsTest {

    @Test
    public void modeXmlIsASeparatedEditorModeThatStaysWhenEmpty() throws Exception {
        String xml = ProjectWindows.xml("vscodeProject1a2b", new Rectangle(10, 20, 800, 600));
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setValidating(false);
        f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        Document d = f.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml.getBytes("UTF-8")));
        assertTrue(xml, "vscodeProject1a2b".equals(((org.w3c.dom.Element) d.getElementsByTagName("name").item(0)).getAttribute("unique")));
        assertTrue("editor".equals(((org.w3c.dom.Element) d.getElementsByTagName("kind").item(0)).getAttribute("type")));
        assertTrue("own window", "separated".equals(((org.w3c.dom.Element) d.getElementsByTagName("state").item(0)).getAttribute("type")));
        assertTrue("the empty-editor tab comes back", "true".equals(((org.w3c.dom.Element) d.getElementsByTagName("empty-behavior").item(0)).getAttribute("permanent")));
        assertTrue("800".equals(((org.w3c.dom.Element) d.getElementsByTagName("bounds").item(0)).getAttribute("width")));
    }

    @Test
    public void panelWindowIsASeparatedViewModeThatGoesWhenEmpty() throws Exception {
        String xml = ProjectWindows.xml("vscodeProject1a2bPanel", "view", false, new Rectangle(10, 620, 800, 260));
        assertTrue(xml, xml.contains("<kind type=\"view\"/>") && xml.contains("<state type=\"separated\"/>")
                && xml.contains("permanent=\"false\"") && xml.contains("y=\"620\""));
    }
}
