package io.github.chris2011.netbeans.plugins.vscodelook.titlebar;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WindowTitleTest {

    @Test
    public void productNameWithoutProjectPart() {
        assertEquals("Apache NetBeans IDE 31", WindowTitle.productName("Apache NetBeans IDE 31"));
        assertEquals("Apache NetBeans IDE 31", WindowTitle.productName("Apache NetBeans IDE 31 - b 1"));
        assertEquals("Apache NetBeans IDE 31", WindowTitle.productName("shop-api - Apache NetBeans IDE 31"));
        assertEquals("Apache NetBeans", WindowTitle.productName(null));
    }
}
