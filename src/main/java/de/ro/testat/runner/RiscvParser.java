package de.ro.testat.runner;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads RISC-V assembly (RV32I + M, pseudo-instructions, .text/.data) as in RARS, in two passes.
 * Collects all errors with line numbers.
 *
 * <p>Sources: [RARS], [RV-ASM], [Beck97, ch. 2]. See SOURCES.md.
 */
public final class RiscvParser {

    public static final int TEXT_BASE = 0x0040_0000;
    public static final int DATA_BASE = 0x1001_0000;

    enum Op {
        ADD, SUB, AND, OR, XOR, SLL, SRL, SRA, SLT, SLTU,
        MUL, MULH, MULHU, MULHSU, DIV, DIVU, REM, REMU,
        ADDI, ANDI, ORI, XORI, SLTI, SLTIU, SLLI, SRLI, SRAI,
        LUI, AUIPC, LB, LH, LW, LBU, LHU, SB, SH, SW,
        BEQ, BNE, BLT, BGE, BLTU, BGEU, JAL, JALR, ECALL, LI, LA
    }

    /** An executable instruction. imm = immediate; for jumps the target instruction index after resolving. */
    record Instruction(int zeile, String text, Op op, int rd, int rs1, int rs2, int imm, String marke) {
    }

    /**
     * Parse result. adressen: address of each instruction as in RARS (li/la/call/tail may be two real
     * instructions), plus the address right after the last one. start: index of the first executed instruction.
     */
    public record Program(List<Instruction> befehle, Map<Integer, Byte> daten, Map<String, Integer> marken,
                           List<Message> meldungen, List<Integer> adressen, int start) {

        /** Address of the instruction with this index (index = count: end of program). */
        public int adresse(int index) {
            return adressen.get(index);
        }

        /** Instruction index at an address, -1 if no instruction starts there. */
        public int index(int adresse) {
            int i = java.util.Collections.binarySearch(adressen, adresse);
            return i < 0 ? -1 : i;
        }

        public boolean fehlerfrei() {
            return meldungen.stream().noneMatch(m -> m.art() == Message.Kind.FEHLER);
        }

        /** Index of the instruction in this source line, otherwise -1. */
        public int befehlInZeile(int zeile) {
            for (int i = 0; i < befehle.size(); i++) {
                if (befehle.get(i).zeile() == zeile) {
                    return i;
                }
            }
            return -1;
        }
    }

    static final String[] ABI = {"zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2", "s0", "s1",
            "a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7", "s2", "s3", "s4", "s5", "s6", "s7",
            "s8", "s9", "s10", "s11", "t3", "t4", "t5", "t6"};

    private static final Map<String, Integer> REG = new HashMap<>();

    static {
        for (int i = 0; i < 32; i++) {
            REG.put("x" + i, i);
            REG.put(ABI[i], i);
        }
        REG.put("fp", 8);
    }

    private static final Pattern LABEL = Pattern.compile("^\\s*([A-Za-z_.$][\\w.$]*)\\s*:");
    private static final Pattern MEM = Pattern.compile("^(.*)\\((\\w+)\\)$");
    /** Number written as bits (hex or binary) and not as a value. */
    private static final Pattern BITS = Pattern.compile("0[xXbB].*");
    private static final Pattern NUMBER_AFTER_HASH = Pattern.compile("^#\\s*[-+]?\\d.*$");

    private final List<Message> meldungen = new ArrayList<>();
    private final List<Instruction> befehle = new ArrayList<>();
    private final Map<Integer, Byte> daten = new LinkedHashMap<>();
    private final Map<String, Integer> marken = new LinkedHashMap<>();      // name -> address
    private final Map<String, Integer> markenZeile = new HashMap<>();
    private final List<Integer> adressen = new ArrayList<>();
    private int datenAdresse = DATA_BASE;
    private int zeile;
    /** Is the current line cut off at a '#' before a number, e.g. "addi t0, t0, #1"? */
    private boolean zahlNachRaute;

    private RiscvParser() {
    }

