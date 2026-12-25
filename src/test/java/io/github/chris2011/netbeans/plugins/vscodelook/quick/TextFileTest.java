package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Reading and writing a file changes nothing the user did not type. */
public class TextFileTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private void keeps(byte[] bytes, String text) throws Exception {
        Path p = folder.newFile().toPath();
        Files.write(p, bytes);
        TextFile f = TextFile.read(p);
        assertEquals(text, f.text);
        assertTrue(f.canWrite(f.text));
        f.write(f.text, false);
        assertArrayEquals(bytes, Files.readAllBytes(p));
    }

    @Test
    public void encodingsAndLineEndsStay() throws Exception {
        keeps("a\r\n\u00FC\r\n".getBytes(StandardCharsets.UTF_8), "a\n\u00FC\n");
        keeps("a\n\u00FC".getBytes(StandardCharsets.UTF_8), "a\n\u00FC");
        keeps("\uFEFFa\u20AC\n".getBytes(StandardCharsets.UTF_8), "a\u20AC\n");
        keeps("\uFEFFa\u20AC\r\n".getBytes(StandardCharsets.UTF_16LE), "a\u20AC\n");
        keeps("\uFEFFa\u20AC\n".getBytes(StandardCharsets.UTF_16BE), "a\u20AC\n");
        keeps("\u00FC \u20AC\n".getBytes(Charset.forName("windows-1252")), "\u00FC \u20AC\n");
        keeps(new byte[] {(byte) 0x81, (byte) 0xFC, 0}, "\u0081\u00FC\0"); // no windows-1252 either
        keeps(new byte[0], "");
    }

    @Test
    public void unknownCharactersAreNotLost() throws Exception {
        Path p = folder.newFile().toPath();
        Files.write(p, new byte[] {(byte) 0xFC, '\n'});
        TextFile f = TextFile.read(p);
        assertFalse(f.canWrite("\u4E2D"));
        f.write("\u4E2D\n", true);
        assertEquals("\u4E2D\n", Files.readString(p));
    }

    @Test
    public void changesByOthersAreSeen() throws Exception {
        Path p = folder.newFile().toPath();
        TextFile f = TextFile.read(p);
        f.write("a", false);
        assertFalse(f.isChangedOnDisk());
        Files.setLastModifiedTime(p, FileTime.fromMillis(1_000_000));
        assertTrue(f.isChangedOnDisk());
        Files.delete(p);
        assertTrue(f.isChangedOnDisk());
    }
}
