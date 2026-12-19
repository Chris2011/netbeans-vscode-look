package io.github.chris2011.netbeans.plugins.vscodelook.outline;

/**
 * Heights of the lines around the mouse: the line under it is largest, the others get smaller with the distance, as
 * through a round lens. The line under the mouse stays where it is, except near the upper and lower edge: there all
 * lines move as far as it takes to see them.
 */
final class Fisheye {

    /** Lines on each side that are larger. */
    static final int REACH = 14;
    private static final double SPREAD = 4.5;
    static final int MARGIN = 8;

    final int center;
    final int first;
    /** Upper edge of the lines from {@link #first}; one more for the lower edge of the last. */
    final double[] tops;

    /**
     * @param center line under the mouse
     * @param lines number of lines
     * @param y the mouse
     * @param inLine where in its line the mouse is, 0 to 1
     * @param small height of a line without the lens
     * @param large height of the line under the mouse
     * @param space height there is for the lens
     */
    Fisheye(int center, int lines, double y, double inLine, double small, double large, int space) {
        this.center = center;
        first = Math.max(0, center - REACH);
        int last = Math.min(lines - 1, center + REACH);
        tops = new double[last - first + 2];
        tops[center - first] = y - inLine * height(0, small, large);
        for (int i = center; i >= first + 1; i--) {
            tops[i - 1 - first] = tops[i - first] - height(i - 1 - center, small, large);
        }
        for (int i = center; i <= last; i++) {
            tops[i + 1 - first] = tops[i - first] + height(i - center, small, large);
        }
        double up = Math.max(0, tops[tops.length - 1] - (space - MARGIN));
        double move = Math.max(MARGIN - tops[0], -up);
        if (tops[0] < MARGIN || up > 0) {
            for (int i = 0; i < tops.length; i++) {
                tops[i] += move;
            }
        }
    }

    static double height(int distance, double small, double large) {
        return small + (large - small) * Math.exp(-distance * distance / (2 * SPREAD * SPREAD));
    }

    int last() {
        return first + tops.length - 2;
    }
}