    public static Program parse(String quelltext) {
        RiscvParser p = new RiscvParser();
        p.lies(quelltext);
        int start = p.meldungen.stream().anyMatch(m -> m.art() == Message.Kind.FEHLER) ? 0 : p.start();
        p.meldungen.sort(java.util.Comparator.comparingInt(Message::zeile));
        return new Program(List.copyOf(p.befehle), p.daten, p.marken, p.meldungen, List.copyOf(p.adressen), start);
    }

    /**
     * First line as in RARS. If main cannot be reached from there, the first lines are a function written above main
     * (as in the lecture) and the program starts at main.
     */
    private int start() {
        int main = marken.containsKey("main") ? index(marken.get("main")) : -1;
        if (main >= 0 && main < befehle.size()) {
            return reachable()[main] ? 0 : main;
        }
        for (Instruction b : befehle) {
            if (b.op() == Op.JAL && b.rd() == 1 && b.imm() == 0) {
                zeile = befehle.get(0).zeile();
                hinweis("Das Programm beginnt hier in der Funktion " + b.marke() + ", ohne dass sie aufgerufen wurde. "
                        + "Soll es woanders beginnen, dort das Label main: setzen.");
                break;
            }
        }
        return 0;
    }

    /** Instructions that can follow the first one: next line, jump targets, and addresses loaded with la. */
    private boolean[] reachable() {
        boolean[] found = new boolean[befehle.size()];
        ArrayDeque<Integer> open = new ArrayDeque<>();
        open.push(0);
        while (!open.isEmpty()) {
            int i = open.pop();
            if (i < 0 || i >= befehle.size() || found[i]) {
                continue;
            }
            found[i] = true;
            Instruction b = befehle.get(i);
            switch (b.op()) {
                case BEQ, BNE, BLT, BGE, BLTU, BGEU, JAL -> open.push(b.imm());
                case LA -> open.push(index(b.imm()));
                default -> {
                }
            }
            boolean jumpsAway = (b.op() == Op.JAL || b.op() == Op.JALR) && b.rd() == 0;
            if (!jumpsAway) {
                open.push(i + 1);
            }
        }
        return found;
    }

    /** Instruction index at an address, negative if no instruction starts there. */
    private int index(int adresse) {
        return java.util.Collections.binarySearch(adressen, adresse);
    }

    private void lies(String quelltext) {
        String[] zeilen = quelltext.replace("\r", "").split("\n", -1);
        boolean text = true;
        // pass 1: labels (count instructions, create data)
        List<String[]> rest = new ArrayList<>();   // {line number, content}
        int textAdresse = TEXT_BASE;
        for (int i = 0; i < zeilen.length; i++) {
            zeile = i + 1;
            String z = ohneKopierteZeichen(ohneKommentar(zeilen[i]));
            Matcher m;
            while ((m = LABEL.matcher(z)).find()) {
                String name = m.group(1);
                if (marken.containsKey(name)) {
                    fehler("Label '" + name + "' ist doppelt definiert (zuerst in Zeile " + markenZeile.get(name) + ")");
                } else {
                    marken.put(name, text ? textAdresse : datenAdresse);
                    markenZeile.put(name, zeile);
                }
                z = z.substring(m.end());
            }
            z = z.trim();
            if (z.isEmpty()) {
                continue;
            }
            if (z.startsWith(".")) {
                String dir = z.split("\\s+")[0].toLowerCase(Locale.ROOT);
                if (dir.equals(".text")) {
                    text = true;
                    continue;
                }
                if (dir.equals(".data")) {
                    text = false;
                    continue;
                }
                if (!text) {
                    datenDirektive(dir, z.substring(dir.length()).trim());
                } else if (!dir.equals(".globl") && !dir.equals(".global") && !dir.equals(".align")) {
                    hinweis("Direktive " + dir + " im .text-Bereich wird ignoriert");
                }
                continue;
            }
            if (!text) {
                fehler("Befehl im .data-Bereich; vorher .text schreiben");
                continue;
            }
            rest.add(new String[]{Integer.toString(zeile), z});
            adressen.add(textAdresse);
            textAdresse += 4 * groesse(z);
        }
        adressen.add(textAdresse); // end of program
        // pass 2: instructions
        for (String[] r : rest) {
            zeile = Integer.parseInt(r[0]);
            zahlNachRaute = r[1].endsWith(",") && NUMBER_AFTER_HASH.matcher(kommentar(zeilen[zeile - 1])).matches();
            try {
                befehl(r[1]);
            } catch (ParseError f) {
                fehler(f.getMessage());
                befehle.add(new Instruction(zeile, r[1], Op.ADDI, 0, 0, 0, 0, null)); // placeholder so indices match
            }
        }
        // resolve jump targets
        for (int i = 0; i < befehle.size(); i++) {
            Instruction b = befehle.get(i);
            if (b.marke() == null) {
                continue;
            }
            Integer adr = marken.get(b.marke());
            zeile = b.zeile();
            if (adr == null) {
                fehler("Label '" + b.marke() + "' ist nicht definiert");
                continue;
            }
            boolean sprung = b.op() != Op.LA;
            int ziel = sprung ? index(adr) : adr;
            if (sprung && ziel < 0) {
                fehler("'" + b.marke() + "' ist ein Daten-Label und kein Sprungziel");
                continue;
            }
            befehle.set(i, new Instruction(b.zeile(), b.text(), b.op(), b.rd(), b.rs1(), b.rs2(), ziel, b.marke()));
        }
    }

