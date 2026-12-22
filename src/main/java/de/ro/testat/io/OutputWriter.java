package de.ro.testat.io;

import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes the ShareLaTeX zip and the assignment file. */
public final class OutputWriter {

    /** One line of the assignment file. */
    public record MappingRow(String matrikel, String thema, String optionen, long seed, boolean mitSchluessel,
                             String aufgabe, String frage, String antwort) {
    }

    private OutputWriter() {
    }

    public static void writeZip(Path zip, Map<String, String> files) throws IOException {
        try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(os)) {
            for (Map.Entry<String, String> e : files.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
    }

    /** CSV with semicolon (opens in columns in German Excel/LibreOffice); the BOM makes Excel read the umlauts as UTF-8. */
    public static void writeMapping(Path csv, List<MappingRow> rows) throws IOException {
        try (Writer w = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
            w.write("\uFEFFmatrikelnummer;thema;optionen;seed;schluessel;aufgabe;frage;antwort\n");
            for (MappingRow r : rows) {
                w.write(String.join(";",
                        feld(r.matrikel()), feld(r.thema()), feld(r.optionen()), String.format("%016x", r.seed()),
                        r.mitSchluessel() ? "ja" : "nein", feld(r.aufgabe()), feld(r.frage()), feld(r.antwort())));
                w.write("\n");
            }
        }
    }

    /**
     * One CSV field: line breaks become spaces; fields with ; or " are quoted and " is doubled.
     *
     * <p>Sources: [RFC4180]. See SOURCES.md.
     */
    static String feld(String s) {
        String t = s.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
        if (t.indexOf(';') < 0 && t.indexOf('"') < 0) {
            return t;
        }
        return '"' + t.replace("\"", "\"\"") + '"';
    }
}
