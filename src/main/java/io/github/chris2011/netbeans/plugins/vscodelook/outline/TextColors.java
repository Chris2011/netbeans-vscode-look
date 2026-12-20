package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.List;
import java.util.Map;

/**
 * Graphics an editor paints into to tell its colors: draws nothing, notes where text of which color is. So the colors are
 * the ones seen in the editor, whatever they come from (lexer, meaning of a name, TextMate, other plugins); there is no
 * public API for them. Font, hints and transformation are those of the real graphics: the editor measures with them.
 */
final class TextColors extends Graphics2D {

    /** A piece of text in one color, in the coordinates of the editor. */
    static final class Run {
        final double from;
        final double to;
        final double y;
        final int rgb;

        Run(double from, double to, double y, int rgb) {
            this.from = from;
            this.to = to;
            this.y = y;
            this.rgb = rgb;
        }
    }

    private final Graphics2D real;
    private final List<Run> runs;
    /** Editors clip with rectangles only. */
    private Rectangle2D clip;

    TextColors(Graphics2D real, Rectangle2D clip, List<Run> runs) {
        this.real = real;
        this.clip = clip;
        this.runs = runs;
    }

    private void text(double x, double y, double width) {
        double from = clip == null ? x : Math.max(x, clip.getMinX());
        double to = clip == null ? x + width : Math.min(x + width, clip.getMaxX());
        if (to > from) {
            runs.add(new Run(from, to, y - 1, real.getColor().getRGB()));
        }
    }

    @Override
    public void drawGlyphVector(GlyphVector g, float x, float y) {
        text(x, y, g.getLogicalBounds().getWidth());
    }

    @Override
    public void drawString(String s, int x, int y) {
        drawString(s, (float) x, (float) y);
    }

    @Override
    public void drawString(String s, float x, float y) {
        text(x, y, real.getFont().getStringBounds(s, real.getFontRenderContext()).getWidth());
    }

    @Override
    public void drawString(AttributedCharacterIterator s, int x, int y) {
    }

    @Override
    public void drawString(AttributedCharacterIterator s, float x, float y) {
    }

    // ---- the state --------------------------------------------------------------------------------------

    @Override
    public Graphics create() {
        return new TextColors((Graphics2D) real.create(), clip, runs);
    }

    @Override
    public void dispose() {
        real.dispose();
    }

    @Override
    public Shape getClip() {
        return clip;
    }

    @Override
    public Rectangle getClipBounds() {
        return clip == null ? null : clip.getBounds();
    }

    @Override
    public void setClip(Shape s) {
        clip = s == null ? null : s.getBounds2D();
    }

    @Override
    public void setClip(int x, int y, int width, int height) {
        clip = new Rectangle(x, y, width, height);
    }

    @Override
    public void clip(Shape s) {
        clip = clip == null ? s.getBounds2D() : clip.createIntersection(s.getBounds2D());
    }

    @Override
    public void clipRect(int x, int y, int width, int height) {
        clip(new Rectangle(x, y, width, height));
    }

    @Override
    public boolean hit(Rectangle r, Shape s, boolean onStroke) {
        return s.intersects(r);
    }

    @Override
    public Color getColor() {
        return real.getColor();
    }

    @Override
    public void setColor(Color c) {
        real.setColor(c);
    }

    @Override
    public Paint getPaint() {
        return real.getPaint();
    }

    @Override
    public void setPaint(Paint p) {
        real.setPaint(p);
    }

    @Override
    public Color getBackground() {
        return real.getBackground();
    }

    @Override
    public void setBackground(Color c) {
        real.setBackground(c);
    }

    @Override
    public Font getFont() {
        return real.getFont();
    }

    @Override
    public void setFont(Font f) {
        real.setFont(f);
    }

    @Override
    public FontMetrics getFontMetrics(Font f) {
        return real.getFontMetrics(f);
    }

    @Override
    public FontRenderContext getFontRenderContext() {
        return real.getFontRenderContext();
    }

    @Override
    public Stroke getStroke() {
        return real.getStroke();
    }

    @Override
    public void setStroke(Stroke s) {
        real.setStroke(s);
    }

