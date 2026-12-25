package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

/** A text file as it was read, so it is written the same way: encoding, byte order mark, line ends. */
final class TextFile {

    final Path path;
    /** With \n only. */
    final String text;
    private final Charset charset;
    private final String bom;
    private final boolean crlf;
    private FileTime time;

    private TextFile(Path path, String text, Charset charset, String bom, boolean crlf, FileTime time) {
        this.path = path;
        this.text = text;
        this.charset = charset;
        this.bom = bom;
        this.crlf = crlf;
        this.time = time;
    }

    static TextFile read(Path path) throws IOException {
        FileTime time = Files.getLastModifiedTime(path);
        byte[] bytes = Files.readAllBytes(path);
        Charset charset = starts(bytes, 0xFF, 0xFE) ? StandardCharsets.UTF_16LE
                : starts(bytes, 0xFE, 0xFF) ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_8;
        String s;
        try {
            s = decode(bytes, charset);
        } catch (CharacterCodingException notUtf) {
            try {
                charset = Charset.forName("windows-1252");
                s = decode(bytes, charset);
            } catch (CharacterCodingException ex) { // reads and writes every byte as it is
                charset = StandardCharsets.ISO_8859_1;
                s = decode(bytes, charset);
            }
        }
        String bom = s.startsWith("\uFEFF") ? "\uFEFF" : "";
        s = s.substring(bom.length());
        int lf = s.indexOf('\n');
        boolean crlf = lf < 0 ? System.lineSeparator().equals("\r\n") : lf > 0 && s.charAt(lf - 1) == '\r';
        return new TextFile(path, s.replace("\r\n", "\n"), charset, bom, crlf, time);
    }

    private static boolean starts(byte[] b, int first, int second) {
        return b.length > 1 && (b[0] & 0xFF) == first && (b[1] & 0xFF) == second;
    }

    /** Fails instead of replacing what it does not know. */
    private static String decode(byte[] bytes, Charset charset) throws CharacterCodingException {
        return charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    }

    /** A zero character: no text. */
    boolean isBinary() {
        return text.indexOf('\0') >= 0;
    }

    /** Somebody else wrote or deleted it since it was read or written here. */
    boolean isChangedOnDisk() {
        try {
            return !Files.getLastModifiedTime(path).equals(time);
        } catch (IOException ex) {
            return true;
        }
    }

    /** False: the file's encoding does not have all characters of the text; nothing is written. */
    boolean canWrite(String s) {
        return charset.newEncoder().canEncode(s);
    }

    /** {@code utf8}: in UTF-8 instead of the encoding of the file. The bytes are made before the file is touched. */
    void write(String s, boolean utf8) throws IOException {
        ByteBuffer bytes = (utf8 ? StandardCharsets.UTF_8 : charset).newEncoder()
                .encode(CharBuffer.wrap(bom + (crlf ? s.replace("\n", "\r\n") : s)));
        byte[] b = new byte[bytes.remaining()];
        bytes.get(b);
        Files.write(path, b);
        time = Files.getLastModifiedTime(path);
    }
}
