package de.ro.testat.fsm;

import de.ro.testat.exercise.cpu.MulticycleFsm.Kind;
import de.ro.testat.exercise.cpu.MulticycleFsm.State;
import de.ro.testat.exercise.cpu.NewInstructionFsm;
import de.ro.testat.fsm.FsmTrainer.Evaluation;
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

/**
 * FSM trainer: lecture and mehrtakt-neu solutions are correct; many changed solutions are cross-checked
 * with an independent concrete simulation.
 *
 * <p>Sources: [CH00], [Avizienis85]. See SOURCES.md.
 */
class FsmTrainerTest {

    private static FsmInstruction befehl(String id) {
        return FsmCatalog.befehl(id).orElseThrow();
    }

    /** Lecture states (S0-S10) for a standard instruction, without Fetch and Decode. */
    private static List<State> pfad(FsmInstruction b) {
        Kind k = switch (b.id()) {
            case "lw" -> Kind.LW;
            case "sw" -> Kind.SW;
            case "beq" -> Kind.BEQ;
            case "jal" -> Kind.JAL;
            default -> b.typ() == 'R' ? Kind.R : Kind.I;
        };
        return k.path.subList(2, k.path.size());
    }

    /** Model solution: lecture or mehrtakt-neu, for custom instructions the one found. */
    private static List<List<String>> muster(FsmInstruction b) {
        List<List<String>> felder = new ArrayList<>();
        if (b.gruppe() == FsmInstruction.Group.EIGEN) {
            return FsmSearch.eineLoesung(b);
        }
        if (b.gruppe() == FsmInstruction.Group.STANDARD) {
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

    /** The extend unit of the lecture only knows I, S, B and J immediates. */
    @Test
    void everyFormatHasAnImmediateInTheLectureDatapath() {
        String erlaubt = "RISBJ";
        for (FsmInstruction b : FsmCatalog.befehle()) {
            assertTrue(erlaubt.indexOf(b.typ()) >= 0, b.id() + " " + b.format());
        }
        for (FsmCatalog.BuildingBlock rd : FsmCatalog.rdBausteine()) {
            for (FsmCatalog.BuildingBlock pc : FsmCatalog.pcBausteine()) {
                try {
                    FsmInstruction b = FsmCatalog.eigenerBefehl(rd.id(), pc.id(), "-");
                    assertTrue(erlaubt.indexOf(b.typ()) >= 0, b.id() + " " + b.format());
                } catch (IllegalArgumentException e) {
                    // combination without a format
                }
            }
        }
        assertEquals("neu rd, imm", FsmCatalog.eigenerBefehl("pcimm", "pc4", "-").syntax());
    }

    @Test
    void alleBefehleDa() {
        assertEquals(14, FsmCatalog.befehle().stream().filter(b -> b.gruppe() == FsmInstruction.Group.STANDARD).count());
        assertEquals(NewInstructionFsm.CATALOG.size(), FsmCatalog.befehle().stream().filter(b -> b.gruppe() == FsmInstruction.Group.NEU).count());
        assertEquals("rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)", befehl("lw").wirkung());
        assertEquals("falls rs1 = rs2: PC ← PC + imm, sonst PC ← PC + 4", befehl("beq").wirkung());
        assertEquals("rd ← rs1 AND imm; PC ← PC + 4 (schon in Fetch)", befehl("andi").wirkung());
    }

    /** Number of states as in the lecture or mehrtakt-neu, and the model solution is correct. */
    @Test
    void musterloesungenRichtig() {
        for (FsmInstruction b : FsmCatalog.befehle()) {
            List<List<String>> m = muster(b);
            assertEquals(m.size(), b.zustaende(), b.id());
            Evaluation r = FsmTrainer.pruefen(b, m);
            assertTrue(r.eingabefehler().isEmpty(), b.id() + " " + r.eingabefehler());
            assertTrue(r.richtig(), b.id() + ": " + r.fehler() + " " + r.folge() + " " + r.ablauf());
        }
    }

    /** The solution found fits into 5 fields per state and is correct. */
    @Test
    void eineLoesungIstRichtig() {
        for (FsmInstruction b : FsmCatalog.befehle()) {
            List<List<String>> l = FsmSearch.eineLoesung(b);
            assertEquals(b.zustaende(), l.size(), b.id());
            assertTrue(l.stream().allMatch(z -> z.size() <= FsmSignals.FELDER), b.id() + " " + l);
            assertTrue(FsmTrainer.pruefen(b, l).richtig(), b.id() + " " + l);
        }
    }

    /** The FSM only sees the opcode: ALUOp = 00 works for add, but the state is also used for sub, and, ... */
    @Test
    void festeAluOperationMitHinweis() {
        Map<String, String> fest = Map.of("add", "00", "sub", "01", "addi", "00");
        for (FsmInstruction b : FsmCatalog.befehle()) {
            assertNull(FsmTrainer.pruefen(b, muster(b)).hinweis(), b.id()); // lw, sw, jal, ... need ALUOp = 00
            String aluOp = fest.get(b.id());
            if (aluOp == null) {
                continue;
            }
            List<String> rechnen = List.of("ALUSrcA = 10", "ALUSrcB = " + (b.typ() == 'R' ? "00" : "01"), "ALUOp = " + aluOp);
            Evaluation r = FsmTrainer.pruefen(b, List.of(rechnen, State.S7.signals));
            assertTrue(r.richtig(), r.toString());
            assertTrue(r.hinweis().startsWith("ALUOp = " + aluOp + " passt hier aber nur für " + b.id() + ": "), r.hinweis());
            assertTrue(r.hinweis().contains(b.typ() == 'R' ? "alle R-Typ-Befehle" : "alle I-Typ-ALU-Befehle"), r.hinweis());
            // both hints
            String beide = FsmTrainer.pruefen(b, List.of(rechnen, State.S7.signals, List.of())).hinweis();
            assertTrue(beide.startsWith("Es geht auch mit 2 Zuständen") && beide.contains("passt hier aber nur für"), beide);
        }
    }

    /** More states than needed: correct, with a hint. */
    @Test
    void mehrZustaendeAlsNoetig() {
        Evaluation r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, State.S3.signals, State.S4.signals, List.of()));
        assertTrue(r.richtig(), r.toString());
        assertEquals("Es geht auch mit 3 Zuständen nach Decode. Im Testat ist die kürzeste Folge gefragt.", r.hinweis());
        // detour: compute first, then read, over two states
        Evaluation umweg = FsmTrainer.pruefen(befehl("addi"), List.of(State.S8.signals, List.of("ALUSrcA = 10", "ALUSrcB = 01",
                "ALUOp = 10"), State.S7.signals));
        assertTrue(umweg.richtig(), umweg.toString());
        assertNull(FsmTrainer.pruefen(befehl("addi"), List.of(State.S8.signals, State.S7.signals)).hinweis());
    }

