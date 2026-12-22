package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.awt.Color;
import javax.swing.UIManager;

/** Theme colors from {@code UIManager} (FlatLaf.properties), with fallbacks for other looks and feels. */
public final class Colors {

    /** FlatLaf style of a blue button; with references to the theme it stays right after a light/dark switch. */
    public static final String ACCENT_BUTTON = "background: $Button.default.background; foreground: $Button.default.foreground;"
            + " hoverBackground: $Button.default.hoverBackground; pressedBackground: $Button.default.pressedBackground;"
            + " focusedBackground: $Button.default.background; borderColor: $Button.default.borderColor";

    private Colors() {
    }

    /** The theme color {@code key}; without it (other look and feel) the fallback for dark or light. */
    public static Color color(String key, String darkFallback, String lightFallback) {
        Color c = UIManager.getColor(key);
        return c != null ? c : Color.decode(isDark() ? darkFallback : lightFallback);
    }

    /** NetBeans' dark look and feels set nb.dark.theme; the light ones do not. */
    public static boolean isDark() {
        return Boolean.TRUE.equals(UIManager.get("nb.dark.theme"));
    }

    /** Between two colors; {@code ofA} 1 is {@code a}. */
    public static Color mix(Color a, Color b, double ofA) {
        return new Color((int) Math.round(a.getRed() * ofA + b.getRed() * (1 - ofA)), (int) Math.round(a.getGreen() * ofA + b.getGreen() * (1 - ofA)),
                (int) Math.round(a.getBlue() * ofA + b.getBlue() * (1 - ofA)));
    }

    /** The color as #RRGGBB, for HTML labels. */
    public static String hex(String key, String darkFallback, String lightFallback) {
        return String.format("#%06X", color(key, darkFallback, lightFallback).getRGB() & 0xFFFFFF);
    }
}