    /**
     * How many real instructions RARS emits for this line: la, call, tail always two; li two if the value
     * does not fit in 12 bits. Addresses depend on this.
     */
    private static int groesse(String z) {
        String[] teile = z.trim().split("[,\\s]+");
        if (teile.length == 0) {
            return 1; // only commas: pass 2 reports the error
        }
        switch (teile[0].toLowerCase(Locale.ROOT)) {
            case "la", "call", "tail":
                return 2;
            case "li":
                if (teile.length != 3) {
                    return 1;
                }
                try {
                    int v = (int) zahl(teile[2], Integer.MIN_VALUE, 0xFFFF_FFFFL);
                    return v >= -2048 && v <= 2047 ? 1 : 2;
                } catch (ParseError f) {
                    return 1; // pass 2 reports the error
                }
            default:
                return 1;
        }
    }

    private static String ohneKommentar(String z) {
        boolean str = false;
        for (int i = 0; i < z.length(); i++) {
            char c = z.charAt(i);
            if (!str && c == '\'' && i + 2 < z.length() && z.charAt(i + 2) == '\'') {
                i += 2; // character constant like '#': not a comment
                continue;
            }
            if (c == '"' && (i == 0 || z.charAt(i - 1) != '\\')) {
                str = !str;
            }
            if (!str && (c == '#' || (c == '/' && i + 1 < z.length() && z.charAt(i + 1) == '/'))) {
                return z.substring(0, i);
            }
        }
        return z;
    }

    /**
     * Replaces characters from PDF/Word outside of strings by the ones that were meant. The first one in a line that is not
     * just a space is an error; the rest of the line is still checked.
     */
    private String ohneKopierteZeichen(String z) {
        StringBuilder sb = new StringBuilder();
        char anfang = 0; // quote that opened the current string, 0 = outside
        boolean gemeldet = false;
        for (int i = 0; i < z.length(); i++) {
            char c = z.charAt(i);
            char gemeint = PastedCharacters.meant(c);
            if (anfang != 0 && (gemeint != '"' || anfang == '"')) {
                gemeint = c; // part of the text
            }
            if (gemeint != c && !gemeldet) {
                meldungen.add(Message.fehler(zeile, i + 1, PastedCharacters.explain(c)));
                gemeldet = true;
            }
            if (gemeint == '"' && (i == 0 || z.charAt(i - 1) != '\\')) {
                anfang = anfang == 0 ? c : 0;
            }
            sb.append(anfang == 0 && PastedCharacters.isSpace(c) ? ' ' : gemeint);
        }
        return sb.toString();
    }

    private static String kommentar(String z) {
        return z.substring(ohneKommentar(z).length()).trim();
    }

    // --- .data ---

