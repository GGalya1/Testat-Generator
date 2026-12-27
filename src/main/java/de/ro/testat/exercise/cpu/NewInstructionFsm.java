package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Selection;
import de.ro.testat.exercise.cpu.Datapath.Goal;
import de.ro.testat.exercise.cpu.Datapath.Step;
import de.ro.testat.exercise.cpu.MulticycleFsm.State;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * "Neuer Befehl im Mehrtakt-Steuerwerk": a (usually invented) instruction from known building blocks is
 * added to the FSM. The solution is computed ({@link Datapath#shortest}), existing states are reused and
 * the result is checked with {@link Datapath#simulate}. New instructions: add to {@link #CATALOG};
 * impossible ones are discarded automatically. Without a parameter most instructions are put together from
 * building blocks ({@link #composed}), so there is no short list of answers to learn by heart.
 */
public final class NewInstructionFsm implements Exercise {

    /** Instruction: syntax, format, opcode (null = free custom opcode) and effect. */
    public record Instr(String mnemonic, String syntax, String format, String opcode, Goal goal) {
    }

    // no U type (auipc): the extend unit of the lecture has no case for it (ImmSrc: I, S, B, J)
    public static final List<Instr> CATALOG = List.of(
            new Instr("jalr", "jalr rd, imm(rs1)", "I-Typ", "1100111", new Goal("pc+4", "rs1+imm", null, null)),
            new Instr("lwr", "lwr rd, rs1, rs2", "R-Typ", null, new Goal("M[rs1+rs2]", null, null, null)),
            new Instr("lwpc", "lwpc rd, imm", "I-Typ (rs1 wird nicht verwendet)", null, new Goal("M[pc+imm]", null, null, null)),
            new Instr("swpc", "swpc rs2, imm", "S-Typ (rs1 wird nicht verwendet)", null, new Goal(null, null, "pc+imm", "rs2")),
            new Instr("lwi", "lwi rd, imm(rs1)", "I-Typ", null, new Goal("M[M[rs1+imm]]", null, null, null)),
            new Instr("swi", "swi rs2, imm(rs1)", "S-Typ", null, new Goal(null, null, "M[rs1+imm]", "rs2")),
            new Instr("jrr", "jrr rs1, rs2", "R-Typ (rd wird nicht verwendet)", null, new Goal(null, "rs1+rs2", null, null)),
            new Instr("jalrr", "jalrr rd, rs1, rs2", "R-Typ", null, new Goal("pc+4", "rs1+rs2", null, null)),
            new Instr("jm", "jm imm(rs1)", "I-Typ (rd wird nicht verwendet)", null, new Goal(null, "M[rs1+imm]", null, null)),
            new Instr("jalm", "jalm rd, imm(rs1)", "I-Typ", null, new Goal("pc+4", "M[rs1+imm]", null, null)),
            new Instr("jmpc", "jmpc imm", "I-Typ (rd und rs1 werden nicht verwendet)", null, new Goal(null, "M[pc+imm]", null, null)));

    /** Name of a composed instruction, as for own instructions in "Automat üben". */
    static final String COMPOSED_NAME = "neu";

    // building blocks; "Automat üben" offers the same ones (FsmCatalog), so every instruction can be practised there
    static final List<String> RD_BLOCKS = List.of("pc+4", "pc+imm", "rs1+imm", "rs1+rs2", "M[rs1+imm]", "M[rs1+rs2]", "M[pc+imm]",
            "M[M[rs1+imm]]");
    static final List<String> PC_BLOCKS = List.of("pc+imm", "rs1+imm", "rs1+rs2", "M[rs1+imm]", "M[pc+imm]");
    static final List<String> MEM_BLOCKS = List.of("rs1+imm", "pc+imm", "M[rs1+imm]");

    /** Effects of lw, sw, add, addi and jal: not new. */
    private static final Set<Goal> LECTURE = Set.of(new Goal("M[rs1+imm]", null, null, null), new Goal(null, null, "rs1+imm", "rs2"),
            new Goal("rs1+rs2", null, null, null), new Goal("rs1+imm", null, null, null), new Goal("pc+4", "pc+imm", null, null));

    /** Opcodes reserved for custom extensions (custom-0 to custom-3). */
    static final List<String> CUSTOM_OPCODES = List.of("0001011", "0101011", "1011011", "1111011");

    static final String LW_OPCODE = "0000011";

    /** What the given FSM already contains. */
    public enum Given {
        FETCH_DECODE("nur Fetch und Decode", State.S0, State.S1),
        WITH_LW("Fetch, Decode und den Zuständen für \\texttt{lw}", State.S0, State.S1, State.S2, State.S3, State.S4);

        final String text;
        final List<State> states;

        Given(String text, State... states) {
            this.text = text;
            this.states = List.of(states);
        }

        /** Successors in the given FSM ("S0" = back to Fetch). */
        String successor(State s) {
            return switch (s) {
                case S2 -> "S3";
                case S3 -> "S4";
                case S4 -> "S0";
                default -> throw new IllegalArgumentException(s.name());
            };
        }
    }

    /** State on the path of the new instruction. existing = reused state of the given FSM. */
    public record Node(String id, String title, List<String> signals, List<String> effects, State existing) {
        boolean isNew() {
            return existing == null;
        }
    }

    /** Computed solution for one instruction and a given FSM. */
    public record Plan(Instr ins, Given given, List<Step> steps, List<Node> nodes) {
        int cycles() {
            return steps.size() + 2;
        }

        long newStates() {
            return nodes.stream().filter(Node::isNew).count();
        }
    }

    /** H&amp;H states whose names are kept for the same signals. */
    private static final Set<State> GENERIC = Set.of(State.S2, State.S3, State.S4, State.S5, State.S7);

    private static final Map<String, Optional<Plan>> CACHE = new HashMap<>();

    private final String auswahl;
    private final List<Instr> pool;

    public NewInstructionFsm() {
        this("zufall");
    }

    /** @param auswahl "zufall" or instructions, e.g. "jalm,lwi,swpc" */
    public NewInstructionFsm(String auswahl) {
        this.auswahl = Selection.normal(auswahl);
        this.pool = Selection.liste(auswahl, CATALOG, Instr::mnemonic, false, "mehrtakt-neu");
    }

    @Override
    public String id() {
        return "mehrtakt-neu";
    }

    @Override
    public String describe() {
        return id() + "(" + auswahl + ")";
    }

    @Override
    public List<String> preamble() {
        return new MulticycleFsm().preamble();
    }

    // --- Planning ---

    public static synchronized Optional<Plan> plan(Instr ins, Given given) {
        return CACHE.computeIfAbsent(ins.mnemonic() + "|" + ins.goal() + "|" + given, k -> compute(ins, given));
    }

    /**
     * Instruction with these effects (null = none). Empty if it is a lecture instruction, no format fits or the
     * effect is ambiguous: only one or two effects, and no reading next to a memory write (old or new value?).
     * At least one operand must be used, so "rd = PC + 4" alone does not count.
     */
    static Optional<Instr> compose(String rd, String pc, String mem) {
        int effects = (rd != null ? 1 : 0) + (pc != null ? 1 : 0) + (mem != null ? 1 : 0);
        String all = rd + " " + pc + " " + mem;
        boolean reads = (rd + " " + pc).contains("M[");
        boolean rs1 = all.contains("rs1");
        boolean rs2 = all.contains("rs2") || mem != null;
        boolean imm = all.contains("imm");
        if (effects < 1 || effects > 2 || !rs1 && !rs2 && !imm || mem != null && reads || rd != null && rs2 && imm) {
            return Optional.empty(); // no lecture format has rd, rs2 and an immediate
        }
        Goal goal = new Goal(rd, pc, mem, mem == null ? null : "rs2");
        if (LECTURE.contains(goal)) {
            return Optional.empty();
        }
        for (Instr known : CATALOG) {
            if (known.goal().equals(goal)) {
                return Optional.of(known);
            }
        }
        String type = rs2 && imm ? "S" : rs2 ? "R" : !rs1 && imm && pc != null ? "J" : "I";
        List<String> unused = new ArrayList<>();
        if (rd == null && !type.equals("S")) {
            unused.add("rd");
        }
        if (!rs1 && !type.equals("J")) {
            unused.add("rs1");
        }
        String target = rd != null ? "rd, " : "";
        String operands = switch (type) {
            case "R" -> target + "rs1, rs2";
            case "S" -> rs1 ? "rs2, imm(rs1)" : "rs2, imm";
            case "I" -> target + (rs1 ? "imm(rs1)" : "imm");
            default -> target + "imm";
        };
        return Optional.of(new Instr(COMPOSED_NAME, COMPOSED_NAME + " " + operands, type + "-Typ" + (unused.isEmpty() ? ""
                : " (" + String.join(" und ", unused) + (unused.size() > 1 ? " werden" : " wird") + " nicht verwendet)"), null, goal));
    }

    /** Random instruction from building blocks that needs 2 or 3 new states and 4 to 6 cycles. */
    static Plan composed(Random rng, Given given) {
        for (int attempt = 0; attempt < 5000; attempt++) {
            Optional<Instr> ins = compose(block(RD_BLOCKS, rng), block(PC_BLOCKS, rng), block(MEM_BLOCKS, rng));
            Optional<Plan> p = ins.isPresent() ? plan(ins.get(), given) : Optional.empty();
            if (p.isPresent() && p.get().newStates() >= 2 && p.get().newStates() <= 3 && p.get().cycles() >= 4 && p.get().cycles() <= 6) {
                return p.get();
            }
        }
        throw new IllegalStateException("Keinen passenden Befehl gefunden");
    }

    /** A block, or null (no effect) in half of the cases. */
    private static String block(List<String> blocks, Random rng) {
        return rng.nextBoolean() ? null : blocks.get(rng.nextInt(blocks.size()));
    }

    private static Optional<Plan> compute(Instr ins, Given given) {
        List<List<Step>> sols = Datapath.shortest(ins.goal(), 6);
        Plan best = null;
        for (List<Step> sol : sols) {
            Plan p = map(ins, given, sol);
            if (best == null || better(p, best)) {
                best = p;
            }
        }
        if (best == null || best.newStates() == 0) {
            return Optional.empty();
        }
        for (long seed = 0; seed < 50; seed++) {
            if (!Datapath.simulate(ins.goal(), best.steps(), seed)) {
                throw new IllegalStateException("Interner Fehler: Steuerfolge für " + ins.mnemonic() + " falsch: " + best.steps());
            }
        }
        return Optional.of(best);
    }

    /** More reuse, then fewer signals, then fixed order (deterministic). */
    private static boolean better(Plan p, Plan q) {
        long rp = p.nodes().size() - p.newStates(), rq = q.nodes().size() - q.newStates();
        if (rp != rq) {
            return rp > rq;
        }
        // states known from the lecture are more familiar to students
        long kp = p.steps().stream().filter(s -> match(s).isPresent()).count();
        long kq = q.steps().stream().filter(s -> match(s).isPresent()).count();
        if (kp != kq) {
            return kp > kq;
        }
        int sp = p.steps().stream().mapToInt(s -> s.signals().size()).sum();
        int sq = q.steps().stream().mapToInt(s -> s.signals().size()).sum();
        if (sp != sq) {
            return sp < sq;
        }
        return p.steps().toString().compareTo(q.steps().toString()) < 0;
    }

    static Optional<State> match(Step st) {
        Set<String> sig = new HashSet<>(st.signals());
        for (State s : State.values()) {
            if (new HashSet<>(s.signals).equals(sig)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /** Assigns states to the cycles: reuses given ones if signals and successors match. */
    static Plan map(Instr ins, Given given, List<Step> steps) {
        int n = steps.size();
        State[] m = new State[n];
        boolean[] reuse = new boolean[n];
        Set<State> used = new HashSet<>();
        for (int i = 0; i < n; i++) {
            m[i] = match(steps.get(i)).orElse(null);
            reuse[i] = m[i] != null && given.states.contains(m[i]) && used.add(m[i]);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < n; i++) {
                if (!reuse[i]) {
                    continue;
                }
                String oldSucc = given.successor(m[i]);
                String newSucc = i + 1 < n ? (reuse[i + 1] ? m[i + 1].name() : "neu") : "S0";
                boolean ok = oldSucc.equals(newSucc) || (!oldSucc.equals("S0") && !newSucc.equals("S0"));
                if (!ok) {
                    reuse[i] = false;
                    changed = true;
                }
            }
        }
        // names for new states
        Set<String> ids = new HashSet<>();
        given.states.forEach(s -> ids.add(s.name()));
        for (int i = 0; i < n; i++) {
            if (reuse[i]) {
                ids.add(m[i].name());
            }
        }
        long customCount = 0;
        String[] id = new String[n];
        String[] title = new String[n];
        for (int i = 0; i < n; i++) {
            if (reuse[i]) {
                id[i] = m[i].name();
                title[i] = m[i].title;
            } else if (m[i] != null && GENERIC.contains(m[i]) && ids.add(m[i].name())) {
                id[i] = m[i].name();
                title[i] = m[i].title;
            }
        }
        long customs = java.util.stream.IntStream.range(0, n).filter(i -> id[i] == null).count();
        int next = 11;
        for (int i = 0; i < n; i++) {
            if (id[i] == null) {
                while (ids.contains("S" + next)) {
                    next++;
                }
                id[i] = "S" + next;
                ids.add(id[i]);
                customCount++;
                title[i] = ins.mnemonic().toUpperCase(Locale.ROOT) + (customs > 1 ? Long.toString(customCount) : "");
            }
        }
        List<Node> nodes = new ArrayList<>();
        Datapath.Sym s = Datapath.afterDecode();
        for (int i = 0; i < n; i++) {
            Step st = steps.get(i);
            nodes.add(new Node(id[i], title[i], st.signals(), Datapath.effects(s, st), reuse[i] ? m[i] : null));
            s = Datapath.apply(s, st);
        }
        return new Plan(ins, given, steps, nodes);
    }

    // --- Exercise ---

    /** One of the instructions given as parameter; the other FSM if none of them needs a new state in this one. */
    private Plan chosen(Random rng, Given given) {
        List<Plan> ok = pool.stream().map(i -> plan(i, given)).flatMap(Optional::stream).toList();
        if (ok.isEmpty()) {
            Given other = given == Given.WITH_LW ? Given.FETCH_DECODE : Given.WITH_LW;
            ok = pool.stream().map(i -> plan(i, other)).flatMap(Optional::stream).toList();
        }
        if (ok.isEmpty()) {
            throw new IllegalStateException("Keiner der Befehle " + auswahl + " braucht einen neuen Zustand");
        }
        return ok.get(rng.nextInt(ok.size()));
    }

    @Override
    public Part generate(Random rng) {
        Given given = rng.nextBoolean() ? Given.WITH_LW : Given.FETCH_DECODE;
        Plan p = auswahl.equalsIgnoreCase("zufall") ? composed(rng, given) : chosen(rng, given);
        Instr ins = p.ins();
        String opcode = ins.opcode() != null ? ins.opcode() : CUSTOM_OPCODES.get(rng.nextInt(CUSTOM_OPCODES.size()));

        StringBuilder a = new StringBuilder();
        a.append("Der Mehrtakt-Prozessor aus der Vorlesung soll um folgenden Befehl erweitert werden:\n");
        a.append("\\begin{center}\\begin{tabular}{ll}\n\\hline\n");
        a.append("Befehl & \\texttt{").append(ins.syntax()).append("}")
                .append(ins.opcode() != null ? " (aus RV32I)" : " (ausgedacht)").append(" \\\\\n");
        a.append("Format & ").append(ins.format()).append(" \\\\\n");
        a.append("Opcode & \\texttt{").append(opcode).append("} \\\\\n");
        a.append("Wirkung & ").append(rtl(ins.goal())).append(" \\\\\n\\hline\n\\end{tabular}\\end{center}\n");
        a.append("{\\small PC ist die Adresse des Befehls, imm der vom Decoder erzeugte Direktwert (ImmExt), "
                + "Mem[$x$] das Speicherwort an Adresse $x$.}\\par\\medskip\n");
        a.append("Der Datenpfad bleibt unverändert. Pro Takt sind höchstens eine ALU-Operation, ein Speicherzugriff "
                + "und ein Schreibzugriff auf das Registerfeld möglich. Ergebnisse von ALU und Speicher stehen erst im "
                + "nächsten Takt (in ALUOut bzw.\\ Data) für das Registerfeld oder als Speicheradresse zur Verfügung. "
                + "Vorhandene Zustände dürfen wiederverwendet werden.\n");
        a.append("\\begin{enumerate}[label=\\alph*)]\n");
        a.append("\\item Ergänzen Sie den Zustandsautomaten so, dass \\texttt{").append(ins.mnemonic())
                .append("} möglichst wenige Takte benötigt (Zustände und Übergänge mit Bedingung).\n");
        a.append("\\item Geben Sie für jeden neuen Zustand die Steuersignale an.\n");
        a.append("\\item Wie viele Takte benötigt \\texttt{").append(ins.mnemonic()).append("}?\n");
        a.append("\\end{enumerate}\n");
        a.append("Gegeben ist das Steuerwerk mit ").append(given.text)
                .append(". Tragen Sie Ihre Ergänzungen direkt ein:\n");
        a.append("\\begin{center}\n").append(diagram(p, opcode, false)).append("\\end{center}\n");

        StringBuilder l = new StringBuilder();
        l.append("\\begin{enumerate}[label=\\alph*)]\n");
        l.append("\\item Mögliche Lösung mit minimaler Taktzahl, neue Teile farbig. Andere Lösungen mit "
                + "gleicher Taktzahl sind ebenfalls richtig (z.\\,B. eigene Zustände statt wiederverwendeter).\n");
        l.append("\\begin{center}\n").append(diagram(p, opcode, true)).append("\\end{center}\n");
        l.append("\\item \\begin{tabular}[t]{p{3.2cm}p{3.6cm}p{6.6cm}}\n\\hline\n"
                + "\\textbf{Zustand} & \\textbf{Steuersignale} & \\textbf{Wirkung} \\\\\n\\hline\n");
        for (Node nd : p.nodes()) {
            l.append(nd.id()).append(" (").append(nd.title()).append(")").append(nd.isNew() ? "" : ",\\newline vorhanden")
                    .append(" & ").append(nd.signals().stream().map(x -> "\\texttt{" + x + "}").collect(Collectors.joining("\\newline ")))
                    .append(" & ").append(String.join("\\newline ", nd.effects())).append(" \\\\\n\\hline\n");
        }
        l.append("\\end{tabular}\\\\[3pt]\n");
        l.append("Nicht genannte Signale sind inaktiv (Write-/Update-Signale = 0), Mux-Auswahlen beliebig.\n");
        l.append("\\item ").append(p.cycles()).append(" Takte (S0, S1, ")
                .append(p.nodes().stream().map(Node::id).collect(Collectors.joining(", "))).append(").\n");
        l.append("\\end{enumerate}\n");

        String frage = "neuer Befehl " + ins.mnemonic() + " (" + effectText(ins.goal()) + ", opcode " + opcode + "), gegeben: "
                + p.given().name();
        String antwort = p.nodes().stream().map(Node::id).collect(Collectors.joining("-")) + ", " + p.cycles() + " Takte";
        return new Part("Neuer Befehl im Mehrtakt-Steuerwerk", a.toString(), l.toString(), frage, antwort);
    }

    /** Effect as plain text for the assignment file, e.g. "rd=4+pc, PC=M[imm+rs1]". */
    static String effectText(Goal g) {
        List<String> parts = new ArrayList<>();
        if (g.rd() != null) {
            parts.add("rd=" + g.rd());
        }
        if (g.memAddr() != null) {
            parts.add("M[" + g.memAddr() + "]=" + g.memVal());
        }
        if (g.pc() != null) {
            parts.add("PC=" + g.pc());
        }
        return String.join(", ", parts);
    }

    /** Effect as register transfer: rd, memory, PC. */
    static String rtl(Goal g) {
        List<String> parts = new ArrayList<>();
        if (g.rd() != null) {
            parts.add("rd $\\leftarrow$ " + Datapath.tex(g.rd()));
        }
        if (g.memAddr() != null) {
            parts.add(Datapath.tex("M[" + g.memAddr() + "]") + " $\\leftarrow$ " + Datapath.tex(g.memVal()));
        }
        if (g.pc() != null) {
            parts.add("PC $\\leftarrow$ " + Datapath.tex(g.pc()));
        } else {
            parts.add("PC $\\leftarrow$ PC + 4");
        }
        return "\\texttt{" + String.join(";\\enspace ", parts) + "}";
    }

    // --- Drawing ---

    private static final double NEW_X = 4.0;

    private static double rowY(int k) {
        return -4.8 - 3.5 * k;
    }

    /** Node in the picture. */
    private record DNode(String id, String title, double x, double y, List<String> signals, boolean isNew) {
    }

    static String diagram(Plan p, String opcode, boolean solution) {
        Map<String, DNode> nodes = new LinkedHashMap<>();
        for (State s : p.given().states) {
            nodes.put(s.name(), new DNode(s.name(), s.title, s.x, s.y, s.signals, false));
        }
        // edges: (from, to) -> instructions using them; final states -> back to S0
        Map<String, LinkedHashSet<String>> base = new LinkedHashMap<>();
        Set<String> baseTerminals = new LinkedHashSet<>();
        base.computeIfAbsent("S0>S1", k -> new LinkedHashSet<>());
        if (p.given() == Given.WITH_LW) {
            base.computeIfAbsent("S1>S2", k -> new LinkedHashSet<>()).add("lw");
            base.computeIfAbsent("S2>S3", k -> new LinkedHashSet<>()).add("lw");
            base.computeIfAbsent("S3>S4", k -> new LinkedHashSet<>()).add("lw");
            baseTerminals.add("S4");
        }
        Map<String, LinkedHashSet<String>> all = new LinkedHashMap<>();
        base.forEach((k, v) -> all.put(k, new LinkedHashSet<>(v)));
        Set<String> terminals = new LinkedHashSet<>(baseTerminals);
        if (solution) {
            String prev = "S1";
            for (int k = 0; k < p.nodes().size(); k++) {
                Node nd = p.nodes().get(k);
                if (nd.isNew()) {
                    nodes.put(nd.id(), new DNode(nd.id(), nd.title(), NEW_X, rowY(k), nd.signals(), true));
                }
                all.computeIfAbsent(prev + ">" + nd.id(), x -> new LinkedHashSet<>()).add(p.ins().mnemonic());
                prev = nd.id();
            }
            terminals.add(prev);
        }
        Map<String, String> opc = Map.of("lw", LW_OPCODE, p.ins().mnemonic(), opcode);
        Map<String, Long> outDegree = all.keySet().stream()
                .collect(Collectors.groupingBy(k -> k.substring(0, k.indexOf('>')), Collectors.counting()));
        Map<String, String> baseLabels = labels(base, Map.of("lw", LW_OPCODE), countOut(base));
        Map<String, String> allLabels = labels(all, opc, outDegree);

        StringBuilder sb = new StringBuilder(MulticycleFsm.TIKZ_OPEN);
        for (DNode d : nodes.values()) {
            sb.append(MulticycleFsm.stateNode(d.id(), d.title(), d.x(), d.y(), d.signals(), d.isNew()));
        }
        sb.append("\\node[font=\\small\\sffamily] (reset) at (-2.2,1.9) {Reset};\n");
        sb.append("\\draw[tr] (reset) -- (S0.north west);\n");
        for (String key : all.keySet()) {
            String from = key.substring(0, key.indexOf('>'));
            String to = key.substring(key.indexOf('>') + 1);
            String label = allLabels.get(key);
            boolean isNew = !base.containsKey(key) || !java.util.Objects.equals(label, baseLabels.get(key));
            sb.append("\\draw[").append(isNew ? "trNeu" : "tr").append("] (").append(from).append(") -- (").append(to).append(")");
            if (label != null) {
                sb.append("\n  node[lbl, ").append(place(key, nodes, base.containsKey(key))).append(isNew ? ", text=fsmNeu" : "").append("] {")
                        .append(label).append("}");
            }
            sb.append(";\n");
        }
        if (!terminals.isEmpty()) {
            double loopY = nodes.values().stream().mapToDouble(DNode::y).min().orElse(0) - 1.9;
            double right = nodes.values().stream().mapToDouble(DNode::x).max().orElse(0) + 2.2;
            double left = terminals.stream().mapToDouble(t -> nodes.get(t).x()).min().orElse(0);
            boolean loopNew = baseTerminals.isEmpty();
            for (String t : terminals) {
                boolean isNew = !baseTerminals.contains(t);
                sb.append(String.format(Locale.ROOT, "\\draw[%s] (%s.south) -- (%.1f,%.1f);\n",
                        isNew ? "fsmNeu, very thick" : "semithick", t, nodes.get(t).x(), loopY));
            }
            sb.append(String.format(Locale.ROOT, "\\draw[%s] (%.1f,%.1f) -- (%.1f,%.1f) -- (%.1f,2.2) -- (0,2.2) -- (S0.north);\n",
                    loopNew ? "trNeu" : "tr", left, loopY, right, loopY, right));
        }
        sb.append("\\end{tikzpicture}\n");
        return sb.toString();
    }

    private static Map<String, Long> countOut(Map<String, LinkedHashSet<String>> edges) {
        return edges.keySet().stream().collect(Collectors.groupingBy(k -> k.substring(0, k.indexOf('>')), Collectors.counting()));
    }

    /** Label: always from S1, otherwise at branches; S2 -&gt; S3 always (as in the lecture). */
    private static Map<String, String> labels(Map<String, LinkedHashSet<String>> edges, Map<String, String> opc,
                                              Map<String, Long> outDegree) {
        Map<String, String> out = new HashMap<>();
        for (var e : edges.entrySet()) {
            String from = e.getKey().substring(0, e.getKey().indexOf('>'));
            if (e.getValue().isEmpty()) {
                continue;
            }
            boolean show = from.equals("S1") || outDegree.getOrDefault(from, 0L) > 1
                    || (e.getKey().equals("S2>S3") && e.getValue().contains("lw"));
            if (!show) {
                continue;
            }
            boolean oneLine = from.equals("S1");
            out.put(e.getKey(), e.getValue().stream()
                    .map(c -> oneLine ? "op = " + opc.get(c) + " (\\texttt{" + c + "})"
                            : "op =\\\\" + opc.get(c) + "\\\\(\\texttt{" + c + "})")
                    .collect(Collectors.joining("\\\\OR\\\\")));
        }
        return out;
    }

    private static String place(String key, Map<String, DNode> nodes, boolean given) {
        if (given && key.equals("S1>S2")) {
            return "pos=0.6, above left=-1pt";
        }
        if (given && key.equals("S2>S3")) {
            return "midway, left";
        }
        DNode f = nodes.get(key.substring(0, key.indexOf('>')));
        DNode t = nodes.get(key.substring(key.indexOf('>') + 1));
        if (Math.abs(f.x() - t.x()) < 0.1) {
            return "midway, right=3pt";
        }
        return "midway, fill=white, inner sep=1pt";
    }

    /** For tests: all instructions that give an exercise with this FSM. */
    static List<Plan> plans(Given g) {
        return CATALOG.stream().map(i -> plan(i, g)).flatMap(Optional::stream)
                .sorted(Comparator.comparing(pl -> pl.ins().mnemonic())).toList();
    }
}
