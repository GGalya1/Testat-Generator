package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.cpu.MulticycleFsm.State;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Control signals of one state as entered by students: multiplexers (null = not given, don't care) and
 * write signals (not given = 0).
 */
public record FsmSignale(String srcA, String srcB, String aluOp, String resultSrc, String adrSrc,
                         boolean irWrite, boolean pcUpdate, boolean branch, boolean regWrite, boolean memWrite) {

    /** Input fields per state (S9 and S10 need 5 signals). */
    public static final int FELDER = 5;

    /** Fetch and Decode as in the lecture (fixed). */
    public static final List<String> FETCH = State.S0.signals;
    public static final List<String> DECODE = State.S1.signals;

    static final FsmSignale LEER = new FsmSignale(null, null, null, null, null, false, false, false, false, false);

    /** Input error: state (0 = first after Decode, -1 = all), field (0-4, -1 = none), text. */
    public record Eingabefehler(int zustand, int feld, String text) {
    }

    /** Lecture signals with width in bits (0 = write signal); this order is used in error messages. */
    private enum Signal {
        ADR_SRC("AdrSrc", 1), IR_WRITE("IRWrite", 0), ALU_SRC_A("ALUSrcA", 2), ALU_SRC_B("ALUSrcB", 2),
        ALU_OP("ALUOp", 2), RESULT_SRC("ResultSrc", 2), PC_UPDATE("PCUpdate", 0), BRANCH("Branch", 0),
        REG_WRITE("RegWrite", 0), MEM_WRITE("MemWrite", 0);

        final String name;
        final int breite;

        Signal(String name, int breite) {
            this.name = name;
            this.breite = breite;
        }

        static Signal suchen(String name) {
            for (Signal s : values()) {
                if (s.name.equalsIgnoreCase(name)) {
                    return s;
                }
            }
            return null;
        }

        static String alle() {
            List<String> namen = new ArrayList<>();
            for (Signal s : values()) {
                namen.add(s.name);
            }
            return String.join(", ", namen);
        }
    }

    /** ALU only (sources and operation). */
    static FsmSignale nurAlu(String srcA, String srcB, String aluOp) {
        return new FsmSignale(srcA, srcB, aluOp, null, null, false, false, false, false, false);
    }

    boolean aluBenutzt() {
        return srcA != null || srcB != null || aluOp != null;
    }

    /** Suggestions for the input fields (lecture notation). */
    public static List<String> vorschlaege() {
        return List.of("ALUSrcA = 00", "ALUSrcA = 01", "ALUSrcA = 10", "ALUSrcB = 00", "ALUSrcB = 01", "ALUSrcB = 10",
                "ALUOp = 00", "ALUOp = 01", "ALUOp = 10", "ResultSrc = 00", "ResultSrc = 01", "ResultSrc = 10",
                "AdrSrc = 0", "AdrSrc = 1", "RegWrite", "MemWrite", "PCUpdate", "Branch", "IRWrite");
    }

    /** Signals in lecture notation, e.g. ["ALUSrcA = 10", "ALUSrcB = 01", "RegWrite"]. */
    List<String> schreibweise() {
        List<String> l = new ArrayList<>();
        String[][] mux = {{"ALUSrcA", srcA}, {"ALUSrcB", srcB}, {"ALUOp", aluOp}, {"ResultSrc", resultSrc}, {"AdrSrc", adrSrc}};
        for (String[] m : mux) {
            if (m[1] != null) {
                l.add(m[0] + " = " + m[1]);
            }
        }
        String[] namen = {"IRWrite", "PCUpdate", "Branch", "RegWrite", "MemWrite"};
        boolean[] an = {irWrite, pcUpdate, branch, regWrite, memWrite};
        for (int i = 0; i < namen.length; i++) {
            if (an[i]) {
                l.add(namen[i]);
            }
        }
        return l;
    }

    /** Parses the fields of a state ("ALUSrcA = 10", "RegWrite", ...); errors go to fehler. */
    static FsmSignale lesen(int zustand, List<String> felder, List<Eingabefehler> fehler) {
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
            Signal signal = Signal.suchen(name);
            if (signal == null) {
                fehler.add(new Eingabefehler(zustand, f, "Unbekanntes Signal „" + name + "“. Erlaubt: " + Signal.alle() + "."));
                continue;
            }
            String norm = normWert(signal, wert);
            if (norm == null) {
                fehler.add(new Eingabefehler(zustand, f, wertFehler(signal, wert)));
                continue;
            }
            String alt = werte.get(signal.name);
            if (alt != null && !alt.equals(norm)) {
                fehler.add(new Eingabefehler(zustand, f, signal.name + " steht mit zwei verschiedenen Werten im Zustand."));
                continue;
            }
            werte.put(signal.name, norm);
        }
        return new FsmSignale(werte.get("ALUSrcA"), werte.get("ALUSrcB"), werte.get("ALUOp"), werte.get("ResultSrc"),
                werte.get("AdrSrc"), "1".equals(werte.get("IRWrite")), "1".equals(werte.get("PCUpdate")),
                "1".equals(werte.get("Branch")), "1".equals(werte.get("RegWrite")), "1".equals(werte.get("MemWrite")));
    }

    /** Normalised value ("00", "1", "0" for a disabled write signal) or null on error. */
    private static String normWert(Signal signal, String wert) {
        int b = signal.breite;
        if (b == 0) {
            return wert == null || wert.equals("1") ? "1" : wert.equals("0") ? "0" : null;
        }
        if (wert == null || wert.length() != b || !wert.matches("[01]+")) {
            return null;
        }
        return b == 2 && wert.equals("11") ? null : wert;
    }

    private static String wertFehler(Signal signal, String wert) {
        String s = signal.name;
        int b = signal.breite;
        if (b == 0) {
            return s + " ist ein Schreibsignal: einfach „" + s + "“ (oder = 1).";
        }
        String beispiel = "„" + s + (b == 1 ? " = 1“." : " = 01“.");
        if (wert == null) {
            return s + " braucht einen Wert, z. B. " + beispiel;
        }
        if (b == 2 && wert.equals("11")) {
            return s + " = 11 gibt es im Datenpfad nicht.";
        }
        return s + " ist " + b + " Bit breit, z. B. " + beispiel;
    }
}
