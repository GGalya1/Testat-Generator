package de.ro.testat.sheet;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.control.AssemblerToC;
import de.ro.testat.exercise.control.CToAssembler;
import de.ro.testat.exercise.cpu.MulticycleFsm;
import de.ro.testat.exercise.cpu.NewInstructionFsm;
import de.ro.testat.exercise.cpu.PipelineHazards;
import de.ro.testat.exercise.cpu.SingleCycleTiming;
import de.ro.testat.exercise.encoding.AsmToMachineCode;
import de.ro.testat.exercise.encoding.MachineCodeToAsm;
import de.ro.testat.exercise.functions.ArrayToAssembler;
import de.ro.testat.exercise.functions.CallToAssembler;
import de.ro.testat.exercise.functions.RecursionToAssembler;
import de.ro.testat.exercise.functions.ShiftArithmetic;
import de.ro.testat.exercise.functions.StackTrace;
import de.ro.testat.exercise.memory.AccessTime;
import de.ro.testat.exercise.memory.CacheParameters;
import de.ro.testat.exercise.memory.CacheProgram;
import de.ro.testat.exercise.memory.CacheSimulation;
import de.ro.testat.exercise.memory.VirtualMemory;
import de.ro.testat.exercise.memory.WritePolicy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Registry of all exercise types (for --aufgaben). Add new types here with one line. */
public final class Exercises {

    /** id -&gt; factory that gets the parameter text (after the colon, may be empty). */
    private static final Map<String, Function<String, Exercise>> REGISTRY = new LinkedHashMap<>();
    private static final Map<String, Info> INFO = new LinkedHashMap<>();

    /**
     * Texts for an exercise type (website "Eigene Auswahl" and --liste).
     *
     * @param titel     short name, same as on the Testat card
     * @param inhalt    what is asked (may be empty)
     * @param parameter possible parameters; empty = the type has none
     */
    public record Info(String titel, String inhalt, String parameter) {
    }

    static {
        String formen = "Form, z. B. if, schleife, while,for oder if-else";
        register("asm2bin", new Info("Assembler -> Maschinencode", "", "Befehlsauswahl, z. B. B,J"), AsmToMachineCode::new);
        register("bin2asm", new Info("Maschinencode -> Assembler", "", "Befehlsauswahl, z. B. R,I"), MachineCodeToAsm::new);
        register("c2asm", new Info("C -> RISC-V", "", formen), CToAssembler::new);
        register("asm2c", new Info("RISC-V -> C", "", formen), AssemblerToC::new);
        register("eintakt", new Info("Ein-Takt-Prozessor: Timing", "Takte, kritischer Pfad, Tc, Gesamtzeit", ""),
                arg -> new SingleCycleTiming());
        register("mehrtakt", new Info("Mehrtakt-Steuerwerk erweitern", "Befehl aus der Vorlesung",
                "Befehle oder Klassen, z. B. sw,beq,mul oder R,I"), MulticycleFsm::new);
        register("mehrtakt-neu", new Info("Mehrtakt-Steuerwerk erweitern: neuer Befehl", "Nicht aus der Vorlesung",
                "Befehle, z. B. jalm,lwi, oder zufall"), NewInstructionFsm::new);
        register("rekursion", new Info("Rekursive Funktion in RISC-V", "Aufrufkonvention, Stack",
                "prod, summe, linear, fib, fib_mul, potenz, ggt, ziffern, bits, collatz, binom, bereich, baukasten oder zufall"),
                RecursionToAssembler::new);
        register("aufruf", new Info("Funktionsaufruf", "Blattfunktion und Aufrufer mit Schleife oder Bedingung",
                "summe, zählen, iteration, zwei_aufrufe, bedingt oder zufall"), CallToAssembler::new);
        register("stack", new Info("Stackinhalt", "Stack einer rekursiven Funktion nachvollziehen", ""), arg -> new StackTrace());
        register("array", new Info("Schleife über ein Array", "C -> RISC-V",
                "skalarprodukt, summe_größer, maximum, zählen, umrechnen, umdrehen, präfixsumme, baukasten oder zufall"),
                ArrayToAssembler::new);
        register("shift", new Info("Multiplikation und Division durch Shift", "", ""), arg -> new ShiftArithmetic());
        register("cache-bits", new Info("Cache-Parameter", "Blöcke, Sets, Bitbreiten, Speicherbedarf, Adresszerlegung",
                "vorwärts, rückwärts oder zufall"), CacheParameters::new);
        register("cache-sim", new Info("Zugriffsfolge im Cache", "Set, Tag, Hit/Miss, Miss-Art, Endinhalt, Miss-Rate",
                "direkt, assoziativ, voll oder zufall"), CacheSimulation::new);
        register("cache-prog", new Info("Miss-Rate eines Programms", "RISC-V-Schleife oder C-Schleife über Arrays, zwei Caches",
                "schleife, array oder zufall"), CacheProgram::new);
        register("amat", new Info("Mittlere Zugriffszeit (AMAT)", "L1/L2, nötige Miss-Rate, CPI mit Speicher-Stalls", ""),
                arg -> new AccessTime());
        register("schreiben", new Info("Write-Through und Write-Back", "Hits, Speicherzugriffe, Dirty-Blöcke", ""),
                arg -> new WritePolicy());
        register("vm", new Info("Virtueller Speicher", "Offset/VPN/PPN, Größe der Seitentabelle, Übersetzung mit TLB", ""),
                arg -> new VirtualMemory());
        register("hazards", new Info("Pipeline-Hazards", "RAW, nops, Forwarding/Stalls, Umordnung", ""),
                arg -> new PipelineHazards());
    }

    private Exercises() {
    }

    public static void register(String id, Info info, Function<String, Exercise> factory) {
        REGISTRY.put(id, factory);
        INFO.put(id, info);
    }

    /** All exercise types in fixed order (read-only). */
    public static Set<String> ids() {
        return Collections.unmodifiableSet(REGISTRY.keySet());
    }

    /** id -&gt; texts (read-only). */
    public static Map<String, Info> infos() {
        return Collections.unmodifiableMap(INFO);
    }

    public static Exercise create(String id, String args) {
        Function<String, Exercise> f = REGISTRY.get(id.toLowerCase(Locale.ROOT));
        if (f == null) {
            throw new IllegalArgumentException("Unbekannter Aufgabentyp: " + id + " (verfügbar: " + ids() + ")");
        }
        return f.apply(args == null ? "" : args);
    }

    /** Chain from the command line, separated by spaces: {@code "asm2bin:B,J asm2bin:S bin2asm"}. */
    public static List<Exercise> parseChain(String spec) {
        List<Exercise> out = new ArrayList<>();
        for (String item : spec.trim().split("\\s+")) {
            if (item.isEmpty()) {
                continue;
            }
            int colon = item.indexOf(':');
            String id = colon < 0 ? item : item.substring(0, colon);
            String args = colon < 0 ? "" : item.substring(colon + 1);
            out.add(create(id, args));
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException("Leere Aufgabenkette.");
        }
        return out;
    }
}
