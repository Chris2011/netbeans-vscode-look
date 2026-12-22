package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import static org.junit.Assert.assertEquals;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import java.io.File;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/** Ctrl+P: open files, those of the selected project, all others; what was typed before what only has its letters. */
public class FileProviderTest {

    private static final File A = new File("a").getAbsoluteFile();
    private static final File B = new File("b").getAbsoluteFile();

    private static final List<File> INDEXED = List.of(new File(B, "Palette.java"), new File(A, "PaletteItem.java"),
            new File(A, "Palette.java"), new File(A, "MyPalette.java"));

    private static String find(String q, List<File> open, List<File> closed) {
        FileIndex.Snapshot s = new FileIndex.Snapshot(INDEXED.stream().map(f -> f.getParentFile().getName() + "/" + f.getName())
                .collect(Collectors.toList()), INDEXED);
        StringBuilder out = new StringBuilder();
        FileProvider.find(q, 60, open, closed, s, "a", A, () -> false).forEach((section, hits) -> out.append(section).append(": ")
                .append(hits.stream().map(h -> h.value.name).collect(Collectors.joining(", "))).append("; "));
        return out.toString();
    }

    @Test
    public void openThenSelectedProjectThenTheRest() {
        assertEquals("Open Editors: MyPalette.java; a: Palette.java, PaletteItem.java; Other Projects: Palette.java; ",
                find("palette", List.of(new File(A, "MyPalette.java"), new File(A, "Other.txt")), List.of()));
    }

    @Test
    public void typedNameBeatsLetters() {
        // the open file has only the letters: it does not go before the names as typed
        assertEquals("a: Palette.java, PaletteItem.java, MyPalette.java; Other Projects: Palette.java; Similar Names: PaleTuttle.txt; ",
                find("palette", List.of(new File(A, "PaleTuttle.txt")), List.of()));
        assertEquals("only letters: the usual sections", "a: PaletteItem.java; ", find("pltitem", List.of(), List.of()));
    }

    @Test
    public void closedFilesFromElsewhereLast() {
        File elsewhere = new File("c/Palette.md").getAbsoluteFile();
        assertEquals("a closed file of a project is there only", "a: Palette.java, PaletteItem.java, MyPalette.java; Other Projects: "
                + "Palette.java; Other Files: Palette.md; ", find("palette", List.of(), List.of(new File(A, "Palette.java"), elsewhere)));
    }

    @Test
    public void pathWithSlash() {
        assertEquals("Other Projects: Palette.java; ", find("b/pal", List.of(), List.of()));
    }
}
