package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.MulticycleFsm.State;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Automaten-Trainer fuer die Webseite: Studierende waehlen einen Befehl (aus der Vorlesung oder einen
 * neuen wie in "mehrtakt-neu"), fuellen die Zustaende nach Fetch (S0) und Decode (S1) mit
 * Steuersignalen aus und bekommen beim Pruefen die erste fehlerhafte Stelle, Hinweise und die Folgen.
 *
 * <p>Eigenes, vollstaendiges Modell des Mehrtakt-Datenpfads (Harris &amp; Harris, RISC-V Edition) mit allen
 * Signalen der Vorlesung (AdrSrc, IRWrite, ALUSrcA, ALUSrcB, ALUOp, ResultSrc, PCUpdate, Branch, RegWrite,
 * MemWrite); Werte sind symbolisch ({@link FsmWert}). Regeln wie in {@link Datapath}: die Register ALUOut,
 * Data, A und WriteData uebernehmen in jedem Takt einen neuen Wert; ALUResult darf im selben Takt nur in
 * den PC, nicht ins Registerfeld und nicht als Speicheradresse. Anders als {@link Datapath} werden Verstoesse
 * nicht verworfen, sondern gemeldet. Die Generator-Aufgaben benutzen dieses Modell nicht.
 *
 * <p>Die Zahl der Zustaende je Befehl ist die kleinste, mit der die Wirkung erreichbar ist
 * (fuer die Vorlesungsbefehle dieselbe wie im Steuerwerk S0-S10, fuer die neuen dieselbe wie in mehrtakt-neu;
 * siehe FsmTrainerTest).
 */
public final class FsmTrainer {

    /** Eingabefelder je Zustand (S9 und S10 brauchen 5 Signale). */
    public static final int FELDER = 5;

    /** Hoechstens so viele Zustaende nach Decode. */
    static final int MAX_ZUSTAENDE = 6;

    private FsmTrainer() {
    }

    // ------------------------------------------------------------------
    // Befehle
    // ------------------------------------------------------------------

    /** Wirkung: rd, PC (null = bleibt PC + 4 aus Fetch), Speicher (Adresse, Wert). */
    record Ziel(FsmWert rd, FsmWert pc, FsmWert memAdr, FsmWert memWert) {
    }

    /**
     * Befehl fuer den Trainer.
     *
     * @param gruppe "standard" (Steuerwerk der Vorlesung) oder "neu" (wie in mehrtakt-neu)
     * @param typ    Format: R, I, S, B, U oder J (welche Felder es gibt)
     * @param funct  ALU-Operation bei ALUOp = 10 (aus funct3/funct7), null = nicht festgelegt
     */
    public record Befehl(String id, String gruppe, String syntax, String format, char typ, String funct, Ziel ziel,
                         int zustaende) {

        boolean hatRd() {
            return typ != 'S' && typ != 'B';
        }

        boolean hatRs1() {
            return typ == 'R' || typ == 'I' || typ == 'S' || typ == 'B';
        }

        boolean hatRs2() {
            return typ == 'R' || typ == 'S' || typ == 'B';
        }

        boolean hatImm() {
            return typ != 'R';
        }

        /** Wirkung als Text, z. B. "rd ← Mem[rs1 + imm]; PC ← PC + 4 (schon in Fetch)". */
        public String wirkung() {
            List<String> w = new ArrayList<>();
            if (ziel.rd() != null) {
                w.add("rd ← " + ziel.rd().text);
            }
            if (ziel.memAdr() != null) {
                w.add("Mem[" + ziel.memAdr().text + "] ← " + ziel.memWert().text);
            }
            if (ziel.pc() == null) {
                w.add("PC ← PC + 4 (schon in Fetch)");
            } else if ("wenn".equals(ziel.pc().op)) {
                List<FsmWert> a = ziel.pc().args;
                w.add("falls " + FsmWert.bedingung(a.get(0)) + ": PC ← " + a.get(1).text + ", sonst PC ← " + a.get(2).text);
            } else {
                w.add("PC ← " + ziel.pc().text);
            }
            return String.join("; ", w);
        }
    }

    private static List<Befehl> befehle;

    /** Erst die Befehle aus dem Steuerwerk der Vorlesung, dann die neuen aus mehrtakt-neu. */
    public static synchronized List<Befehl> befehle() {
        if (befehle == null) {
            List<Befehl> roh = new ArrayList<>();
            FsmWert rs1 = FsmWert.atom("rs1"), rs2 = FsmWert.atom("rs2"), imm = FsmWert.atom("imm");
            FsmWert pc = FsmWert.atom("pc"), vier = FsmWert.atom("4");
            FsmWert adr = FsmWert.alu("add", rs1, imm);
            // lw/sw: funct3 = 010 -> der ALU-Decoder waehlt bei ALUOp = 10 slt
            roh.add(standard("lw", "lw rd, imm(rs1)", "I-Typ", 'I', "slt", new Ziel(FsmWert.mem(adr), null, null, null)));
            roh.add(standard("sw", "sw rs2, imm(rs1)", "S-Typ", 'S', "slt", new Ziel(null, null, adr, rs2)));
            for (String op : List.of("add", "sub", "and", "or", "slt", "mul")) {
                roh.add(standard(op, op + " rd, rs1, rs2", "R-Typ", 'R', op, new Ziel(FsmWert.alu(op, rs1, rs2), null, null, null)));
            }
            for (String op : List.of("add", "and", "or", "slt")) {
                String m = op + "i";
                roh.add(standard(m, m + " rd, rs1, imm", "I-Typ", 'I', op, new Ziel(FsmWert.alu(op, rs1, imm), null, null, null)));
            }
            roh.add(standard("beq", "beq rs1, rs2, label", "B-Typ", 'B', null, new Ziel(null,
                    FsmWert.wenn(FsmWert.alu("sub", rs1, rs2), FsmWert.alu("add", pc, imm), FsmWert.alu("add", pc, vier)), null, null)));
            roh.add(standard("jal", "jal rd, label", "J-Typ", 'J', null,
                    new Ziel(FsmWert.alu("add", pc, vier), FsmWert.alu("add", pc, imm), null, null)));
            for (NewInstructionFsm.Instr ins : NewInstructionFsm.CATALOG) {
                Datapath.Goal g = ins.goal();
                roh.add(new Befehl(ins.mnemonic(), "neu", ins.syntax(), ins.format(), ins.format().charAt(0), null,
                        new Ziel(FsmWert.ausDatapath(g.rd()), FsmWert.ausDatapath(g.pc()), FsmWert.ausDatapath(g.memAddr()),
                                FsmWert.ausDatapath(g.memVal())), 0));
            }
            List<Befehl> fertig = new ArrayList<>();
            for (Befehl b : roh) {
                int n = minimaleZustaende(b);
                if (n > 0) {
                    fertig.add(new Befehl(b.id(), b.gruppe(), b.syntax(), b.format(), b.typ(), b.funct(), b.ziel(), n));
                }
            }
            befehle = List.copyOf(fertig);
        }
        return befehle;
    }