    private void datenDirektive(String dir, String arg) {
        try {
            switch (dir) {
                case ".word" -> {
                    ausrichtenMitMarken(4);
                    for (String w : liste(arg)) {
                        schreibe(datenAdresse, (int) zahl(w, Integer.MIN_VALUE, 0xFFFF_FFFFL), 4);
                        datenAdresse += 4;
                    }
                }
                case ".half" -> {
                    ausrichtenMitMarken(2);
                    for (String w : liste(arg)) {
                        schreibe(datenAdresse, (int) zahl(w, -32768, 65535), 2);
                        datenAdresse += 2;
                    }
                }
                case ".byte" -> {
                    for (String w : liste(arg)) {
                        schreibe(datenAdresse, (int) zahl(w, -128, 255), 1);
                        datenAdresse += 1;
                    }
                }
                case ".space", ".zero" -> datenAdresse += (int) zahl(arg, 0, 1 << 20);
                case ".align" -> ausrichten(1 << (int) zahl(arg, 0, 12));
                case ".asciz", ".string", ".ascii" -> {
                    String s = zeichenkette(arg);
                    for (char c : s.toCharArray()) {
                        schreibe(datenAdresse++, c, 1);
                    }
                    if (!dir.equals(".ascii")) {
                        schreibe(datenAdresse++, 0, 1);
                    }
                }
                case ".globl", ".global", ".eqv" -> {
                }
                default -> hinweis("Direktive " + dir + " wird nicht unterstützt und ignoriert");
            }
        } catch (ParseError f) {
            fehler(f.getMessage());
        }
    }

    private void ausrichten(int n) {
        while (datenAdresse % n != 0) {
            datenAdresse++;
        }
    }

    /** Automatic alignment for .word/.half as in RARS: labels pointing to the old address move with the data. */
    private void ausrichtenMitMarken(int n) {
        int alt = datenAdresse;
        ausrichten(n);
        if (datenAdresse != alt) {
            for (String name : new ArrayList<>(marken.keySet())) {
                if (marken.get(name) == alt) {
                    marken.put(name, datenAdresse);
                }
            }
        }
    }

    private void schreibe(int adr, int wert, int bytes) {
        for (int i = 0; i < bytes; i++) {
            daten.put(adr + i, (byte) (wert >>> (8 * i)));
        }
    }

    private static List<String> liste(String arg) {
        List<String> out = new ArrayList<>();
        for (String s : arg.split(",")) {
            if (!s.isBlank()) {
                out.add(s.trim());
            }
        }
        if (out.isEmpty()) {
            throw new ParseError("Werte fehlen");
        }
        return out;
    }

    static String zeichenkette(String arg) {
        String a = arg.trim();
        if (a.length() < 2 || !a.startsWith("\"") || !a.endsWith("\"")) {
            throw new ParseError("Zeichenkette in \"...\" erwartet");
        }
        // character by character: chained replace() turned "a\\n" into a line break
        String innen = a.substring(1, a.length() - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < innen.length(); i++) {
            char c = innen.charAt(i);
            if (c != '\\' || i + 1 == innen.length()) {
                sb.append(c);
                continue;
            }
            char e = innen.charAt(++i);
            sb.append(switch (e) {
                case 'n' -> '\n';
                case 't' -> '\t';
                case 'r' -> '\r';
                case '0' -> '\0';
                default -> e; // \" \\ \'
            });
        }
        return sb.toString();
    }

    // --- Instructions ---

    /** Internal error with message text. */
    static final class ParseError extends RuntimeException {
        ParseError(String text) {
            super(text);
        }
    }

