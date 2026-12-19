package de.ro.testat.web;

import de.ro.testat.exercise.Exercises;
import de.ro.testat.latex.DocumentBuilder;
import de.ro.testat.testat.Templates;
import de.ro.testat.testat.Testat;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** WebApi on the JVM: same sheets as the generator, valid JSON, clean errors. */
class WebApiTest {

    private static void ressourcenSetzen() throws IOException {
        for (String r : DocumentBuilder.resourceNames()) {
            try (InputStream in = WebApiTest.class.getResourceAsStream("/latex/" + r)) {
                WebApi.setzeRessource(r, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }

    @Test
    void katalogEnthaeltAlleVorlagenUndTypen() {
        String k = WebApi.katalog();
        for (String id : Templates.all().keySet()) {
            assertTrue(k.contains("{\"id\":\"" + id + "\""), id);
        }
        for (String id : Exercises.ids()) {
            assertTrue(k.contains("{\"id\":\"" + id + "\""), id);
        }
        assertTrue(k.contains("\"praeambel.tex\""));
    }

    /** For each template: same files as DocumentBuilder.build with the classpath. */
    @Test
    void vorlagenGleichWieKommandozeile() throws IOException {
        ressourcenSetzen();
        long seed = 0x1234_5678_9abc_def0L;
        for (String id : Templates.all().keySet()) {
            String json = WebApi.erzeugen(id, "", "", WebApi.hex16(seed));
            assertTrue(json.startsWith("{\"ok\":true"), id + ": " + json);
            Testat t = Templates.get(id).orElseThrow();
            Map<String, String> erwartet = DocumentBuilder.build(t, "testat_zum_ueben_" + id,
                    List.of(DocumentBuilder.Entry.zumUeben(1, seed, t.generate(seed))));
            for (Map.Entry<String, String> e : erwartet.entrySet()) {
                assertTrue(json.contains(WebApi.json(e.getKey()) + ":" + WebApi.json(e.getValue())), id + " " + e.getKey());
            }
            assertFalse(json.contains("Matrikelnummer:"), id); // title box: only in real Testate
        }
    }

    @Test
    void jederAufgabentypEinzeln() throws IOException {
        ressourcenSetzen();
        for (String id : Exercises.ids()) {
            for (int i = 0; i < 5; i++) {
                String json = WebApi.erzeugen("", id, "Probe", WebApi.hex16((i + 1) * 0x9E3779B97F4A7C15L));
                assertTrue(json.startsWith("{\"ok\":true"), id + ": " + json);
            }
        }
    }

    @Test
    void mehrereBlaetterUndParameter() throws IOException {
        ressourcenSetzen();
        String json = WebApi.erzeugen("", "asm2bin:B,J bin2asm:R c2asm:if", "Mein Testat", "1,2,ffffffffffffffff");
        assertTrue(json.startsWith("{\"ok\":true"), json);
        assertTrue(json.contains("\"blaetter/Variante-3.tex\""));
        assertTrue(json.contains("\"seed\":\"ffffffffffffffff\""));
        assertTrue(json.contains("Mein Testat"));
    }

    @Test
    void fehlerAlsJson() {
        assertTrue(WebApi.erzeugen("gibtsnicht", "", "", "1").contains("Unbekannte Vorlage"));
        assertTrue(WebApi.erzeugen("", "gibtsnicht", "", "1").contains("Unbekannter Aufgabentyp"));
        assertTrue(WebApi.erzeugen("", "", "", "1").startsWith("{\"ok\":false"));
        assertTrue(WebApi.erzeugen("kodierung", "", "", "xyz").contains("Ungültiger Seed"));
        assertTrue(WebApi.erzeugen("kodierung", "", "", "").startsWith("{\"ok\":false"));
        assertFalse(WebApi.erzeugen(null, null, null, null).startsWith("{\"ok\":true"));
    }

    /** Custom heading with LaTeX special characters (e.g. "50% ...") must not break the document. */
    @Test
    void ueberschriftWirdFuerLatexMaskiert() throws IOException {
        ressourcenSetzen();
        String json = WebApi.erzeugen("", "shift", "50% C & Asm #1_x ~^\\{}", "1");
        assertTrue(json.startsWith("{\"ok\":true"), json);
        // every backslash is doubled in JSON
        assertTrue(json.contains("\\\\title[\\\\TestatKurztitel]{50\\\\% C \\\\& Asm \\\\#1\\\\_x "
                + "\\\\textasciitilde{}\\\\textasciicircum{}\\\\textbackslash{}\\\\{\\\\}}"), json);
        assertTrue(json.contains("\"titel\":\"50% C & Asm #1_x ~^\\\\{}\""), json); // display unchanged
    }

    // --- Probelauf

    @Test
    void probelaufAssemblerErkanntUndSchritte() {
        String json = WebApi.ausfuehren("addi t0, zero, 5\naddi t1, t0, 1\n", "", "1", "");
        assertTrue(json.startsWith("{\"ok\":true,\"sprache\":\"asm\",\"erkannt\":true,\"fehler\":false"), json);
        assertTrue(json.contains("{\"name\":\"t1\",\"nummer\":6,\"wert\":6}"), json);
        assertTrue(json.contains("\"befehl\":\"addi t1, t0, 1\",\"aenderungen\":[{\"ziel\":\"t1\",\"alt\":0,\"neu\":6}]"), json);
        assertTrue(WebApi.ausfuehren("addi t0, zero, 5", "asm", "", "").contains("\"schritte\":[]"));
    }

    /** Stores show the memory cell; sb/sh only the stored bytes. */
    @Test
    void probelaufSchritteZeigenSpeicher() {
        String json = WebApi.ausfuehren("addi t0, zero, -1\nsw t0, 0(gp)\nsb zero, 1(gp)\n", "asm", "1", "");
        assertTrue(json.contains("{\"ziel\":\"Mem[0x10008000]\",\"alt\":0,\"neu\":-1}"), json);
        assertTrue(json.contains("{\"ziel\":\"Mem[0x10008001]\",\"alt\":255,\"neu\":0}"), json);
    }

    /** Errors come before hints, with the source line. */
    @Test
    void probelaufFehlerZuerst() {
        String json = WebApi.ausfuehren("lw t0, 0(gp)\nlw t1, 2(gp)\n", "asm", "", "");
        assertTrue(json.contains("\"meldungen\":[{\"fehler\":true,\"zeile\":2,"), json);
        assertTrue(json.contains("\"code\":\"lw t1, 2(gp)\"},{\"fehler\":false,\"zeile\":1,"), json);
    }

    @Test
    void probelaufWieKommandozeile() {
        String quelle = "int x = 2;\nx = x * 21;\n";
        String json = WebApi.ausfuehren(quelle, "c", "", "");
        assertTrue(json.contains("\"erkannt\":false,\"fehler\":false"), json);
        assertTrue(json.contains("\"variablen\":[{\"name\":\"x\",\"wert\":\"42\"}]"), json);
        assertTrue(de.ro.testat.probelauf.Probelauf.c(quelle, 1_000_000).text().contains("x          = 42"));
    }

    @Test
    void probelaufFehlerImProgramm() {
        String syntax = WebApi.ausfuehren("addi t0, zero\nfoo a0\n", "asm", "", "");
        assertTrue(syntax.startsWith("{\"ok\":true") && syntax.contains("\"fehler\":true"), syntax);
        assertTrue(syntax.contains("Unbekannter Befehl 'foo'"), syntax);
        String tief = WebApi.ausfuehren("int f(int n) { return f(n + 1); }\nint main() { return f(0); }\n", "", "", "");
        assertTrue(tief.contains("\"fehler\":true"), tief);
        assertTrue(tief.contains("mehr als " + WebApi.MAX_TIEFE_WEB + " Aufrufe"), tief);
    }

    @Test
    void probelaufEingabeFehler() {
        assertTrue(WebApi.ausfuehren("  \n ", "", "", "").contains("Bitte zuerst Code eingeben"));
        assertTrue(WebApi.ausfuehren(null, null, null, null).startsWith("{\"ok\":false"));
        assertTrue(WebApi.ausfuehren("x = 1;", "pascal", "", "").contains("Unbekannte Sprache"));
        assertTrue(WebApi.ausfuehren("x".repeat(WebApi.MAX_QUELLE + 1), "", "", "").contains("zu lang"));
        assertTrue(WebApi.ausfuehren("\uFEFFaddi t0, zero, 1", "", "", "").contains("\"fehler\":false"));
    }

    @Test
    void hexUndJson() {
        assertEquals(-1L, WebApi.hexZuLong("ffffffffffffffff"));
        assertEquals(0x0123456789abcdefL, WebApi.hexZuLong("0123456789ABCDEF"));
        assertEquals("00000000000000ff", WebApi.hex16(255));
        assertEquals("\"a\\\"b\\\\c\\nd\\u0001\"", WebApi.json("a\"b\\c\nd\u0001"));
    }

    @Test
    void automatUeben() {
        String k = WebApi.fsmKatalog();
        assertTrue(k.startsWith("{\"ok\":true,\"felder\":5,\"maxZustaende\":6,"), k);
        assertTrue(k.contains("{\"id\":\"lw\",\"gruppe\":\"standard\",\"syntax\":\"lw rd, imm(rs1)\""), k);
        assertTrue(k.contains("\"eigen\":{\"rd\":[{\"id\":\"-\",\"text\":\"nichts\"}"), k);
        assertEquals("{\"ok\":true,\"id\":\"eigen:pc4,m_rs1imm,-\",\"gruppe\":\"eigen\",\"syntax\":\"neu rd, imm(rs1)\","
                + "\"format\":\"I-Typ\",\"wirkung\":\"rd ← PC + 4; PC ← Mem[rs1 + imm]\"}", WebApi.fsmBefehl("eigen:pc4,m_rs1imm,-"));
        assertEquals("{\"ok\":false,\"fehler\":\"Ein bedingter Sprung hat das B-Format – darin gibt es kein rd.\"}",
                WebApi.fsmBefehl("eigen:pc4,beq,-"));
        String richtig = WebApi.fsmPruefen("addi", "ALUSrcA = 10\tALUSrcB = 01\tALUOp = 10\nResultSrc = 00\tRegWrite");
        assertTrue(richtig.startsWith("{\"ok\":true,\"richtig\":true,\"hinweis\":null,"), richtig);
        String fehlt = WebApi.fsmPruefen("addi", "ALUSrcA = 10\tALUSrcB = 01\tALUOp = 10");
        assertTrue(fehlt.contains("\"fehler\":{\"zustand\":1,\"gruende\":[\"Bis Z1 stimmt alles"), fehlt);
        assertTrue(WebApi.fsmPruefen("gibtsnicht", "").startsWith("{\"ok\":false,\"fehler\":\"Unbekannter Befehl"));
        // empty states at the start and end are kept (not trimmed)
        String mitLeeren = WebApi.fsmPruefen("addi", "\t\t\t\t\nALUSrcA = 10\tALUSrcB = 01\tALUOp = 10\nResultSrc = 00\tRegWrite\n\t\t\t\t");
        assertTrue(mitLeeren.contains("\"ablauf\":[[\"keine Wirkung\"],[\"ALUOut ← rs1 + imm\"],[\"rd ← rs1 + imm\"],[\"keine Wirkung\"]]"), mitLeeren);
        assertTrue(mitLeeren.contains("\"hinweis\":\"Es geht auch mit 2 Zuständen"), mitLeeren);
    }
}
