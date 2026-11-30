package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.FsmTrainer.Bewertung;
import de.ro.testat.exercise.cpu.MulticycleFsm.Kind;
import de.ro.testat.exercise.cpu.MulticycleFsm.State;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FsmTrainerTest {

    private static FsmBefehl befehl(String id) {
        return FsmKatalog.befehl(id).orElseThrow();
    }

    /** Zustaende der Vorlesung (S0-S10) fuer einen Standardbefehl, ohne Fetch und Decode. */
    private static List<State> pfad(FsmBefehl b) {
        Kind k = switch (b.id()) {
            case "lw" -> Kind.LW;
            case "sw" -> Kind.SW;
            case "beq" -> Kind.BEQ;
            case "jal" -> Kind.JAL;
            default -> b.typ() == 'R' ? Kind.R : Kind.I;
        };
        return k.path.subList(2, k.path.size());
    }

    /** Musterloesung: Vorlesung bzw. mehrtakt-neu (NewInstructionFsm), fuer eigene Befehle die gefundene. */
    private static List<List<String>> muster(FsmBefehl b) {
        List<List<String>> felder = new ArrayList<>();
        if (b.gruppe() == FsmBefehl.Gruppe.EIGEN) {
            return FsmSuche.eineLoesung(b);
        }
        if (b.gruppe() == FsmBefehl.Gruppe.STANDARD) {
            for (State s : pfad(b)) {
                felder.add(s.signals);
            }
        } else {
            NewInstructionFsm.Instr ins = NewInstructionFsm.CATALOG.stream().filter(i -> i.mnemonic().equals(b.id())).findFirst().orElseThrow();
            for (NewInstructionFsm.Node n : NewInstructionFsm.plan(ins, NewInstructionFsm.Given.FETCH_DECODE).orElseThrow().nodes()) {
                felder.add(n.signals());
            }
        }
        return felder;
    }

    @Test
    void alleBefehleDa() {
        assertEquals(14, FsmKatalog.befehle().stream().filter(b -> b.gruppe() == FsmBefehl.Gruppe.STANDARD).count());
        assertEquals(NewInstructionFsm.CATALOG.size(), FsmKatalog.befehle().stream().filter(b -> b.gruppe() == FsmBefehl.Gruppe.NEU).count());
        assertEquals("rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)", befehl("lw").wirkung());
        assertEquals("falls rs1 = rs2: PC ← PC + imm, sonst PC ← PC + 4", befehl("beq").wirkung());
        assertEquals("rd ← rs1 AND imm; PC ← PC + 4 (schon in Fetch)", befehl("andi").wirkung());
    }

    /** Zahl der Zustaende wie im Steuerwerk der Vorlesung bzw. wie in mehrtakt-neu, und die Musterloesung ist richtig. */
    @Test
    void musterloesungenRichtig() {
        for (FsmBefehl b : FsmKatalog.befehle()) {
            List<List<String>> m = muster(b);
            assertEquals(m.size(), b.zustaende(), b.id());
            Bewertung r = FsmTrainer.pruefen(b, m);
            assertTrue(r.eingabefehler().isEmpty(), b.id() + " " + r.eingabefehler());
            assertTrue(r.richtig(), b.id() + ": " + r.fehler() + " " + r.folge() + " " + r.ablauf());
        }
    }

    /** Die gefundene Loesung passt in 5 Felder je Zustand und ist richtig. */
    @Test
    void eineLoesungIstRichtig() {
        for (FsmBefehl b : FsmKatalog.befehle()) {
            List<List<String>> l = FsmSuche.eineLoesung(b);
            assertEquals(b.zustaende(), l.size(), b.id());
            assertTrue(l.stream().allMatch(z -> z.size() <= FsmSignale.FELDER), b.id() + " " + l);
            assertTrue(FsmTrainer.pruefen(b, l).richtig(), b.id() + " " + l);
        }
    }

    /** Mehr Zustaende als noetig: richtig, mit Hinweis. */
    @Test
    void mehrZustaendeAlsNoetig() {
        Bewertung r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, State.S3.signals, State.S4.signals, List.of()));
        assertTrue(r.richtig(), r.toString());
        assertEquals("Richtig – es geht aber auch mit 3 Zuständen nach Decode. Im Testat ist die kürzeste Folge gefragt.", r.hinweis());
        // umweg: erst rechnen, dann lesen ueber zwei Zustaende
        Bewertung umweg = FsmTrainer.pruefen(befehl("addi"), List.of(State.S8.signals, List.of("ALUSrcA = 10", "ALUSrcB = 01",
                "ALUOp = 10"), State.S7.signals));
        assertTrue(umweg.richtig(), umweg.toString());
        assertNull(FsmTrainer.pruefen(befehl("addi"), List.of(State.S8.signals, State.S7.signals)).hinweis());
    }

    /** Zu wenige Zustaende: bis hierher richtig, es fehlt etwas. */
    @Test
    void zuWenigeZustaende() {
        Bewertung r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, State.S3.signals));
        assertFalse(r.richtig());
        assertEquals(2, r.fehler().zustand());
        assertTrue(r.fehler().text().startsWith("Bis hierher passt alles, aber nach Z2 ist die Wirkung von lw noch nicht vollständig."),
                r.fehler().text());
        assertEquals(List.of("rd wird nicht geschrieben (gewünscht: rd ← Mem[rs1 + imm])."), r.folge());
        // nicht mehr zu retten: das ist ein Fehler in Z1, auch mit weiteren Zustaenden
        Bewertung kaputt = FsmTrainer.pruefen(befehl("jal"), List.of(List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 00",
                "ResultSrc = 00", "RegWrite")));
        assertEquals(0, kaputt.fehler().zustand());
        assertTrue(kaputt.fehler().text().contains("rd erhält PC + imm statt PC + 4"), kaputt.fehler().text());
    }

    @Test
    void eigenerBefehl() {
        FsmBefehl lw = FsmKatalog.eigenerBefehl("m_rs1imm", "pc4", "-");
        assertEquals("neu rd, imm(rs1)", lw.syntax());
        assertEquals("I-Typ", lw.format());
        assertEquals(3, lw.zustaende());
        assertEquals("rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)", lw.wirkung());
        assertTrue(FsmTrainer.pruefen(lw, List.of(State.S2.signals, State.S3.signals, State.S4.signals)).richtig());
        Bewertung falsch = FsmTrainer.pruefen(lw, List.of(State.S2.signals, State.S3.signals, State.S7.signals));
        assertTrue(falsch.fehler().text().contains("rd erhält unbestimmt (?) statt Mem[rs1 + imm]"), falsch.fehler().text());
        assertSame(lw, FsmKatalog.befehlOderFehler("eigen:m_rs1imm,pc4,-"));

        FsmBefehl jalm = FsmKatalog.eigenerBefehl("pc4", "m_rs1imm", "-");
        assertEquals(befehl("jalm").zustaende(), jalm.zustaende());
        assertEquals("neu rd, imm(rs1)", jalm.syntax());
        FsmBefehl beqm = FsmKatalog.eigenerBefehl("-", "beq", "rs1imm");
        assertEquals("B-Typ", beqm.format());
        assertEquals("neu rs1, rs2, label", beqm.syntax());
        FsmBefehl swpc = FsmKatalog.eigenerBefehl("-", "pc4", "pcimm");
        assertEquals("S-Typ", swpc.format());
        assertEquals("neu rs2, imm", swpc.syntax());
        assertEquals("R-Typ", FsmKatalog.eigenerBefehl("-", "rs1rs2", "-").format());

        assertEquals("Ein bedingter Sprung hat das B-Format – darin gibt es kein rd.",
                assertThrows(IllegalArgumentException.class, () -> FsmKatalog.eigenerBefehl("pc4", "beq", "-")).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> FsmKatalog.eigenerBefehl("rs1imm", "pc4", "rs1imm"))
                .getMessage().startsWith("Kein RISC-V-Format hat rd, rs2 und ein Immediate"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> FsmKatalog.eigenerBefehl("-", "beq", "pcimm"))
                .getMessage().startsWith("Diese Kombination bräuchte in einem Zustand mehr als 5 Steuersignale"));
        assertEquals("Wählen Sie mindestens eine Wirkung (rd, PC oder Speicher).",
                assertThrows(IllegalArgumentException.class, () -> FsmKatalog.eigenerBefehl("-", "pc4", "-")).getMessage());
        assertThrows(IllegalArgumentException.class, () -> FsmKatalog.befehlOderFehler("eigen:x,pc4,-"));
        assertThrows(IllegalArgumentException.class, () -> FsmKatalog.befehlOderFehler("gibtsnicht"));
        // Meldungen sprechen von "der Befehl", nicht von der Kennung
        Bewertung rw = FsmTrainer.pruefen(swpc, List.of(List.of("ResultSrc = 00", "AdrSrc = 1", "MemWrite"), List.of("RegWrite")));
        assertFalse(rw.fehler().text().contains("eigen:"), rw.fehler().text());
    }

    /** Alle umsetzbaren eigenen Befehle (fuer die Gegenprobe). */
    private static List<FsmBefehl> eigene() {
        List<FsmBefehl> out = new ArrayList<>();
        for (FsmKatalog.Baustein rd : FsmKatalog.rdBausteine()) {
            for (FsmKatalog.Baustein pc : FsmKatalog.pcBausteine()) {
                for (FsmKatalog.Baustein m : FsmKatalog.memBausteine()) {
                    try {
                        out.add(FsmKatalog.eigenerBefehl(rd.id(), pc.id(), m.id()));
                    } catch (IllegalArgumentException e) {
                        // kein Format oder nichts gewaehlt
                    }
                }
            }
        }
        return out;
    }

    @Test
    void immediateVergessen() {
        Bewertung r = FsmTrainer.pruefen(befehl("addi"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 00", "ALUOp = 10"), List.of("ResultSrc = 00", "RegWrite")));
        assertFalse(r.richtig());
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().text().startsWith("Erster Fehler in Z1 (Takt 3): "), r.fehler().text());
        assertTrue(r.fehler().hinweise().contains("ALUSrcB = 00: Eingang B der ALU ist WriteData – im I-Typ gibt es kein rs2, "
                + "die Bits 24:20 gehören zum Immediate, WriteData ist also ein beliebiges Register."), r.fehler().hinweise().toString());
        assertTrue(r.fehler().hinweise().contains("Das Immediate (imm) aus dem Befehl wird nicht verwendet."), r.fehler().hinweise().toString());
        assertEquals(List.of("rd erhält am Ende unbestimmt (?) statt rs1 + imm."), r.folge());
        assertEquals(List.of("ALUOut ← ?"), r.ablauf().get(0));
        // im R-Typ: WriteData ist rs2
        Bewertung add = FsmTrainer.pruefen(befehl("add"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 10"), List.of("ResultSrc = 00", "RegWrite")));
        assertTrue(add.fehler().hinweise().contains("rs2 wird nicht verwendet."), add.fehler().hinweise().toString());
        assertTrue(add.fehler().hinweise().contains("ALUSrcB = 01: Eingang B ist ImmExt – im R-Typ gibt es kein Immediate."),
                add.fehler().hinweise().toString());
    }

    @Test
    void adrSrcFehlt() {
        Bewertung r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, List.of("ResultSrc = 00"), State.S4.signals));
        assertEquals(1, r.fehler().zustand());
        assertTrue(r.fehler().hinweise().contains("AdrSrc fehlt: Die Speicheradresse ist unbestimmt."), r.fehler().hinweise().toString());
        assertEquals(List.of("rd erhält am Ende unbestimmt (?) statt Mem[rs1 + imm]."), r.folge());
    }

    @Test
    void pcRegisterStattOldPc() {
        // jal mit ALUSrcA = 00: das PC-Register ist nach Fetch schon PC + 4
        Bewertung r = FsmTrainer.pruefen(befehl("jal"), List.of(
                List.of("ALUSrcA = 00", "ALUSrcB = 10", "ALUOp = 00", "ResultSrc = 00", "PCUpdate"), State.S7.signals));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().hinweise().stream().anyMatch(h -> h.startsWith("Die 4 gehört hier nicht dazu (das PC-Register")),
                r.fehler().hinweise().toString());
        assertEquals(List.of("rd erhält am Ende PC + 4 + 4 statt PC + 4."), r.folge());
    }

    @Test
    void regWriteImSTyp() {
        Bewertung r = FsmTrainer.pruefen(befehl("sw"), List.of(State.S2.signals,
                List.of("ResultSrc = 00", "AdrSrc = 1", "MemWrite", "RegWrite")));
        assertEquals(1, r.fehler().zustand());
        assertTrue(r.fehler().text().contains("Im S-Typ gibt es kein rd"), r.fehler().text());
    }

    @Test
    void beqMitAddition() {
        Bewertung r = FsmTrainer.pruefen(befehl("beq"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 00", "ALUOp = 00", "ResultSrc = 00", "Branch")));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().hinweise().contains("ALUOp = 00: die ALU addiert."), r.fehler().hinweise().toString());
        assertEquals(List.of("Der PC ist am Ende falls rs1 + rs2 = 0: PC + imm, sonst PC + 4 statt falls rs1 = rs2: PC + imm, sonst PC + 4."),
                r.folge());
    }

    @Test
    void pcUpdateFehlt() {
        Bewertung r = FsmTrainer.pruefen(befehl("jal"), List.of(
                List.of("ALUSrcA = 01", "ALUSrcB = 10", "ALUOp = 00", "ResultSrc = 00"), State.S7.signals));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().hinweise().contains("PCUpdate fehlt: Der PC übernimmt Result nicht."), r.fehler().hinweise().toString());
        assertEquals(List.of("Der PC ist am Ende PC + 4 statt PC + imm."), r.folge());
    }

    @Test
    void regelverstoesse() {
        Bewertung ir = FsmTrainer.pruefen(befehl("add"), List.of(State.S6.signals, List.of("ResultSrc = 00", "RegWrite", "IRWrite")));
        assertEquals(1, ir.fehler().zustand());
        assertTrue(ir.fehler().text().contains("IRWrite überschreibt das Befehlsregister"), ir.fehler().text());
        // richtige Wirkung, aber ALUResult direkt ins Registerfeld
        Bewertung direkt = FsmTrainer.pruefen(befehl("addi"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 10", "ResultSrc = 10", "RegWrite"), List.of()));
        assertFalse(direkt.richtig());
        assertEquals(0, direkt.fehler().zustand());
        assertTrue(direkt.fehler().text().contains("ALUResult darf im selben Takt nicht ins Registerfeld"), direkt.fehler().text());
        assertTrue(direkt.folge().get(0).startsWith("Am Ende stimmt die Wirkung zwar"), direkt.folge().toString());
    }

    @Test
    void eingabefehler() {
        Bewertung r = FsmTrainer.pruefen(befehl("add"), List.of(
                List.of("ALUSrc = 10", "ALUSrcA = 11", "AdrSrc", "ALUOp=10", "aluop = 01"), List.of("RegWrite = 2")));
        assertFalse(r.richtig());
        List<String> texte = r.eingabefehler().stream().map(FsmSignale.Eingabefehler::text).toList();
        assertEquals(5, texte.size(), texte.toString());
        assertTrue(texte.get(0).startsWith("Unbekanntes Signal „ALUSrc“"), texte.toString());
        assertEquals("ALUSrcA = 11 gibt es im Datenpfad nicht.", texte.get(1));
        assertEquals("AdrSrc braucht einen Wert, z. B. „AdrSrc = 1“.", texte.get(2));
        assertEquals("ALUOp steht mit zwei verschiedenen Werten im Zustand.", texte.get(3));
        assertEquals(1, r.eingabefehler().get(4).zustand());
        Bewertung keiner = FsmTrainer.pruefen(befehl("add"), List.of());
        assertEquals("Nach Decode sind 1 bis 6 Zustände möglich, nicht 0.", keiner.eingabefehler().get(0).text());
        List<List<String>> sieben = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            sieben.add(List.of());
        }
        assertEquals(1, FsmTrainer.pruefen(befehl("add"), sieben).eingabefehler().size());
        // Gross-/Kleinschreibung und Leerzeichen egal
        assertTrue(FsmTrainer.pruefen(befehl("add"), List.of(List.of("alusrca=10", " ALUSRCB = 00 ", "aluop = 10"),
                List.of("resultsrc=00", "regwrite=1", "", "MemWrite = 0"))).richtig());
    }

    // ------------------------------------------------------------------
    // Gegenprobe mit einer unabhaengigen konkreten Simulation (Zahlen statt Symbole)
    // ------------------------------------------------------------------

    /** Konkrete Laeufe je Fall: kleine Werte, rs1 = rs2, rs1 = -rs2, rs1 = -imm und Nullen (damit Zero = 1 und slt-Unterschiede vorkommen). */
    private static final int LAEUFE = 24;

    private static final String[] MUXE = {"ALUSrcA", "ALUSrcB", "ALUOp", "ResultSrc", "AdrSrc"};
    private static final String[] SCHREIB = {"RegWrite", "MemWrite", "PCUpdate", "Branch"};

    /** Zufaellig veraenderte Musterloesungen: Ergebnis der Pruefung muss zur konkreten Simulation passen. */
    @Test
    void gegenprobeMitZahlen() {
        Random r = new Random(4711);
        int geprueft = 0, richtig = 0;
        List<FsmBefehl> alle = new ArrayList<>(FsmKatalog.befehle());
        List<FsmBefehl> eigene = eigene();
        assertEquals(61, eigene.size());
        for (FsmBefehl b : eigene) {
            assertTrue(FsmSuche.eineLoesung(b).stream().allMatch(z -> z.size() <= FsmSignale.FELDER), b.id());
        }
        alle.addAll(eigene);
        for (FsmBefehl b : alle) {
            for (int v = 0; v < (b.gruppe() == FsmBefehl.Gruppe.EIGEN ? 120 : 400); v++) {
                List<List<String>> felder = new ArrayList<>();
                for (List<String> z : muster(b)) {
                    felder.add(new ArrayList<>(z));
                }
                int aenderungen = v == 0 ? 0 : 1 + r.nextInt(2);
                for (int a = 0; a < aenderungen; a++) {
                    veraendern(felder.get(r.nextInt(felder.size())), r);
                }
                // Zahl der Zustaende veraendern: letzten weglassen oder einen (leer/zufaellig) anhaengen
                int z = v == 0 ? 0 : r.nextInt(5);
                if (z == 1 && felder.size() > 1) {
                    felder.remove(felder.size() - 1);
                } else if (z == 2 && felder.size() < 6) {
                    List<String> neu = new ArrayList<>();
                    if (r.nextBoolean()) {
                        veraendern(neu, r);
                    }
                    felder.add(neu);
                }
                Bewertung bew = FsmTrainer.pruefen(b, felder);
                assertTrue(bew.eingabefehler().isEmpty(), bew.eingabefehler().toString());
                boolean regelSache = regelSache(b, felder);
                boolean endeStimmt = bew.richtig() || bew.folge().get(0).startsWith("Am Ende stimmt die Wirkung");
                int gleich = 0;
                for (long seed = 0; seed < LAEUFE; seed++) {
                    if (konkret(b, felder, seed)) {
                        gleich++;
                    }
                }
                String fall = b.id() + " " + felder + "\n" + bew.fehler() + "\n" + bew.folge() + "\n" + bew.ablauf();
                if (endeStimmt) {
                    assertEquals(LAEUFE, gleich, "symbolisch richtig, konkret nicht: " + fall);
                } else if (!regelSache) {
                    assertTrue(gleich < LAEUFE, "symbolisch falsch, konkret immer richtig: " + fall);
                }
                if (!bew.richtig()) {
                    assertNotNull(bew.fehler(), fall);
                    assertFalse(bew.fehler().hinweise().isEmpty() && bew.fehler().text().contains("nicht mehr erreichen"),
                            "ohne Hinweis: " + fall);
                }
                geprueft++;
                richtig += bew.richtig() ? 1 : 0;
            }
        }
        assertTrue(richtig > FsmKatalog.befehle().size(), "auch veraenderte Loesungen koennen richtig sein: " + richtig);
        assertTrue(geprueft > 15_000, "geprueft: " + geprueft);
    }

    private static void veraendern(List<String> z, Random r) {
        int art = r.nextInt(3);
        if (art == 0 && !z.isEmpty()) {
            z.remove(r.nextInt(z.size()));
            return;
        }
        String neu;
        if (r.nextBoolean()) {
            String m = MUXE[r.nextInt(MUXE.length)];
            neu = m + " = " + (m.equals("AdrSrc") ? Integer.toString(r.nextInt(2)) : new String[]{"00", "01", "10"}[r.nextInt(3)]);
        } else {
            neu = SCHREIB[r.nextInt(SCHREIB.length)];
        }
        String name = neu.split(" ")[0];
        z.removeIf(s -> s.split(" ")[0].equals(name));
        if (z.size() < FsmSignale.FELDER) {
            z.add(neu);
        }
    }

    /** Faelle, in denen nur eine Regel der Vorlesung verletzt ist, die Zahlen aber trotzdem stimmen koennen. */
    private static boolean regelSache(FsmBefehl b, List<List<String>> felder) {
        boolean geschrieben = false;
        for (List<String> z : felder) {
            // nach einem Schreibzugriff gelesen: symbolisch unbestimmt (Adressen koennten gleich sein), konkret fast nie gleich
            if (geschrieben && z.contains("AdrSrc = 1")) {
                return true;
            }
            geschrieben |= z.contains("MemWrite");
            boolean res10 = z.contains("ResultSrc = 10");
            if ((res10 && (z.contains("RegWrite") || z.contains("AdrSrc = 1"))) || (z.contains("RegWrite") && !b.hatRd())) {
                return true;
            }
            // Branch mit unvollstaendiger ALU: Zero ist unbestimmt, mit Zufallszahlen aber fast nie 1
            boolean aluVoll = z.stream().anyMatch(f -> f.startsWith("ALUSrcA")) && z.stream().anyMatch(f -> f.startsWith("ALUSrcB"))
                    && z.stream().anyMatch(f -> f.startsWith("ALUOp"));
            if (z.contains("Branch") && !aluVoll) {
                return true;
            }
        }
        return false;
    }

    /** Konkreter Lauf mit Zufallszahlen; stimmt die Wirkung? Nicht angegebene Signale = zufaellig. */
    private static boolean konkret(FsmBefehl b, List<List<String>> felder, long seed) {
        Random r = new Random(seed * 7919 + b.id().hashCode());
        int pc = 4 * r.nextInt(1 << 16), rs1 = r.nextInt(), rs2 = r.nextInt();
        int imm = b.hatImm() ? r.nextInt(4096) - 2048 : r.nextInt();
        if (seed >= LAEUFE / 2) { // kleine Werte, damit slt mit verschiedenen Operanden verschieden ausgeht
            rs1 = r.nextInt(17) - 8;
            rs2 = r.nextInt(17) - 8;
            imm = b.hatImm() ? r.nextInt(17) - 8 : imm;
        }
        switch ((int) (seed % 6)) {
            case 0 -> {
            }
            case 1 -> rs2 = rs1;
            case 2 -> rs2 = -rs1;
            case 3 -> rs1 = -imm;
            case 4 -> rs2 = 0;
            case 5 -> {
                rs1 = 0;
                rs2 = 0;
            }
            default -> throw new IllegalStateException();
        }
        int alias = (int) (seed % 3); // 0: rd = rs1, 1: rd = rs2, 2: verschieden
        long salz = r.nextLong();
        Map<Integer, Integer> speicher = new HashMap<>();
        java.util.function.IntUnaryOperator anfang = adr -> (int) ((adr * 0x9E3779B97F4A7C15L) ^ salz);
        int pcReg = pc + 4, aluOut = b.hatImm() ? pc + imm : r.nextInt(), data = r.nextInt();
        int a = b.hatRs1() ? rs1 : r.nextInt(), wd = b.hatRs2() ? rs2 : r.nextInt();
        Integer rd = null;
        int rdWert = 0;
        Map<Integer, Integer> geschrieben = new HashMap<>();
        for (List<String> z : felder) {
            Map<String, String> s = new HashMap<>();
            for (String f : z) {
                String[] t = f.split("=");
                s.put(t[0].trim(), t.length > 1 ? t[1].trim() : "1");
            }
            String sa = s.get("ALUSrcA"), sb = s.get("ALUSrcB"), op = s.get("ALUOp"), rs = s.get("ResultSrc"), as = s.get("AdrSrc");
            int x = sa == null ? r.nextInt() : sa.equals("00") ? pcReg : sa.equals("01") ? pc : a;
            int y = sb == null ? r.nextInt() : sb.equals("00") ? wd : sb.equals("01") ? (b.hatImm() ? imm : r.nextInt()) : 4;
            String o = op == null ? null : op.equals("00") ? "add" : op.equals("01") ? "sub" : b.funct();
            int alu = o == null ? r.nextInt() : switch (o) {
                case "add" -> x + y;
                case "sub" -> x - y;
                case "and" -> x & y;
                case "or" -> x | y;
                case "slt" -> x < y ? 1 : 0;
                default -> x * y;
            };
            int result = rs == null ? r.nextInt() : rs.equals("00") ? aluOut : rs.equals("01") ? data : alu;
            int adr = as == null ? r.nextInt() : as.equals("0") ? pcReg : result;
            int gelesen = speicher.getOrDefault(adr, anfang.applyAsInt(adr));
            if ("1".equals(s.get("MemWrite"))) {
                speicher.put(adr, wd);
                geschrieben.put(adr, wd);
            }
            boolean rw = "1".equals(s.get("RegWrite"));
            if (rw) {
                rd = result;
                rdWert = result;
            }
            // Befehle ohne bedingten Sprung: in der Haelfte der Laeufe gilt Zero = 1 (ein falsches Branch faellt so auf)
            boolean zero = alu == 0 || (seed % 2 == 1 && (ziel(b).pc() == null || !"wenn".equals(ziel(b).pc().op)));
            if ("1".equals(s.get("PCUpdate")) || ("1".equals(s.get("Branch")) && zero)) {
                pcReg = result;
            }
            aluOut = alu;
            data = gelesen;
            int neuA = b.hatRs1() ? rs1 : r.nextInt(), neuWd = b.hatRs2() ? rs2 : r.nextInt();
            if (rd != null && alias == 0) {
                neuA = rdWert;
            }
            if (rd != null && alias == 1) {
                neuWd = rdWert;
            }
            a = neuA;
            wd = neuWd;
        }
        Map<String, Integer> atome = Map.of("pc", pc, "rs1", rs1, "rs2", rs2, "imm", imm, "4", 4);
        FsmBefehl.Ziel ziel = b.ziel();
        Integer rdSoll = ziel.rd() == null ? null : wert(ziel.rd(), atome, anfang);
        int pcSoll = ziel.pc() == null ? pc + 4 : wert(ziel.pc(), atome, anfang);
        Map<Integer, Integer> memSoll = ziel.memAdr() == null ? Map.of()
                : Map.of(wert(ziel.memAdr(), atome, anfang), wert(ziel.memWert(), atome, anfang));
        return java.util.Objects.equals(rdSoll, rd) && pcSoll == pcReg && memSoll.equals(geschrieben);
    }

    private static FsmBefehl.Ziel ziel(FsmBefehl b) {
        return b.ziel();
    }

    private static int wert(FsmWert w, Map<String, Integer> atome, java.util.function.IntUnaryOperator speicher) {
        if (w.op == null) {
            return w.summanden.stream().mapToInt(atome::get).sum();
        }
        List<Integer> v = new ArrayList<>();
        for (FsmWert a : w.args) {
            v.add(wert(a, atome, speicher));
        }
        return switch (w.op) {
            case "M" -> speicher.applyAsInt(v.get(0));
            case "add" -> v.get(0) + v.get(1);
            case "sub" -> v.get(0) - v.get(1);
            case "and" -> v.get(0) & v.get(1);
            case "or" -> v.get(0) | v.get(1);
            case "slt" -> v.get(0) < v.get(1) ? 1 : 0;
            case "mul" -> v.get(0) * v.get(1);
            default -> v.get(0) == 0 ? v.get(1) : v.get(2); // wenn
        };
    }
}