    /** Too few states: correct so far, something is missing. */
    @Test
    void zuWenigeZustaende() {
        Evaluation r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, State.S3.signals));
        assertFalse(r.richtig());
        assertEquals(2, r.fehler().zustand());
        assertEquals(List.of("Bis Z2 stimmt alles, es fehlt noch mindestens ein Zustand."), r.fehler().gruende());
        assertEquals(List.of("rd wird nicht geschrieben (gewünscht: rd ← Mem[rs1 + imm])."), r.folge());
        // cannot be saved: this is an error in Z1, even with more states
        Evaluation kaputt = FsmTrainer.pruefen(befehl("jal"), List.of(List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 00",
                "ResultSrc = 00", "RegWrite")));
        assertEquals(0, kaputt.fehler().zustand());
        assertTrue(kaputt.fehler().gruende().get(0).contains("rd erhält PC + imm statt PC + 4"), kaputt.fehler().gruende().toString());
    }

    @Test
    void eigenerBefehl() {
        FsmInstruction lw = FsmCatalog.eigenerBefehl("m_rs1imm", "pc4", "-");
        assertEquals("neu rd, imm(rs1)", lw.syntax());
        assertEquals("I-Typ", lw.format());
        assertEquals(3, lw.zustaende());
        assertEquals("rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)", lw.wirkung());
        assertTrue(FsmTrainer.pruefen(lw, List.of(State.S2.signals, State.S3.signals, State.S4.signals)).richtig());
        Evaluation falsch = FsmTrainer.pruefen(lw, List.of(State.S2.signals, State.S3.signals, State.S7.signals));
        assertTrue(falsch.fehler().gruende().get(0).contains("rd erhält unbestimmt statt Mem[rs1 + imm]"), falsch.fehler().gruende().toString());
        assertSame(lw, FsmCatalog.befehlOderFehler("eigen:m_rs1imm,pc4,-"));

        FsmInstruction jalm = FsmCatalog.eigenerBefehl("pc4", "m_rs1imm", "-");
        assertEquals(befehl("jalm").zustaende(), jalm.zustaende());
        assertEquals("neu rd, imm(rs1)", jalm.syntax());
        FsmInstruction beqm = FsmCatalog.eigenerBefehl("-", "beq", "rs1imm");
        assertEquals("B-Typ", beqm.format());
        assertEquals("neu rs1, rs2, label", beqm.syntax());
        FsmInstruction swpc = FsmCatalog.eigenerBefehl("-", "pc4", "pcimm");
        assertEquals("S-Typ", swpc.format());
        assertEquals("neu rs2, imm", swpc.syntax());
        assertEquals("R-Typ", FsmCatalog.eigenerBefehl("-", "rs1rs2", "-").format());

        assertEquals("Ein bedingter Sprung hat das B-Format – darin gibt es kein rd.",
                assertThrows(IllegalArgumentException.class, () -> FsmCatalog.eigenerBefehl("pc4", "beq", "-")).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> FsmCatalog.eigenerBefehl("rs1imm", "pc4", "rs1imm"))
                .getMessage().startsWith("Kein RISC-V-Format hat rd, rs2 und ein Immediate"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> FsmCatalog.eigenerBefehl("-", "beq", "pcimm"))
                .getMessage().startsWith("Diese Kombination bräuchte in einem Zustand mehr als 5 Steuersignale"));
        assertEquals("Wählen Sie mindestens eine Wirkung (rd, PC oder Speicher).",
                assertThrows(IllegalArgumentException.class, () -> FsmCatalog.eigenerBefehl("-", "pc4", "-")).getMessage());
        assertThrows(IllegalArgumentException.class, () -> FsmCatalog.befehlOderFehler("eigen:x,pc4,-"));
        assertThrows(IllegalArgumentException.class, () -> FsmCatalog.befehlOderFehler("gibtsnicht"));
        // messages say "der Befehl", not the id
        Evaluation rw = FsmTrainer.pruefen(swpc, List.of(List.of("ResultSrc = 00", "AdrSrc = 1", "MemWrite"), List.of("RegWrite")));
        assertFalse(rw.fehler().gruende().get(0).contains("eigen:"), rw.fehler().gruende().toString());
    }

    /** All feasible custom instructions (for the cross-check). */
    private static List<FsmInstruction> eigene() {
        List<FsmInstruction> out = new ArrayList<>();
        for (FsmCatalog.BuildingBlock rd : FsmCatalog.rdBausteine()) {
            for (FsmCatalog.BuildingBlock pc : FsmCatalog.pcBausteine()) {
                for (FsmCatalog.BuildingBlock m : FsmCatalog.memBausteine()) {
                    try {
                        out.add(FsmCatalog.eigenerBefehl(rd.id(), pc.id(), m.id()));
                    } catch (IllegalArgumentException e) {
                        // no format or nothing chosen
                    }
                }
            }
        }
        return out;
    }

    @Test
    void immediateVergessen() {
        Evaluation r = FsmTrainer.pruefen(befehl("addi"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 00", "ALUOp = 10"), List.of("ResultSrc = 00", "RegWrite")));
        assertFalse(r.richtig());
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().gruende().contains("ALUSrcB = 00: Eingang B der ALU ist WriteData – im I-Typ gibt es kein rs2, "
                + "die Bits 24:20 gehören zum Immediate, WriteData ist also ein beliebiges Register."), r.fehler().gruende().toString());
        assertTrue(r.fehler().gruende().contains("In der Rechnung fehlt imm."), r.fehler().gruende().toString());
        assertEquals(List.of("rd erhält am Ende unbestimmt statt rs1 + imm."), r.folge());
        assertEquals(List.of("ALUOut ← unbestimmt"), r.ablauf().get(0));
        // R type: WriteData is rs2
        Evaluation add = FsmTrainer.pruefen(befehl("add"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 10"), List.of("ResultSrc = 00", "RegWrite")));
        assertTrue(add.fehler().gruende().contains("In der Rechnung fehlt rs2."), add.fehler().gruende().toString());
        assertTrue(add.fehler().gruende().contains("ALUSrcB = 01: Eingang B ist ImmExt – im R-Typ gibt es kein Immediate."),
                add.fehler().gruende().toString());
    }

    @Test
    void adrSrcFehlt() {
        Evaluation r = FsmTrainer.pruefen(befehl("lw"), List.of(State.S2.signals, List.of("ResultSrc = 00"), State.S4.signals));
        assertEquals(1, r.fehler().zustand());
        assertTrue(r.fehler().gruende().contains("AdrSrc fehlt: Die Speicheradresse ist unbestimmt."), r.fehler().gruende().toString());
        assertEquals(List.of("rd erhält am Ende unbestimmt statt Mem[rs1 + imm]."), r.folge());
    }

    @Test
    void pcRegisterStattOldPc() {
        // jal with ALUSrcA = 00: the PC register is already PC + 4 after Fetch
        Evaluation r = FsmTrainer.pruefen(befehl("jal"), List.of(
                List.of("ALUSrcA = 00", "ALUSrcB = 10", "ALUOp = 00", "ResultSrc = 00", "PCUpdate"), State.S7.signals));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().gruende().stream().anyMatch(h -> h.startsWith("4 gehört nicht in die Rechnung. Das PC-Register")),
                r.fehler().gruende().toString());
        assertEquals(List.of("rd erhält am Ende PC + 4 + 4 statt PC + 4."), r.folge());
    }

    /** One cause = one sentence, also if a superfluous signal and its wrong effect are both found. */
    @Test
    void jederGrundNurEinmal() {
        assertEquals(List.of("AdrSrc = 1 mit ResultSrc = 10: Die Speicheradresse käme direkt aus der ALU, zu spät für den Speicher "
                + "im selben Takt. Sie wird erst in ALUOut gespeichert."), gruende("lw", State.S2.signals,
                List.of("ResultSrc = 10", "AdrSrc = 1"), State.S4.signals));
        assertEquals(List.of("RegWrite: jm schreibt kein Register."), gruende("jm", State.S2.signals, State.S3.signals,
                List.of("ResultSrc = 01", "PCUpdate", "RegWrite")));
        assertEquals(List.of("RegWrite ist hier zu viel: rd erhält unbestimmt statt rs1 + rs2."), gruende("add",
                List.of("ALUSrcA = 10", "ALUSrcB = 00", "ALUOp = 10", "RegWrite"), State.S7.signals));
        assertEquals(List.of("ALUSrcA = 00: Eingang A der ALU ist das PC-Register (= PC + 4).",
                "In der Rechnung fehlt rs1; PC und 4 gehören nicht hinein."), gruende("add",
                List.of("ALUSrcA = 00", "ALUSrcB = 00", "ALUOp = 10"), State.S7.signals));
    }

    @SafeVarargs
    private static List<String> gruende(String id, List<String>... zustaende) {
        return FsmTrainer.pruefen(befehl(id), List.of(zustaende)).fehler().gruende();
    }

    @Test
    void regWriteImSTyp() {
        Evaluation r = FsmTrainer.pruefen(befehl("sw"), List.of(State.S2.signals,
                List.of("ResultSrc = 00", "AdrSrc = 1", "MemWrite", "RegWrite")));
        assertEquals(1, r.fehler().zustand());
        assertTrue(r.fehler().gruende().get(0).contains("Im S-Typ gibt es kein rd"), r.fehler().gruende().toString());
    }

    @Test
    void beqMitAddition() {
        Evaluation r = FsmTrainer.pruefen(befehl("beq"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 00", "ALUOp = 00", "ResultSrc = 00", "Branch")));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().gruende().contains("ALUOp = 00: die ALU addiert."), r.fehler().gruende().toString());
        assertEquals(List.of("Der PC ist am Ende falls rs1 + rs2 = 0: PC + imm, sonst PC + 4 statt falls rs1 = rs2: PC + imm, sonst PC + 4."),
                r.folge());
    }

    @Test
    void pcUpdateFehlt() {
        Evaluation r = FsmTrainer.pruefen(befehl("jal"), List.of(
                List.of("ALUSrcA = 01", "ALUSrcB = 10", "ALUOp = 00", "ResultSrc = 00"), State.S7.signals));
        assertEquals(0, r.fehler().zustand());
        assertTrue(r.fehler().gruende().contains("PCUpdate fehlt: Der PC übernimmt Result nicht."), r.fehler().gruende().toString());
        assertEquals(List.of("Der PC ist am Ende PC + 4 statt PC + imm."), r.folge());
    }

    @Test
    void regelverstoesse() {
        Evaluation ir = FsmTrainer.pruefen(befehl("add"), List.of(State.S6.signals, List.of("ResultSrc = 00", "RegWrite", "IRWrite")));
        assertEquals(1, ir.fehler().zustand());
        assertTrue(ir.fehler().gruende().get(0).contains("IRWrite überschreibt das Befehlsregister"), ir.fehler().gruende().toString());
        // correct effect, but ALUResult directly into the register file
        Evaluation direkt = FsmTrainer.pruefen(befehl("addi"), List.of(
                List.of("ALUSrcA = 10", "ALUSrcB = 01", "ALUOp = 10", "ResultSrc = 10", "RegWrite"), List.of()));
        assertFalse(direkt.richtig());
        assertEquals(0, direkt.fehler().zustand());
        assertTrue(direkt.fehler().gruende().get(0).contains("ALUResult darf im selben Takt nicht ins Registerfeld"), direkt.fehler().gruende().toString());
        assertTrue(direkt.folge().get(0).startsWith("Am Ende stimmt die Wirkung zwar"), direkt.folge().toString());
    }

    @Test
    void eingabefehler() {
        Evaluation r = FsmTrainer.pruefen(befehl("add"), List.of(
                List.of("ALUSrc = 10", "ALUSrcA = 11", "AdrSrc", "ALUOp=10", "aluop = 01"), List.of("RegWrite = 2")));
        assertFalse(r.richtig());
        List<String> texte = r.eingabefehler().stream().map(FsmSignals.InputError::text).toList();
        assertEquals(5, texte.size(), texte.toString());
        assertTrue(texte.get(0).startsWith("Unbekanntes Signal „ALUSrc“"), texte.toString());
        assertEquals("ALUSrcA = 11 gibt es im Datenpfad nicht.", texte.get(1));
        assertEquals("AdrSrc braucht einen Wert, z. B. „AdrSrc = 1“.", texte.get(2));
        assertEquals("ALUOp steht mit zwei verschiedenen Werten im Zustand.", texte.get(3));
        assertEquals(1, r.eingabefehler().get(4).zustand());
        Evaluation keiner = FsmTrainer.pruefen(befehl("add"), List.of());
        assertEquals("Nach Decode sind 1 bis 6 Zustände möglich, nicht 0.", keiner.eingabefehler().get(0).text());
        List<List<String>> sieben = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            sieben.add(List.of());
        }
        assertEquals(1, FsmTrainer.pruefen(befehl("add"), sieben).eingabefehler().size());
        // case and spaces do not matter
        assertTrue(FsmTrainer.pruefen(befehl("add"), List.of(List.of("alusrca=10", " ALUSRCB = 00 ", "aluop = 10"),
                List.of("resultsrc=00", "regwrite=1", "", "MemWrite = 0"))).richtig());
    }

    // --- Cross-check with an independent concrete simulation (numbers instead of symbols) ---

    /** Concrete runs per case: small values, rs1 = rs2, rs1 = -rs2, rs1 = -imm and zeros (Zero = 1 and slt differ). */
    private static final int LAEUFE = 24;

    private static final String[] MUXE = {"ALUSrcA", "ALUSrcB", "ALUOp", "ResultSrc", "AdrSrc"};
    private static final String[] SCHREIB = {"RegWrite", "MemWrite", "PCUpdate", "Branch"};

    /** Randomly changed model solutions: the check result must match the concrete simulation. */
    @Test
    void gegenprobeMitZahlen() {
        Random r = new Random(4711);
        int geprueft = 0, richtig = 0;
        List<FsmInstruction> alle = new ArrayList<>(FsmCatalog.befehle());
        List<FsmInstruction> eigene = eigene();
        assertEquals(61, eigene.size());
        for (FsmInstruction b : eigene) {
            assertTrue(FsmSearch.eineLoesung(b).stream().allMatch(z -> z.size() <= FsmSignals.FELDER), b.id());
        }
        alle.addAll(eigene);
        for (FsmInstruction b : alle) {
            for (int v = 0; v < (b.gruppe() == FsmInstruction.Group.EIGEN ? 120 : 400); v++) {
                List<List<String>> felder = new ArrayList<>();
                for (List<String> z : muster(b)) {
                    felder.add(new ArrayList<>(z));
                }
                int aenderungen = v == 0 ? 0 : 1 + r.nextInt(2);
                for (int a = 0; a < aenderungen; a++) {
                    veraendern(felder.get(r.nextInt(felder.size())), r);
                }
                // change the number of states: drop the last or append one (empty/random)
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
                Evaluation bew = FsmTrainer.pruefen(b, felder);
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
                    assertFalse(bew.fehler().gruende().isEmpty() || bew.fehler().gruende().get(0).contains("nicht mehr erreichen"),
                            "ohne Grund: " + fall);
                }
                geprueft++;
                richtig += bew.richtig() ? 1 : 0;
            }
        }
        assertTrue(richtig > FsmCatalog.befehle().size(), "auch veränderte Lösungen können richtig sein: " + richtig);
        assertTrue(geprueft > 15_000, "geprüft: " + geprueft);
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
        if (z.size() < FsmSignals.FELDER) {
            z.add(neu);
        }
    }

    /** Cases where only a lecture rule is broken but the numbers may still be right. */
    private static boolean regelSache(FsmInstruction b, List<List<String>> felder) {
        boolean geschrieben = false;
        for (List<String> z : felder) {
            // read after a write: symbolically undefined (addresses may be equal), concretely almost never equal
            if (geschrieben && z.contains("AdrSrc = 1")) {
                return true;
            }
            geschrieben |= z.contains("MemWrite");
            boolean res10 = z.contains("ResultSrc = 10");
            if ((res10 && (z.contains("RegWrite") || z.contains("AdrSrc = 1"))) || (z.contains("RegWrite") && !b.hatRd())) {
                return true;
            }
            // branch with incomplete ALU: Zero is undefined, but with random numbers almost never 1
            boolean aluVoll = z.stream().anyMatch(f -> f.startsWith("ALUSrcA")) && z.stream().anyMatch(f -> f.startsWith("ALUSrcB"))
                    && z.stream().anyMatch(f -> f.startsWith("ALUOp"));
            if (z.contains("Branch") && !aluVoll) {
                return true;
            }
        }
        return false;
    }

    /** Concrete run with random numbers; is the effect right? Signals not given = random. */
    private static boolean konkret(FsmInstruction b, List<List<String>> felder, long seed) {
        Random r = new Random(seed * 7919 + b.id().hashCode());
        int pc = 4 * r.nextInt(1 << 16), rs1 = r.nextInt(), rs2 = r.nextInt();
        int imm = b.hatImm() ? r.nextInt(4096) - 2048 : r.nextInt();
        if (seed >= LAEUFE / 2) { // small values, so slt gives different results for different operands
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
        int alias = (int) (seed % 3); // 0: rd = rs1, 1: rd = rs2, 2: different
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
            // instructions without a conditional branch: Zero = 1 in half of the runs (catches a wrong Branch)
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
        FsmInstruction.Effect ziel = b.ziel();
        Integer rdSoll = ziel.rd() == null ? null : wert(ziel.rd(), atome, anfang);
        int pcSoll = ziel.pc() == null ? pc + 4 : wert(ziel.pc(), atome, anfang);
        Map<Integer, Integer> memSoll = ziel.memAdr() == null ? Map.of()
                : Map.of(wert(ziel.memAdr(), atome, anfang), wert(ziel.memWert(), atome, anfang));
        return java.util.Objects.equals(rdSoll, rd) && pcSoll == pcReg && memSoll.equals(geschrieben);
    }

    private static FsmInstruction.Effect ziel(FsmInstruction b) {
        return b.ziel();
    }

    private static int wert(FsmValue w, Map<String, Integer> atome, java.util.function.IntUnaryOperator speicher) {
        if (w.op == null) {
            return w.summanden.stream().mapToInt(atome::get).sum();
        }
        List<Integer> v = new ArrayList<>();
        for (FsmValue a : w.args) {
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