    @Override
    public Composite getComposite() {
        return real.getComposite();
    }

    @Override
    public void setComposite(Composite c) {
        real.setComposite(c);
    }

    @Override
    public void setPaintMode() {
    }

    @Override
    public void setXORMode(Color c) {
    }

    @Override
    public Object getRenderingHint(RenderingHints.Key key) {
        return real.getRenderingHint(key);
    }

    @Override
    public void setRenderingHint(RenderingHints.Key key, Object value) {
        real.setRenderingHint(key, value);
    }

    @Override
    public RenderingHints getRenderingHints() {
        return real.getRenderingHints();
    }

    @Override
    public void setRenderingHints(Map<?, ?> hints) {
        real.setRenderingHints(hints);
    }

    @Override
    public void addRenderingHints(Map<?, ?> hints) {
        real.addRenderingHints(hints);
    }

    @Override
    public GraphicsConfiguration getDeviceConfiguration() {
        return real.getDeviceConfiguration();
    }

    @Override
    public AffineTransform getTransform() {
        return real.getTransform();
    }

    @Override
    public void setTransform(AffineTransform t) {
        real.setTransform(t);
    }

    @Override
    public void transform(AffineTransform t) {
        real.transform(t);
    }

    @Override
    public void translate(int x, int y) {
        real.translate(x, y);
    }

    @Override
    public void translate(double x, double y) {
        real.translate(x, y);
    }

    @Override
    public void rotate(double a) {
        real.rotate(a);
    }

    @Override
    public void rotate(double a, double x, double y) {
        real.rotate(a, x, y);
    }

    @Override
    public void scale(double x, double y) {
        real.scale(x, y);
    }

    @Override
    public void shear(double x, double y) {
        real.shear(x, y);
    }

    // ---- not text: nothing ------------------------------------------------------------------------------

    @Override
    public void draw(Shape s) {
    }

    @Override
    public void fill(Shape s) {
    }

    @Override
    public void drawLine(int x1, int y1, int x2, int y2) {
    }

    @Override
    public void fillRect(int x, int y, int width, int height) {
    }

    @Override
    public void clearRect(int x, int y, int width, int height) {
    }

    @Override
    public void copyArea(int x, int y, int width, int height, int dx, int dy) {
    }

    @Override
    public void drawRoundRect(int x, int y, int width, int height, int aw, int ah) {
    }

    @Override
    public void fillRoundRect(int x, int y, int width, int height, int aw, int ah) {
    }

    @Override
    public void drawOval(int x, int y, int width, int height) {
    }

    @Override
    public void fillOval(int x, int y, int width, int height) {
    }

    @Override
    public void drawArc(int x, int y, int width, int height, int start, int angle) {
    }

    @Override
    public void fillArc(int x, int y, int width, int height, int start, int angle) {
    }

    @Override
    public void drawPolyline(int[] x, int[] y, int n) {
    }

    @Override
    public void drawPolygon(int[] x, int[] y, int n) {
    }

    @Override
    public void fillPolygon(int[] x, int[] y, int n) {
    }

    @Override
    public boolean drawImage(Image i, AffineTransform t, ImageObserver o) {
        return true;
    }

    @Override
    public void drawImage(BufferedImage i, BufferedImageOp op, int x, int y) {
    }

    @Override
    public void drawRenderedImage(RenderedImage i, AffineTransform t) {
    }

    @Override
    public void drawRenderableImage(RenderableImage i, AffineTransform t) {
    }

    @Override
    public boolean drawImage(Image i, int x, int y, ImageObserver o) {
        return true;
    }

    @Override
    public boolean drawImage(Image i, int x, int y, int width, int height, ImageObserver o) {
        return true;
    }

    @Override
    public boolean drawImage(Image i, int x, int y, Color c, ImageObserver o) {
        return true;
    }

    @Override
    public boolean drawImage(Image i, int x, int y, int width, int height, Color c, ImageObserver o) {
        return true;
    }

    @Override
    public boolean drawImage(Image i, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, ImageObserver o) {
        return true;
    }

    @Override
    public boolean drawImage(Image i, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, Color c, ImageObserver o) {
        return true;
    }
}