    private static Befehl standard(String id, String syntax, String format, char typ, String funct, Ziel ziel) {
        return new Befehl(id, "standard", syntax, format, typ, funct, ziel, 0);
    }

    public static Optional<Befehl> befehl(String id) {
        for (Befehl b : befehle()) {
            if (b.id().equals(id)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** Fetch und Decode, wie in der Vorlesung (fest, nicht auszufuellen). */
    public static List<String> fetchSignale() {
        return State.S0.signals;
    }

    public static List<String> decodeSignale() {
        return State.S1.signals;
    }

    // ------------------------------------------------------------------
    // Signale
    // ------------------------------------------------------------------

    /** Ein Zustand: Multiplexer (null = nicht angegeben, beliebig) und Schreibsignale. */
    record Signale(String srcA, String srcB, String aluOp, String resultSrc, String adrSrc,
                   boolean irWrite, boolean pcUpdate, boolean branch, boolean regWrite, boolean memWrite) {

        static final Signale LEER = new Signale(null, null, null, null, null, false, false, false, false, false);

        boolean aluBenutzt() {
            return srcA != null || srcB != null || aluOp != null;
        }
    }

    /** Multiplexer-Signale mit Breite in Bit und erlaubten Werten. */
    private static final String[] MUX = {"AdrSrc", "ALUSrcA", "ALUSrcB", "ALUOp", "ResultSrc"};
    private static final String[] SCHREIB = {"IRWrite", "PCUpdate", "Branch", "RegWrite", "MemWrite"};

    /** Vorschlaege fuer die Eingabefelder (Schreibweise der Vorlesung). */
    public static List<String> vorschlaege() {
        return List.of("ALUSrcA = 00", "ALUSrcA = 01", "ALUSrcA = 10", "ALUSrcB = 00", "ALUSrcB = 01", "ALUSrcB = 10",
                "ALUOp = 00", "ALUOp = 01", "ALUOp = 10", "ResultSrc = 00", "ResultSrc = 01", "ResultSrc = 10",
                "AdrSrc = 0", "AdrSrc = 1", "RegWrite", "MemWrite", "PCUpdate", "Branch", "IRWrite");
    }

    /** Eingabefehler: Zustand (0 = erster neuer Zustand), Feld (0-4), Text. */
    public record Eingabefehler(int zustand, int feld, String text) {
    }

    /** Liest die Felder eines Zustands; Fehler kommen in fehler. */
    static Signale lesen(int zustand, List<String> felder, List<Eingabefehler> fehler) {
        Map<String, String> werte = new HashMap<>();
        if (felder.size() > FELDER) {
            fehler.add(new Eingabefehler(zustand, FELDER, "Höchstens " + FELDER + " Signale je Zustand."));
        }
        for (int f = 0; f < felder.size() && f < FELDER; f++) {
            String roh = felder.get(f) == null ? "" : felder.get(f).trim();
            if (roh.isEmpty()) {
                continue;
            }
            String name = roh, wert = null;
            int gleich = roh.indexOf('=');
            if (gleich >= 0) {
                name = roh.substring(0, gleich).trim();
                wert = roh.substring(gleich + 1).trim();
            }
            String signal = signalName(name);
            if (signal == null) {
                fehler.add(new Eingabefehler(zustand, f, "Unbekanntes Signal „" + name + "“. Erlaubt: AdrSrc, IRWrite, ALUSrcA, "
                        + "ALUSrcB, ALUOp, ResultSrc, PCUpdate, Branch, RegWrite, MemWrite."));
                continue;
            }
            String norm = normWert(signal, wert);
            if (norm == null) {
                fehler.add(new Eingabefehler(zustand, f, wertFehler(signal, wert)));
                continue;
            }
            String alt = werte.get(signal);
            if (alt != null && !alt.equals(norm)) {
                fehler.add(new Eingabefehler(zustand, f, signal + " steht mit zwei verschiedenen Werten im Zustand."));
                continue;
            }
            werte.put(signal, norm);
        }
        return new Signale(werte.get("ALUSrcA"), werte.get("ALUSrcB"), werte.get("ALUOp"), werte.get("ResultSrc"),
                werte.get("AdrSrc"), "1".equals(werte.get("IRWrite")), "1".equals(werte.get("PCUpdate")),
                "1".equals(werte.get("Branch")), "1".equals(werte.get("RegWrite")), "1".equals(werte.get("MemWrite")));
    }

    private static String signalName(String name) {
        for (String s : MUX) {
            if (s.equalsIgnoreCase(name)) {
                return s;
            }
        }
        for (String s : SCHREIB) {
            if (s.equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }

    private static int breite(String signal) {
        if (signal.equals("AdrSrc")) {
            return 1;
        }
        for (String s : MUX) {
            if (s.equals(signal)) {
                return 2;
            }
        }
        return 0; // Schreibsignal
    }

    /** Normierter Wert ("00", "1", "0" fuer ein ausgeschaltetes Schreibsignal) oder null bei Fehler. */
    private static String normWert(String signal, String wert) {
        int b = breite(signal);
        if (b == 0) {
            return wert == null || wert.equals("1") ? "1" : wert.equals("0") ? "0" : null;
        }
        if (wert == null || wert.length() != b || !wert.matches("[01]+")) {
            return null;
        }
        return b == 2 && wert.equals("11") ? null : wert;
    }

    private static String wertFehler(String signal, String wert) {
        int b = breite(signal);
        if (b == 0) {
            return signal + " ist ein Schreibsignal: einfach „" + signal + "“ (oder = 1).";
        }
        if (wert == null) {
            return signal + " braucht einen Wert, z. B. „" + signal + (b == 1 ? " = 1“." : " = 01“.");
        }
        if (b == 2 && wert.equals("11")) {
            return signal + " = 11 gibt es im Datenpfad nicht.";
        }
        return signal + " ist " + b + " Bit breit, z. B. „" + signal + (b == 1 ? " = 1“." : " = 01“.");
    }

    // ------------------------------------------------------------------
    // Datenpfad (symbolisch)
    // ------------------------------------------------------------------

    /** Register und bisherige Wirkung. rd/mem: zuletzt geschriebener Wert und Zahl der Schreibzugriffe. */
    record Lage(FsmWert pcReg, FsmWert aluOut, FsmWert data, FsmWert a, FsmWert wd,
                FsmWert rd, int rdSchreiben, FsmWert memAdr, FsmWert memWert, int memSchreiben, boolean rfGeschrieben) {

        String key() {
            return pcReg.key + "|" + aluOut.key + "|" + data.key + "|" + a.key + "|" + wd.key + "|" + (rd == null ? "-" : rd.key)
                    + "|" + rdSchreiben + "|" + (memAdr == null ? "-" : memAdr.key + "<" + memWert.key) + "|" + memSchreiben
                    + "|" + rfGeschrieben;
        }
    }

    /** Nach S0 (PC = PC + 4) und S1 (ALUOut = PC + imm, A = rs1, WriteData = rs2). */
    static Lage nachDecode(Befehl b) {
        FsmWert pc = FsmWert.atom("pc");
        return new Lage(FsmWert.alu("add", pc, FsmWert.atom("4")),
                b.hatImm() ? FsmWert.alu("add", pc, FsmWert.atom("imm")) : FsmWert.UNBEKANNT, FsmWert.UNBEKANNT,
                b.hatRs1() ? FsmWert.atom("rs1") : FsmWert.UNBEKANNT, b.hatRs2() ? FsmWert.atom("rs2") : FsmWert.UNBEKANNT,
                null, 0, null, null, 0, false);
    }

    /** Ergebnis eines Taktes. */
    record Takt(Lage nachher, FsmWert alu, FsmWert result, List<String> wirkungen, List<String> verstoesse,
                List<String> falsch) {
        boolean sauber() {
            return verstoesse.isEmpty() && falsch.isEmpty();
        }
    }

    static String operation(Befehl b, String aluOp) {
        if (aluOp == null) {
            return null;
        }
        return switch (aluOp) {
            case "00" -> "add";
            case "01" -> "sub";
            default -> b.funct();
        };
    }

    static FsmWert srcA(Lage l, String s) {
        return switch (s) {
            case "00" -> l.pcReg();
            case "01" -> FsmWert.atom("pc");
            default -> l.a();
        };
    }

    static FsmWert srcB(Befehl b, Lage l, String s) {
        return switch (s) {
            case "00" -> l.wd();
            case "01" -> b.hatImm() ? FsmWert.atom("imm") : FsmWert.UNBEKANNT;
            default -> FsmWert.atom("4");
        };
    }

    static FsmWert aluWert(Befehl b, Lage l, Signale s) {
        if (s.srcA() == null || s.srcB() == null || s.aluOp() == null) {
            return FsmWert.UNBEKANNT;
        }
        return FsmWert.alu(operation(b, s.aluOp()), srcA(l, s.srcA()), srcB(b, l, s.srcB()));
    }

    static FsmWert resultWert(Lage l, Signale s, FsmWert alu) {
        if (s.resultSrc() == null) {
            return FsmWert.UNBEKANNT;
        }
        return switch (s.resultSrc()) {
            case "00" -> l.aluOut();
            case "01" -> l.data();
            default -> alu;
        };
    }

    private static FsmWert zielPc(Befehl b) {
        return b.ziel().pc() != null ? b.ziel().pc() : FsmWert.alu("add", FsmWert.atom("pc"), FsmWert.atom("4"));
    }

    /** Ein Takt mit den Signalen s, ausgehend von l. */
    static Takt takt(Befehl b, Lage l, Signale s) {
        Ziel z = b.ziel();
        List<String> wirkungen = new ArrayList<>();
        List<String> verstoesse = new ArrayList<>();
        List<String> falsch = new ArrayList<>();
        FsmWert alu = aluWert(b, l, s);
        FsmWert result = resultWert(l, s, alu);
        boolean adrAusAlu = "1".equals(s.adrSrc()) && "10".equals(s.resultSrc());
        FsmWert adr = s.adrSrc() == null ? FsmWert.UNBEKANNT : s.adrSrc().equals("0") ? l.pcReg() : adrAusAlu ? FsmWert.UNBEKANNT : result;

        if (s.irWrite()) {
            verstoesse.add("IRWrite überschreibt das Befehlsregister (und OldPC) mit dem Wort an der Speicheradresse – "
                    + "IRWrite gehört nur in den Fetch-Zustand S0.");
        }
        if (s.regWrite() && "10".equals(s.resultSrc())) {
            verstoesse.add("RegWrite mit ResultSrc = 10: ALUResult darf im selben Takt nicht ins Registerfeld "
                    + "(nur in den PC, wie in Fetch). Dafür wird das Ergebnis erst in ALUOut gespeichert.");
        }
        if (s.regWrite() && !b.hatRd()) {
            verstoesse.add("RegWrite: Im " + b.typ() + "-Typ gibt es kein rd – die Bits 11:7 gehören zum Immediate, "
                    + "geschrieben würde ein beliebiges Register.");
        }
        if (s.memWrite() && adrAusAlu) {
            verstoesse.add("MemWrite mit AdrSrc = 1 und ResultSrc = 10: Die Adresse käme direkt aus der ALU im selben Takt. "
                    + "Die Adresse wird erst in ALUOut gespeichert.");
        } else if (s.memWrite() && "0".equals(s.adrSrc())) {
            verstoesse.add("MemWrite mit AdrSrc = 0: Geschrieben würde an die Adresse im PC-Register (" + l.pcReg().text
                    + ", der nächste Befehl).");
        }

        // Taktflanke
        FsmWert pcNeu = l.pcReg();
        if (s.pcUpdate()) {
            pcNeu = result;
        } else if (s.branch()) {
            pcNeu = FsmWert.wenn(alu, result, l.pcReg());
        }
        FsmWert rd = l.rd();
        int rdSchreiben = l.rdSchreiben();
        if (s.regWrite()) {
            rd = result;
            rdSchreiben++;
        }
        FsmWert memAdr = l.memAdr(), memWert = l.memWert();
        int memSchreiben = l.memSchreiben();
        if (s.memWrite()) {
            memAdr = adr;
            memWert = l.wd();
            memSchreiben++;
        }
        boolean rf = l.rfGeschrieben() || s.regWrite();
        FsmWert data = s.memWrite() ? FsmWert.UNBEKANNT : FsmWert.mem(adr);
        Lage neu = new Lage(pcNeu, alu, data,
                rf || !b.hatRs1() ? FsmWert.UNBEKANNT : FsmWert.atom("rs1"),
                rf || !b.hatRs2() ? FsmWert.UNBEKANNT : FsmWert.atom("rs2"),
                rd, rdSchreiben, memAdr, memWert, memSchreiben, rf);

        // Wirkungen (Registertransfers) zum Anzeigen
        if ("1".equals(s.adrSrc()) && !s.memWrite()) {
            wirkungen.add(adrAusAlu ? "Data ← ? (Adresse käme direkt aus der ALU – zu spät für den Speicher)"
                    : "Data ← " + FsmWert.mem(adr).text);
        }
        if (s.memWrite()) {
            wirkungen.add("Mem[" + adr.text + "] ← " + l.wd().text);
        }
        if (s.regWrite()) {
            wirkungen.add("rd ← " + result.text);
        }
        if (s.pcUpdate()) {
            wirkungen.add("PC ← " + result.text);
        } else if (s.branch()) {
            wirkungen.add(alu.bekannt() && result.bekannt() ? "falls " + FsmWert.bedingung(alu) + ": PC ← " + result.text
                    : "PC ← ? (Branch, aber " + (alu.bekannt() ? "Result" : "die ALU") + " ist unbestimmt)");
        }
        if (s.aluBenutzt()) {
            wirkungen.add("ALUOut ← " + alu.text);
        }
        if (s.irWrite()) {
            wirkungen.add("IR ← " + FsmWert.mem(adr).text);
        }
        if (wirkungen.isEmpty()) {
            wirkungen.add("keine Wirkung");
        }

        // Wirkungen, die nicht zum Befehl passen
        if (s.regWrite() && b.hatRd()) {
            if (z.rd() == null) {
                falsch.add("RegWrite: " + b.id() + " schreibt kein Register, hier passiert aber rd ← " + result.text + ".");
            } else if (!result.gleich(z.rd())) {
                falsch.add("rd erhält " + result.satz() + " statt " + z.rd().text + ".");
            }
        }
        if (s.memWrite() && verstoesse.isEmpty()) {
            if (z.memAdr() == null) {
                falsch.add("MemWrite: " + b.id() + " schreibt nicht in den Speicher, hier passiert aber Mem[" + adr.text + "] ← "
                        + l.wd().text + ".");
            } else if (!adr.gleich(z.memAdr()) || !l.wd().gleich(z.memWert())) {
                falsch.add("Mem[" + adr.text + "] ← " + l.wd().text + " statt Mem[" + z.memAdr().text + "] ← " + z.memWert().text + ".");
            }
        }
        if ((s.pcUpdate() || s.branch()) && !pcNeu.gleich(zielPc(b))) {
            if (z.pc() == null) {
                falsch.add((s.pcUpdate() ? "PCUpdate" : "Branch") + ": " + b.id() + " springt nicht, der PC muss PC + 4 bleiben "
                        + "(schon in Fetch gesetzt). Hier wird er " + pcNeu.satz() + ".");
            } else if (s.branch() && !"wenn".equals(z.pc().op)) {
                falsch.add("Branch setzt den PC nur, wenn Zero = 1 – " + b.id() + " springt aber immer (PCUpdate).");
            } else if (s.pcUpdate() && "wenn".equals(z.pc().op)) {
                falsch.add("PCUpdate setzt den PC immer – " + b.id() + " springt aber nur, " + FsmWert.bedingung(z.pc().args.get(0))
                        + " gilt (Branch).");
            } else {
                falsch.add("Der PC wird " + pcNeu.satz() + " statt " + z.pc().text + ".");
            }
        }
        return new Takt(neu, alu, result, wirkungen, verstoesse, falsch);
    }

    static boolean fertig(Befehl b, Lage l) {
        Ziel z = b.ziel();
        boolean rdOk = z.rd() == null ? l.rdSchreiben() == 0 : l.rdSchreiben() > 0 && z.rd().gleich(l.rd());
        boolean memOk = z.memAdr() == null ? l.memSchreiben() == 0
                : l.memSchreiben() == 1 && z.memAdr().gleich(l.memAdr()) && z.memWert().gleich(l.memWert());
        return rdOk && memOk && l.pcReg().gleich(zielPc(b));
    }

    // ------------------------------------------------------------------
    // Suche: Ist die Wirkung in den restlichen Zustaenden noch erreichbar?
    // ------------------------------------------------------------------

    private static final Map<String, Set<String>> NUETZLICH = new HashMap<>();

    /** Alle Teilwerte der Wirkung: nur solche Werte lohnt es, in der ALU zu berechnen oder zu lesen. */
    private static synchronized Set<String> nuetzlich(Befehl b) {
        return NUETZLICH.computeIfAbsent(b.id(), k -> {
            Set<String> s = new LinkedHashSet<>();
            for (FsmWert w : new FsmWert[]{b.ziel().rd(), b.ziel().pc(), b.ziel().memAdr(), b.ziel().memWert()}) {
                if (w != null) {
                    w.teile(s);
                }
            }
            return s;
        });
    }

    /** Sinnvolle Zustaende (nur benoetigte Signale) von l aus, in fester Reihenfolge. */
    static List<Signale> optionen(Befehl b, Lage l) {
        Ziel z = b.ziel();
        Set<String> nuetzlich = nuetzlich(b);
        List<String[]> alus = new ArrayList<>();
        alus.add(null);
        for (String a : new String[]{"00", "01", "10"}) {
            for (String bb : new String[]{"00", "01", "10"}) {
                for (String op : new String[]{"00", "01", "10"}) {
                    FsmWert v = FsmWert.alu(operation(b, op), srcA(l, a), srcB(b, l, bb));
                    if (v.bekannt() && nuetzlich.contains(v.key)) {
                        alus.add(new String[]{a, bb, op});
                    }
                }
            }
        }
        List<Signale> out = new ArrayList<>();
        for (String[] alu : alus) {
            Signale nurAlu = alu == null ? Signale.LEER
                    : new Signale(alu[0], alu[1], alu[2], null, null, false, false, false, false, false);
            FsmWert v = aluWert(b, l, nurAlu);
            if (alu != null) {
                out.add(nurAlu);
            }
            for (String res : new String[]{"00", "01", "10"}) {
                if (res.equals("10") && alu == null) {
                    continue;
                }
                FsmWert r = res.equals("00") ? l.aluOut() : res.equals("01") ? l.data() : v;
                if (!r.bekannt()) {
                    continue;
                }
                boolean ueberReg = !res.equals("10");
                boolean lesen = ueberReg && nuetzlich.contains(FsmWert.mem(r).key);
                boolean reg = ueberReg && b.hatRd() && z.rd() != null && r.gleich(z.rd()) && !(l.rdSchreiben() > 0 && z.rd().gleich(l.rd()));
                boolean pcu = z.pc() != null && !"wenn".equals(z.pc().op) && r.gleich(z.pc()) && !l.pcReg().gleich(z.pc());
                boolean mem = ueberReg && z.memAdr() != null && l.memSchreiben() == 0 && r.gleich(z.memAdr()) && l.wd().gleich(z.memWert());
                boolean br = alu != null && z.pc() != null && "wenn".equals(z.pc().op) && FsmWert.wenn(v, r, l.pcReg()).gleich(z.pc());
                for (int m = 1; m < 32; m++) {
                    boolean le = (m & 1) != 0, rw = (m & 2) != 0, pu = (m & 4) != 0, mw = (m & 8) != 0, bra = (m & 16) != 0;
                    if ((le && !lesen) || (rw && !reg) || (pu && !pcu) || (mw && !mem) || (bra && !br) || (le && mw)) {
                        continue;
                    }
                    out.add(new Signale(nurAlu.srcA(), nurAlu.srcB(), nurAlu.aluOp(), res, le || mw ? "1" : null,
                            false, pu, bra, rw, mw));
                }
            }
        }
        return out;
    }

    static boolean erreichbar(Befehl b, Lage l, int rest, Map<String, Boolean> memo) {
        if (fertig(b, l)) {
            return true;
        }
        if (rest == 0) {
            return false;
        }
        String key = l.key() + "#" + rest;
        Boolean bekannt = memo.get(key);
        if (bekannt != null) {
            return bekannt;
        }
        boolean ja = false;
        for (Signale o : optionen(b, l)) {
            Takt t = takt(b, l, o);
            if (t.sauber() && erreichbar(b, t.nachher(), rest - 1, memo)) {
                ja = true;
                break;
            }
        }
        memo.put(key, ja);
        return ja;
    }

    /**
     * Eine richtige Belegung der Zustaende (die erste, die die Suche findet), je Zustand die Signale in der
     * Schreibweise der Vorlesung. Fuer Tests und den JS/JVM-Vergleich; die Seite zeigt keine Loesung.
     */
    public static List<List<String>> eineLoesung(Befehl b) {
        List<Signale> weg = new ArrayList<>();
        if (!suchen(b, nachDecode(b), b.zustaende(), weg, new HashMap<>())) {
            throw new IllegalStateException("Keine Loesung fuer " + b.id());
        }
        List<List<String>> out = new ArrayList<>();
        for (Signale s : weg) {
            out.add(schreibweise(s));
        }
        while (out.size() < b.zustaende()) {
            out.add(List.of());
        }
        return out;
    }

    private static boolean suchen(Befehl b, Lage l, int rest, List<Signale> weg, Map<String, Boolean> memo) {
        if (fertig(b, l)) {
            return true;
        }
        if (rest == 0 || !erreichbar(b, l, rest, memo)) {
            return false;
        }
        for (Signale o : optionen(b, l)) {
            Takt t = takt(b, l, o);
            if (t.sauber() && erreichbar(b, t.nachher(), rest - 1, memo)) {
                weg.add(o);
                return suchen(b, t.nachher(), rest - 1, weg, memo);
            }
        }
        return false;
    }

    static List<String> schreibweise(Signale s) {
        List<String> l = new ArrayList<>();
        if (s.srcA() != null) {
            l.add("ALUSrcA = " + s.srcA());
        }
        if (s.srcB() != null) {
            l.add("ALUSrcB = " + s.srcB());
        }
        if (s.aluOp() != null) {
            l.add("ALUOp = " + s.aluOp());
        }
        if (s.resultSrc() != null) {
            l.add("ResultSrc = " + s.resultSrc());
        }
        if (s.adrSrc() != null) {
            l.add("AdrSrc = " + s.adrSrc());
        }
        String[] namen = {"IRWrite", "PCUpdate", "Branch", "RegWrite", "MemWrite"};
        boolean[] an = {s.irWrite(), s.pcUpdate(), s.branch(), s.regWrite(), s.memWrite()};
        for (int i = 0; i < namen.length; i++) {
            if (an[i]) {
                l.add(namen[i]);
            }
        }
        return l;
    }

    /** Kleinste Zahl von Zustaenden nach Decode, 0 = nicht umsetzbar. */
    static int minimaleZustaende(Befehl b) {
        Map<String, Boolean> memo = new HashMap<>();
        for (int n = 1; n <= MAX_ZUSTAENDE; n++) {
            if (erreichbar(b, nachDecode(b), n, memo)) {
                return n;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // Pruefen
    // ------------------------------------------------------------------

    /** Erste fehlerhafte Stelle: Zustand (0 = Z1), Text und Hinweise. */
    public record Fehler(int zustand, String text, List<String> hinweise) {
    }

    /**
     * Ergebnis der Pruefung. Bei Eingabefehlern sind nur diese gesetzt.
     *
     * @param ablauf Wirkungen je Zustand (Registertransfers)
     * @param folge  was am Ende anders ist als die Wirkung des Befehls
     */
    public record Bewertung(List<Eingabefehler> eingabefehler, List<List<String>> ablauf, boolean richtig, Fehler fehler,
                            List<String> folge) {
    }

    public static String zustandName(int i) {
        return "Z" + (i + 1) + " (Takt " + (i + 3) + ")";
    }

    /** Prueft die Zustaende (je Zustand bis zu 5 Felder, Reihenfolge Z1, Z2, ...). */
    public static Bewertung pruefen(Befehl b, List<List<String>> felder) {
        List<Eingabefehler> ef = new ArrayList<>();
        if (felder.size() != b.zustaende()) {
            ef.add(new Eingabefehler(-1, -1, b.id() + " hat hier " + b.zustaende() + " Zustände nach Decode, nicht " + felder.size() + "."));
            return new Bewertung(ef, List.of(), false, null, List.of());
        }
        List<Signale> signale = new ArrayList<>();
        for (int i = 0; i < felder.size(); i++) {
            signale.add(lesen(i, felder.get(i), ef));
        }
        if (!ef.isEmpty()) {
            return new Bewertung(ef, List.of(), false, null, List.of());
        }
        List<Lage> lagen = new ArrayList<>();
        List<Takt> takte = new ArrayList<>();
        Lage l = nachDecode(b);
        for (Signale s : signale) {
            lagen.add(l);
            Takt t = takt(b, l, s);
            takte.add(t);
            l = t.nachher();
        }
        List<List<String>> ablauf = new ArrayList<>();
        boolean sauber = true;
        for (Takt t : takte) {
            ablauf.add(t.wirkungen());
            sauber &= t.sauber();
        }
        if (sauber && fertig(b, l)) {
            return new Bewertung(ef, ablauf, true, null, List.of());
        }

        // erster Zustand, nach dem es nicht mehr stimmen kann
        Map<String, Boolean> memo = new HashMap<>();
        int n = signale.size();
        int k = n - 1;
        for (int i = 0; i < n; i++) {
            if (!takte.get(i).sauber() || !erreichbar(b, takte.get(i).nachher(), n - 1 - i, memo)) {
                k = i;
                break;
            }
        }
        Takt t = takte.get(k);
        String text;
        if (!t.verstoesse().isEmpty()) {
            text = t.verstoesse().get(0);
        } else if (!t.falsch().isEmpty()) {
            text = t.falsch().get(0);
        } else if (k == n - 1) {
            text = "Nach dem letzten Zustand ist die Wirkung von " + b.id() + " nicht vollständig.";
        } else {
            int rest = n - 1 - k;
            text = "Danach lässt sich die Wirkung von " + b.id() + " in " + (rest == 1 ? "dem übrigen Zustand" : "den " + rest + " übrigen Zuständen")
                    + " nicht mehr erreichen.";
        }
        List<String> hinweise = hinweise(b, lagen.get(k), signale.get(k), t, n - 1 - k, k == 0, memo);
        hinweise.remove(text);
        return new Bewertung(ef, ablauf, false, new Fehler(k, "Erster Fehler in " + zustandName(k) + ": " + text, hinweise),
                folge(b, l, sauber));
    }

    /** Vergleich mit dem naechsten passenden Zustand: welche Signale anders sind, und was das bewirkt. */
    private static List<String> hinweise(Befehl b, Lage vorher, Signale s, Takt t, int rest, boolean ersterZustand,
                                         Map<String, Boolean> memo) {
        List<Signale> kandidaten = new ArrayList<>();
        if (fertig(b, vorher)) {
            kandidaten.add(Signale.LEER);
        } else {
            for (Signale o : optionen(b, vorher)) {
                Takt to = takt(b, vorher, o);
                if (to.sauber() && erreichbar(b, to.nachher(), rest, memo)) {
                    kandidaten.add(o);
                }
            }
        }
        List<String> beste = null;
        Signale besterKandidat = null;
        for (Signale c : kandidaten) {
            List<String> d = unterschiede(b, vorher, s, c, t);
            if (beste == null || d.size() < beste.size()) {
                beste = d;
                besterKandidat = c;
            }
        }
        LinkedHashSet<String> h = new LinkedHashSet<>(t.verstoesse());
        h.addAll(t.falsch());
        if (beste != null) {
            h.addAll(beste);
            // was die ALU rechnet, verglichen mit dem, was gebraucht wird
            FsmWert soll = aluWert(b, vorher, besterKandidat);
            if (besterKandidat.aluBenutzt() && s.aluBenutzt() && !t.alu().gleich(soll)) {
                // bekannte Eingaenge der ALU, auch wenn ein Signal fehlt oder ein Register unbestimmt ist
                List<String> ist = new ArrayList<>();
                if (s.srcA() != null) {
                    ist.addAll(srcA(vorher, s.srcA()).atome());
                }
                if (s.srcB() != null) {
                    ist.addAll(srcB(b, vorher, s.srcB()).atome());
                }
                Set<String> fehlt = FsmWert.ohne(soll.atome(), ist);
                Set<String> zuviel = FsmWert.ohne(ist, soll.atome());
                for (String a : fehlt) {
                    h.add(switch (a) {
                        case "imm" -> "Das Immediate (imm) aus dem Befehl wird nicht verwendet.";
                        case "pc" -> "Die Adresse des Befehls (PC) wird nicht verwendet.";
                        case "4" -> "Die Konstante 4 wird nicht verwendet.";
                        default -> a + " wird nicht verwendet.";
                    });
                }
                for (String a : zuviel) {
                    h.add(switch (a) {
                        case "4" -> "Die 4 gehört hier nicht dazu" + ("00".equals(s.srcA())
                                ? " (das PC-Register enthält nach Fetch schon PC + 4, die Adresse des Befehls steht in OldPC)." : ".");
                        case "pc" -> "Der PC gehört hier nicht dazu.";
                        default -> a + " gehört hier nicht dazu.";
                    });
                }
                if (fehlt.isEmpty() && zuviel.isEmpty() && t.alu().bekannt()) {
                    h.add("Die ALU rechnet " + t.alu().text + " – die Operation passt nicht.");
                }
            }
        }
        // warum ein Register unbestimmt ist
        if ("00".equals(s.resultSrc()) && !vorher.aluOut().bekannt()) {
            h.add(ersterZustand ? "Nach Decode steht in ALUOut PC + imm – im R-Typ gibt es kein Immediate, ALUOut ist also unbestimmt."
                    : "ALUOut übernimmt in jedem Takt das neue ALU-Ergebnis. Im Zustand davor rechnet die ALU nichts Bestimmtes, "
                    + "deshalb ist ALUOut hier unbestimmt.");
        }
        if ("01".equals(s.resultSrc()) && !vorher.data().bekannt()) {
            h.add(ersterZustand ? "Data enthält nach Decode nichts Brauchbares – gelesen wird erst in einem Zustand mit AdrSrc = 1."
                    : "Data übernimmt in jedem Takt das Wort an der Speicheradresse. Im Zustand davor wird nichts Bestimmtes gelesen "
                    + "(AdrSrc = 1 fehlt oder die Adresse ist unbestimmt), deshalb ist Data hier unbestimmt.");
        }
        if (vorher.rfGeschrieben() && (("10".equals(s.srcA()) && b.hatRs1()) || ("00".equals(s.srcB()) && b.hatRs2())
                || (s.memWrite() && b.hatRs2()))) {
            h.add("Nach RegWrite sind A und WriteData unbestimmt: rd kann dasselbe Register wie rs1 oder rs2 sein.");
        }
        if ("1".equals(s.adrSrc()) && "10".equals(s.resultSrc())) {
            h.add("Mit AdrSrc = 1 und ResultSrc = 10 käme die Speicheradresse direkt aus der ALU – zu spät für den Speicher "
                    + "im selben Takt. Im Mehrtakt-Prozessor wird die Adresse erst in ALUOut gespeichert.");
        }
        return new ArrayList<>(h);
    }

    private static List<String> unterschiede(Befehl b, Lage l, Signale s, Signale c, Takt t) {
        List<String> d = new ArrayList<>();
        String[][] mux = {
                {"ALUSrcA", s.srcA(), c.srcA()}, {"ALUSrcB", s.srcB(), c.srcB()}, {"ALUOp", s.aluOp(), c.aluOp()},
                {"ResultSrc", s.resultSrc(), c.resultSrc()}, {"AdrSrc", s.adrSrc(), c.adrSrc()}};
        for (String[] m : mux) {
            if (m[2] == null || m[2].equals(m[1])) {
                continue;
            }
            d.add(m[1] == null ? m[0] + " fehlt: " + fehltText(m[0])
                    : m[0] + " = " + m[1] + ": " + bedeutung(b, l, m[0], m[1], t) + ".");
        }
        boolean[][] schreib = {{s.regWrite(), c.regWrite()}, {s.memWrite(), c.memWrite()}, {s.pcUpdate(), c.pcUpdate()},
                {s.branch(), c.branch()}};
        String[] namen = {"RegWrite", "MemWrite", "PCUpdate", "Branch"};
        for (int i = 0; i < namen.length; i++) {
            if (schreib[i][0] == schreib[i][1]) {
                continue;
            }
            d.add(schreib[i][1] ? namen[i] + " fehlt: " + switch (namen[i]) {
                case "RegWrite" -> "In diesem Zustand wird nichts ins Registerfeld geschrieben.";
                case "MemWrite" -> "Der Speicher wird nicht beschrieben.";
                case "PCUpdate" -> "Der PC übernimmt Result nicht.";
                default -> "Der PC wird nie auf das Sprungziel gesetzt.";
            } : namen[i] + " ist hier zu viel (" + zuviel(namen[i], t) + ").");
        }
        return d;
    }

    private static String zuviel(String signal, Takt t) {
        for (String w : t.wirkungen()) {
            if ((signal.equals("RegWrite") && w.startsWith("rd ←")) || (signal.equals("MemWrite") && w.startsWith("Mem["))
                    || ((signal.equals("PCUpdate") || signal.equals("Branch")) && (w.startsWith("PC ←") || w.startsWith("falls")))) {
                return w;
            }
        }
        return "schreibt etwas, das der Befehl nicht braucht";
    }

    private static String fehltText(String signal) {
        return switch (signal) {
            case "ALUSrcA" -> "Eingang A der ALU ist unbestimmt.";
            case "ALUSrcB" -> "Eingang B der ALU ist unbestimmt.";
            case "ALUOp" -> "Die ALU-Operation ist unbestimmt.";
            case "ResultSrc" -> "Result ist unbestimmt.";
            default -> "Die Speicheradresse ist unbestimmt.";
        };
    }

    /** Was ein Multiplexer-Wert im aktuellen Takt auswaehlt, mit dem Wert. */
    private static String bedeutung(Befehl b, Lage l, String signal, String wert, Takt t) {
        return switch (signal) {
            case "ALUSrcA" -> switch (wert) {
                case "00" -> "Eingang A der ALU ist das PC-Register (= " + l.pcReg().text + ")";
                case "01" -> "Eingang A der ALU ist OldPC (= PC, die Adresse des Befehls)";
                default -> b.hatRs1() ? "Eingang A der ALU ist Register A (= " + l.a().satz() + ")"
                        : "Eingang A der ALU ist Register A – im " + b.typ() + "-Typ gibt es kein rs1, die Bits 19:15 gehören zum "
                        + "Immediate, A ist also ein beliebiges Register";
            };
            case "ALUSrcB" -> switch (wert) {
                case "00" -> b.hatRs2() ? "Eingang B der ALU ist WriteData (= " + l.wd().satz() + ")"
                        : "Eingang B der ALU ist WriteData – im " + b.typ() + "-Typ gibt es kein rs2, die Bits 24:20 gehören "
                        + "zum Immediate, WriteData ist also ein beliebiges Register";
                case "01" -> b.hatImm() ? "Eingang B der ALU ist ImmExt (= imm)" : "Eingang B ist ImmExt – im R-Typ gibt es kein Immediate";
                default -> "Eingang B der ALU ist die Konstante 4";
            };
            case "ALUOp" -> switch (wert) {
                case "00" -> "die ALU addiert";
                case "01" -> "die ALU subtrahiert";
                default -> b.funct() == null ? "die Operation kommt aus funct3/funct7 – für " + b.id() + " ist sie nicht festgelegt"
                        : "die Operation kommt aus funct3/funct7 (für " + b.id() + ": " + b.funct().toUpperCase(Locale.ROOT) + ")";
            };
            case "ResultSrc" -> switch (wert) {
                case "00" -> "Result ist ALUOut (= " + l.aluOut().satz() + ")";
                case "01" -> "Result ist Data (= " + l.data().satz() + ")";
                default -> "Result ist ALUResult (= " + t.alu().satz() + ")";
            };
            default -> wert.equals("0") ? "die Speicheradresse ist das PC-Register (= " + l.pcReg().text + ")"
                    : "die Speicheradresse ist Result (= " + t.result().satz() + ")";
        };
    }

    /** Was am Ende anders ist als die Wirkung des Befehls. */
    private static List<String> folge(Befehl b, Lage l, boolean sauber) {
        Ziel z = b.ziel();
        List<String> f = new ArrayList<>();
        if (z.rd() == null && l.rdSchreiben() > 0) {
            f.add("rd wird geschrieben (rd ← " + l.rd().text + "), obwohl " + b.id() + " kein Register schreibt.");
        } else if (z.rd() != null && l.rdSchreiben() == 0) {
            f.add("rd wird nicht geschrieben (gewünscht: rd ← " + z.rd().text + ").");
        } else if (z.rd() != null && !z.rd().gleich(l.rd())) {
            f.add("rd erhält am Ende " + l.rd().satz() + " statt " + z.rd().text + ".");
        }
        if (z.memAdr() == null && l.memSchreiben() > 0) {
            f.add("Der Speicher wird beschrieben (Mem[" + l.memAdr().text + "] ← " + l.memWert().text + "), obwohl " + b.id()
                    + " nicht in den Speicher schreibt.");
        } else if (z.memAdr() != null && l.memSchreiben() == 0) {
            f.add("Der Speicher wird nicht beschrieben (gewünscht: Mem[" + z.memAdr().text + "] ← " + z.memWert().text + ").");
        } else if (z.memAdr() != null && (!z.memAdr().gleich(l.memAdr()) || !z.memWert().gleich(l.memWert()))) {
            f.add("Im Speicher passiert Mem[" + l.memAdr().text + "] ← " + l.memWert().text + " statt Mem[" + z.memAdr().text
                    + "] ← " + z.memWert().text + ".");
        } else if (l.memSchreiben() > 1) {
            f.add("Der Speicher wird " + l.memSchreiben() + "-mal beschrieben.");
        }
        FsmWert pcSoll = zielPc(b);
        if (!pcSoll.gleich(l.pcReg())) {
            f.add("Der PC ist am Ende " + l.pcReg().satz() + " statt " + pcSoll.text + ".");
        }
        if (f.isEmpty()) {
            f.add(sauber ? "Am Ende stimmt die Wirkung." : "Am Ende stimmt die Wirkung zwar, aber unterwegs passiert etwas, "
                    + "das der Befehl nicht darf (siehe oben).");
        }
        return f;
    }
}
