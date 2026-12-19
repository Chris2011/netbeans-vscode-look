package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import javax.swing.Icon;
import org.netbeans.api.lsp.StructureElement;
import org.openide.util.ImageUtilities;

/** What a symbol of a file is. The names in lower case are the captures of the queries; the icon is a letter in a circle. */
enum SymbolKind {
    NAMESPACE("N", 0x8A8A8A),
    CLASS("C", 0xD67E00),
    INTERFACE("I", 0x3C9A5F),
    STRUCT("S", 0xD67E00),
    ENUM("E", 0xB8860B),
    MEMBER("e", 0xB8860B),
    TYPE("T", 0x3C9A5F),
    CONSTRUCTOR("c", 0x9A5FC4),
    METHOD("m", 0x9A5FC4),
    FUNCTION("f", 0x9A5FC4),
    PROPERTY("p", 0x2F86C9),
    FIELD("f", 0x2F86C9),
    CONSTANT("k", 0x2F86C9),
    VARIABLE("v", 0x2F86C9),
    KEY("k", 0x6C7A89),
    ELEMENT("\u2039\u203A", 0x3F7FB5),
    HEADING("#", 0x6C7A89),
    RULE("#", 0x9A5FC4);

    private static final int SIZE = 16;

    private final Image image;

    SymbolKind(String letter, int color) {
        image = ImageUtilities.icon2Image(new Letter(letter, new Color(color)));
    }

    Image image() {
        return image;
    }

    /** The kind of a capture, null: the capture is not one ("name", "params", ...). */
    static SymbolKind of(String capture) {
        for (SymbolKind k : values()) {
            if (k.name().equalsIgnoreCase(capture)) {
                return k;
            }
        }
        return null;
    }

    /** The kind in NetBeans' public structure API. */
    static SymbolKind of(StructureElement.Kind kind) {
        switch (kind) {
            case File: case Module: case Namespace: case Package:
                return NAMESPACE;
            case Class:
                return CLASS;
            case Interface:
                return INTERFACE;
            case Struct:
                return STRUCT;
            case Enum:
                return ENUM;
            case EnumMember:
                return MEMBER;
            case Constructor:
                return CONSTRUCTOR;
            case Method:
                return METHOD;
            case Function: case Operator: case Event:
                return FUNCTION;
            case Property:
                return PROPERTY;
            case Field:
                return FIELD;
            case Constant:
                return CONSTANT;
            case Variable:
                return VARIABLE;
            case TypeParameter:
                return TYPE;
            default:
                return KEY;
        }
    }

    /** Drawn, so it is sharp on every screen. */
    private static final class Letter implements Icon {
        private final String letter;
        private final Color color;

        Letter(String letter, Color color) {
            this.letter = letter;
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setColor(color);
            g.fill(new Ellipse2D.Float(x + 1, y + 1, SIZE - 2, SIZE - 2));
            g.setColor(Color.WHITE);
            GlyphVector v = new Font(Font.SANS_SERIF, Font.BOLD, 10).createGlyphVector(g.getFontRenderContext(), letter);
            Rectangle2D r = v.getVisualBounds();
            g.drawGlyphVector(v, (float) (x + SIZE / 2.0 - r.getCenterX()), (float) (y + SIZE / 2.0 - r.getCenterY()));
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }
}