    private void befehl(String z) {
        String norm = z.replaceAll("\\s*\\(\\s*", "(").replaceAll("\\s*\\)", ")");
        String[] teile = norm.trim().split("[,\\s]+");
        if (teile.length == 0 || teile[0].isEmpty()) {
            // e.g. a line of only commas: split returns no part
            throw new ParseError("Befehl erwartet, gefunden '" + z.trim() + "'");
        }
        fremdeZeichen(z);
        String mn = teile[0].toLowerCase(Locale.ROOT);
        String[] a = new String[teile.length - 1];
        System.arraycopy(teile, 1, a, 0, a.length);
        String t = z.trim().replaceAll("\\s+", " ");
        switch (mn) {
            // R type
            case "add", "sub", "and", "or", "xor", "sll", "srl", "sra", "slt", "sltu",
                 "mul", "mulh", "mulhu", "mulhsu", "div", "divu", "rem", "remu" -> {
                anzahl(mn, a, 3, "rd, rs1, rs2");
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), reg(a[0]), reg(a[1]), reg(a[2]), 0, null);
            }
            // I type
            case "addi", "andi", "ori", "xori", "slti", "sltiu" -> {
                anzahl(mn, a, 3, "rd, rs1, imm");
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), reg(a[0]), reg(a[1]), 0, imm12(a[2]), null);
            }
            case "slli", "srli", "srai" -> {
                anzahl(mn, a, 3, "rd, rs1, shamt");
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), reg(a[0]), reg(a[1]), 0, (int) zahl(a[2], 0, 31), null);
            }
            case "lui", "auipc" -> {
                anzahl(mn, a, 2, "rd, imm (0..0xFFFFF)");
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), reg(a[0]), 0, 0, (int) zahl(a[1], 0, 0xFFFFF), null);
            }
            case "lb", "lh", "lw", "lbu", "lhu" -> {
                speicherSchreibweise(mn, z, a);
                anzahl(mn, a, 2, "rd, offset(rs1)");
                int[] m = speicher(a[1]);
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), reg(a[0]), m[1], 0, m[0], null);
            }
            case "sb", "sh", "sw" -> {
                speicherSchreibweise(mn, z, a);
                anzahl(mn, a, 2, "rs2, offset(rs1)");
                int[] m = speicher(a[1]);
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), 0, m[1], reg(a[0]), m[0], null);
            }
            // branches
            case "beq", "bne", "blt", "bge", "bltu", "bgeu" -> {
                anzahl(mn, a, 3, "rs1, rs2, Label");
                add(t, Op.valueOf(mn.toUpperCase(Locale.ROOT)), 0, reg(a[0]), reg(a[1]), 0, marke(a[2]));
            }
            case "bgt", "ble", "bgtu", "bleu" -> { // swapped operands
                anzahl(mn, a, 3, "rs1, rs2, Label");
                Op op = switch (mn) {
                    case "bgt" -> Op.BLT;
                    case "ble" -> Op.BGE;
                    case "bgtu" -> Op.BLTU;
                    default -> Op.BGEU;
                };
                add(t, op, 0, reg(a[1]), reg(a[0]), 0, marke(a[2]));
            }
            case "beqz", "bnez", "bltz", "bgez" -> {
                anzahl(mn, a, 2, "rs, Label");
                Op op = switch (mn) {
                    case "beqz" -> Op.BEQ;
                    case "bnez" -> Op.BNE;
                    case "bltz" -> Op.BLT;
                    default -> Op.BGE;
                };
                add(t, op, 0, reg(a[0]), 0, 0, marke(a[1]));
            }
            case "bgtz", "blez" -> {
                anzahl(mn, a, 2, "rs, Label");
                add(t, mn.equals("bgtz") ? Op.BLT : Op.BGE, 0, 0, reg(a[0]), 0, marke(a[1]));
            }
            // jumps
            case "jal" -> {
                if (a.length == 1) {
                    add(t, Op.JAL, 1, 0, 0, 0, marke(a[0]));
                } else {
                    anzahl(mn, a, 2, "rd, Label");
                    add(t, Op.JAL, reg(a[0]), 0, 0, 0, marke(a[1]));
                }
            }
            case "j" -> {
                anzahl(mn, a, 1, "Label");
                add(t, Op.JAL, 0, 0, 0, 0, marke(a[0]));
            }
            case "call" -> {
                anzahl(mn, a, 1, "Label");
                add(t, Op.JAL, 1, 0, 0, 0, marke(a[0]));
            }
            case "tail" -> {
                anzahl(mn, a, 1, "Label");
                add(t, Op.JAL, 0, 0, 0, 0, marke(a[0]));
            }
            case "jalr" -> {
                if (a.length == 1) {
                    add(t, Op.JALR, 1, reg(a[0]), 0, 0, null);
                } else if (a.length == 2) {
                    int[] m = speicher(a[1]);
                    add(t, Op.JALR, reg(a[0]), m[1], 0, m[0], null);
                } else {
                    anzahl(mn, a, 3, "rd, rs1, imm");
                    add(t, Op.JALR, reg(a[0]), reg(a[1]), 0, imm12(a[2]), null);
                }
            }
            case "jr" -> {
                anzahl(mn, a, 1, "rs");
                add(t, Op.JALR, 0, reg(a[0]), 0, 0, null);
            }
            case "ret" -> {
                anzahl(mn, a, 0, "");
                add(t, Op.JALR, 0, 1, 0, 0, null);
            }
            // more pseudo-instructions
            case "li" -> {
                anzahl(mn, a, 2, "rd, Wert");
                add(t, Op.LI, reg(a[0]), 0, 0, (int) zahl(a[1], Integer.MIN_VALUE, 0xFFFF_FFFFL), null);
            }
            case "la" -> {
                anzahl(mn, a, 2, "rd, Label");
                add(t, Op.LA, reg(a[0]), 0, 0, 0, marke(a[1]));
            }
            case "mv" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.ADDI, reg(a[0]), reg(a[1]), 0, 0, null);
            }
            case "not" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.XORI, reg(a[0]), reg(a[1]), 0, -1, null);
            }
            case "neg" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.SUB, reg(a[0]), 0, reg(a[1]), 0, null);
            }
            case "seqz" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.SLTIU, reg(a[0]), reg(a[1]), 0, 1, null);
            }
            case "snez" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.SLTU, reg(a[0]), 0, reg(a[1]), 0, null);
            }
            case "sltz" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.SLT, reg(a[0]), reg(a[1]), 0, 0, null);
            }
            case "sgtz" -> {
                anzahl(mn, a, 2, "rd, rs");
                add(t, Op.SLT, reg(a[0]), 0, reg(a[1]), 0, null);
            }
            case "nop" -> {
                anzahl(mn, a, 0, "");
                add(t, Op.ADDI, 0, 0, 0, 0, null);
            }
            case "ecall" -> {
                anzahl(mn, a, 0, "");
                add(t, Op.ECALL, 0, 0, 0, 0, null);
            }
            default -> throw new ParseError("Unbekannter Befehl '" + teile[0] + "'"
                    + mitGrund(AssemblerHints.instruction(mn, a.length == 0 ? null : a[0])));
        }
    }

    private static String mitGrund(String grund) {
        return grund == null ? "" : " - " + grund;
    }

    /** The line without character constants like ';' or '['. */
    private static String ohneZeichenkonstanten(String z) {
        return z.replaceAll("'.'", "");
    }

    /** ';' or '@' in an instruction. */
    private static void fremdeZeichen(String z) {
        for (char c : ohneZeichenkonstanten(z).toCharArray()) {
            String text = AssemblerHints.character(c);
            if (text != null) {
                throw new ParseError(text);
            }
        }
    }

    /** Load or store with [ ] or with the memory operand first. */
    private static void speicherSchreibweise(String mn, String z, String[] a) {
        if (ohneZeichenkonstanten(z).indexOf('[') >= 0) {
            throw new ParseError(AssemblerHints.squareBrackets());
        }
        if (a.length == 2 && MEM.matcher(a[0]).matches() && REG.containsKey(a[1].toLowerCase(Locale.ROOT))) {
            throw new ParseError(AssemblerHints.swappedOperands(mn, a[1], a[0]));
        }
    }

    private void add(String text, Op op, int rd, int rs1, int rs2, int imm, String marke) {
        befehle.add(new Instruction(zeile, text, op, rd, rs1, rs2, imm, marke));
    }

    private void anzahl(String mn, String[] a, int n, String form) {
        if (a.length != n) {
            throw new ParseError("'" + mn + "' erwartet " + n + " Operand" + (n == 1 ? "" : "en")
                    + (form.isEmpty() ? "" : " (" + form + ")") + ", gefunden: " + a.length
                    + (zahlNachRaute ? " - " + AssemblerHints.numberAfterHash() : ""));
        }
    }

    /** Register number for "t0", "x5", "fp" ...; IllegalArgumentException for unknown names. */
    public static int register(String name) {
        Integer r = REG.get(name.toLowerCase(Locale.ROOT));
        if (r == null) {
            throw new IllegalArgumentException("Unbekanntes Register: " + name);
        }
        return r;
    }

    static int reg(String s) {
        Integer r = REG.get(s.toLowerCase(Locale.ROOT));
        if (r == null) {
            if (s.matches("-?\\d+|0[xX][0-9a-fA-F]+")) {
                throw new ParseError("Register erwartet, gefunden Zahl '" + s + "' (für Konstanten: addi oder li)");
            }
            if (s.contains("(")) {
                throw new ParseError("Register erwartet, gefunden Speicheroperand '" + s + "'");
            }
            throw new ParseError("Unbekanntes Register '" + s + "'" + mitGrund(AssemblerHints.register(s)));
        }
        return r;
    }

    /**
     * 12-bit immediate, sign-extended by the instruction. Like other assemblers: 0xFFFFF987 is the same as -1657,
     * and 0x987 is an error, because the instruction would not use this value but -1657.
     */
    private static int imm12(String s) {
        long v = lesen(s);
        if (v >= 0xFFFF_F800L && v <= 0xFFFF_FFFFL) {
            return (int) v;
        }
        if (v >= 0x800 && v <= 0xFFF && BITS.matcher(s.trim()).matches()) {
            throw new ParseError(AssemblerHints.signBit(s.trim(), (int) v));
        }
        return (int) bereich(s, v, -2048, 2047);
    }

    private static String marke(String s) {
        if (s.matches("-?\\d+|0[xX][0-9a-fA-F]+")) {
            throw new ParseError("Sprungziel bitte als Label angeben, nicht als Zahl '" + s + "'");
        }
        if (!s.matches("[A-Za-z_.$][\\w.$]*")) {
            throw new ParseError("Ungültiges Label '" + s + "'");
        }
        return s;
    }

    /** "8(sp)" or "(sp)" -&gt; {offset, register}. */
    private static int[] speicher(String s) {
        Matcher m = MEM.matcher(s);
        if (!m.matches()) {
            throw new ParseError("Speicheroperand der Form offset(register) erwartet, z. B. 0("
                    + (REG.containsKey(s.toLowerCase(Locale.ROOT)) ? s : "t1") + ")"
                    + (s.matches("[A-Za-z_.$][\\w.$]*") && !REG.containsKey(s) ? "; für Labels zuerst la verwenden" : ""));
        }
        if (REG.containsKey(m.group(1).toLowerCase(Locale.ROOT))) {
            throw new ParseError(AssemblerHints.registerAsOffset(m.group(1), m.group(2)));
        }
        int off = m.group(1).isBlank() ? 0 : imm12(m.group(1));
        return new int[]{off, reg(m.group(2))};
    }

    /** Number in decimal, 0x.., 0b.. or 'c', with range check. */
    static long zahl(String s, long min, long max) {
        return bereich(s, lesen(s), min, max);
    }

    private static long lesen(String s) {
        String t = s.trim();
        long v;
        try {
            if (t.length() == 3 && t.startsWith("'") && t.endsWith("'")) {
                v = t.charAt(1);
            } else {
                boolean neg = t.startsWith("-");
                String u = neg || t.startsWith("+") ? t.substring(1) : t;
                if (u.startsWith("0x") || u.startsWith("0X")) {
                    v = Long.parseLong(u.substring(2), 16);
                } else if (u.startsWith("0b") || u.startsWith("0B")) {
                    v = Long.parseLong(u.substring(2), 2);
                } else {
                    v = Long.parseLong(u);
                }
                v = neg ? -v : v;
            }
        } catch (NumberFormatException e) {
            throw new ParseError("Zahl erwartet, gefunden '" + s + "'"
                    + (REG.containsKey(t.toLowerCase(Locale.ROOT)) ? " (Register an dieser Stelle nicht erlaubt)" : ""));
        }
        return v;
    }

    private static long bereich(String s, long v, long min, long max) {
        if (v < min || v > max) {
            throw new ParseError("Wert " + s.trim() + " liegt außerhalb des erlaubten Bereichs " + min + " .. " + max
                    + (max == 2047 ? " (12-Bit-Immediate; größere Werte mit li laden)" : ""));
        }
        return v;
    }

    private void fehler(String text) {
        meldungen.add(Message.fehler(zeile, text));
    }

    private void hinweis(String text) {
        meldungen.add(Message.hinweis(zeile, text));
    }
}
