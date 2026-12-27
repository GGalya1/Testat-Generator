package de.ro.testat.exercise.cpu;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.cpu.PipelineHazards.Instr;
import de.ro.testat.exercise.cpu.PipelineHazards.Op;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CpuTest {

    // --- single cycle

    @Test
    void singleCycleTimesAndCriticalPath() {
        SingleCycleTiming ex = new SingleCycleTiming();
        Set<String> critical = new HashSet<>();
        for (long seed = 0; seed < 500; seed++) {
            Exercise.Part a = ex.generate(new Random(seed * 0x9E3779B97F4A7C15L));
            assertEquals(a, ex.generate(new Random(seed * 0x9E3779B97F4A7C15L)), "deterministisch");
            // with lw in the processor it is always the slowest instruction
            assertEquals(!a.frage().contains(" | nur "), a.antwort().contains("(lw)"), a.frage() + " " + a.antwort());
            critical.add(a.antwort().substring(a.antwort().indexOf('('), a.antwort().indexOf(')') + 1));
            // total time = cycles * Tc
            String s = a.antwort();
            int n = Integer.parseInt(s.substring(0, s.indexOf(' ')));
            int tc = Integer.parseInt(s.substring(s.indexOf("Tc=") + 3, s.indexOf("ps")));
            int total = Integer.parseInt(s.substring(s.indexOf("Gesamt=") + 7, s.lastIndexOf("ps")));
            assertEquals(n * tc, total);
            assertTrue(n >= 3 && n <= 5);
        }
        assertTrue(critical.containsAll(Set.of("(lw)", "(beq)", "(r)", "(i)")), critical.toString());
    }

    @Test
    void singleCyclePathSums() {
        // delays of the lecture example, which gives Tc = 750 ps for lw
        Map<SingleCycleTiming.Comp, Integer> d = new EnumMap<>(Map.of(
                SingleCycleTiming.Comp.PCQ, 40, SingleCycleTiming.Comp.SETUP, 50, SingleCycleTiming.Comp.MUX, 30,
                SingleCycleTiming.Comp.ANDOR, 20, SingleCycleTiming.Comp.ALU, 120, SingleCycleTiming.Comp.MEM, 200,
                SingleCycleTiming.Comp.RF, 100, SingleCycleTiming.Comp.RFSETUP, 60));
        assertEquals(750, SingleCycleTiming.Kind.LW.delay(d));
        assertEquals(40 + 200 + 100 + 30 + 120 + 30 + 60, SingleCycleTiming.Kind.R.delay(d));
        assertEquals(40 + 200 + 100 + 120 + 30 + 60, SingleCycleTiming.Kind.I.delay(d));
        assertEquals(40 + 200 + 100 + 120 + 50, SingleCycleTiming.Kind.SW.delay(d));
        assertEquals(40 + 200 + 100 + 30 + 120 + 20 + 30 + 50, SingleCycleTiming.Kind.BEQ.delay(d));
    }

    // --- multicycle

    @Test
    void multicycleCycleCountsAsInLecture() {
        Map<MulticycleFsm.Kind, Integer> expected = Map.of(
                MulticycleFsm.Kind.LW, 5, MulticycleFsm.Kind.SW, 4, MulticycleFsm.Kind.R, 4,
                MulticycleFsm.Kind.I, 4, MulticycleFsm.Kind.JAL, 4, MulticycleFsm.Kind.BEQ, 3);
        for (MulticycleFsm.Kind k : MulticycleFsm.Kind.values()) {
            assertEquals(expected.get(k), k.path.size(), k.name());
            assertEquals(MulticycleFsm.State.S0, k.path.get(0));
            assertEquals(MulticycleFsm.State.S1, k.path.get(1));
        }
        // every FSM signal has an explanation
        for (MulticycleFsm.State s : MulticycleFsm.State.values()) {
            for (String sig : s.signals) {
                assertTrue(MulticycleFsm.MEANING.containsKey(sig), sig);
            }
        }
    }

    @Test
    void multicycleCoversAllTargetsAndSelection() {
        MulticycleFsm ex = new MulticycleFsm();
        Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < 600; seed++) {
            Exercise.Part a = ex.generate(new Random(seed));
            assertEquals(a, ex.generate(new Random(seed)));
            seen.add(a.frage().substring(a.frage().lastIndexOf(' ') + 1));
            assertTrue(a.loesung().contains("[trNeu]"), "neue Teile markiert");
            assertTrue(!a.aufgabe().contains("[trNeu]") && !a.aufgabe().contains("[state,neu]"),
                    "Aufgabe verrät nichts");
        }
        assertEquals(MulticycleFsm.TARGETS.size(), seen.size(), "alle Befehle kommen vor: " + seen);
        assertEquals(5, MulticycleFsm.resolve("R").size());
        assertEquals(2, MulticycleFsm.resolve("sw,beq").size());
    }

    // --- pipeline

    /** Independent cycle simulation of the pipeline with hazard unit (Harris &amp; Harris). */
    static int simulateWithForwarding(List<Instr> p) {
        Integer[] st = new Integer[5]; // Fetch, Decode, Execute, Memory, Writeback: instruction index
        int next = 0, cycle = 0, done = 0;
        while (done < p.size()) {
            cycle++;
            // stall decision based on the current state (before the cycle)
            boolean stall = st[1] != null && st[2] != null && p.get(st[2]).op() == Op.LOAD
                    && p.get(st[1]).reads(p.get(st[2]).rd());
            Integer[] n = new Integer[5];
            n[4] = st[3];
            n[3] = st[2];
            if (stall) {
                n[2] = null;
                n[1] = st[1];
                n[0] = st[0];
            } else {
                n[2] = st[1];
                n[1] = st[0];
                n[0] = next < p.size() ? next++ : null;
            }
            st = n;
            if (st[4] != null) {
                done++;
            }
        }
        return cycle;
    }

    /** Without forwarding: each reader must be in Decode when its producer is in Writeback or done. */
    static boolean correctWithoutForwarding(List<Instr> withNops) {
        Map<String, Integer> wbCycle = new HashMap<>();
        for (int k = 0; k < withNops.size(); k++) {
            Instr ins = withNops.get(k);
            int id = k + 2;
            for (String r : ins.srcs()) {
                Integer wb = wbCycle.get(r);
                if (wb != null && wb > id) {
                    return false;
                }
            }
            if (ins.rd() != null) {
                wbCycle.put(ins.rd(), k + 5);
            }
        }
        return true;
    }

    static List<Instr> insertNops(List<Instr> p, int[] nops) {
        List<Instr> out = new ArrayList<>();
        Instr nop = new Instr("nop", Op.ALU, null, List.of());
        for (int j = 0; j < p.size(); j++) {
            for (int k = 0; k < nops[j]; k++) {
                out.add(nop);
            }
            out.add(p.get(j));
        }
        return out;
    }

    /** Runs the program (values); memory as map address -&gt; value. */
    static Map<String, Integer> execute(List<Instr> p, long seed) {
        Random r = new Random(seed);
        Map<String, Integer> reg = new HashMap<>();
        for (String x : new String[]{"t0", "t1", "t2", "t3", "s0", "s1", "a0", "a1"}) {
            reg.put(x, r.nextInt(16) * 4);
        }
        Map<Integer, Integer> mem = new HashMap<>();
        for (Instr ins : p) {
            String[] t = ins.text().replace(",", " ").replace("(", " ").replace(")", " ").trim().split("\\s+");
            switch (t[0]) {
                case "lw" -> reg.put(t[1], mem.getOrDefault(reg.get(t[3]) + Integer.parseInt(t[2]), reg.get(t[3]) * 7 + 3));
                case "sw" -> mem.put(reg.get(t[3]) + Integer.parseInt(t[2]), reg.get(t[1]));
                case "add" -> reg.put(t[1], reg.get(t[2]) + reg.get(t[3]));
                case "sub" -> reg.put(t[1], reg.get(t[2]) - reg.get(t[3]));
                case "and" -> reg.put(t[1], reg.get(t[2]) & reg.get(t[3]));
                case "or" -> reg.put(t[1], reg.get(t[2]) | reg.get(t[3]));
                case "slt" -> reg.put(t[1], reg.get(t[2]) < reg.get(t[3]) ? 1 : 0);
                case "addi" -> reg.put(t[1], reg.get(t[2]) + Integer.parseInt(t[3]));
                case "andi" -> reg.put(t[1], reg.get(t[2]) & Integer.parseInt(t[3]));
                case "ori" -> reg.put(t[1], reg.get(t[2]) | Integer.parseInt(t[3]));
                default -> throw new IllegalStateException(ins.text());
            }
        }
        Map<String, Integer> out = new HashMap<>(reg);
        mem.forEach((k, v) -> out.put("M" + k, v));
        return out;
    }

    @Test
    void pipelineTimingMatchesCycleSimulation() {
        for (long seed = 0; seed < 3000; seed++) {
            List<Instr> p = PipelineHazards.program(new Random(seed));
            int stalls = PipelineHazards.stalls(p);
            assertEquals(simulateWithForwarding(p), PipelineHazards.cycles(p.size(), stalls), p.toString());
            int[] nops = PipelineHazards.nopsWithoutForwarding(p);
            List<Instr> withNops = insertNops(p, nops);
            assertTrue(correctWithoutForwarding(withNops), "nops reichen: " + withNops);
            // minimal: removing any single nop -> wrong
            for (int j = 0; j < nops.length; j++) {
                if (nops[j] > 0) {
                    int[] less = nops.clone();
                    less[j]--;
                    assertTrue(!correctWithoutForwarding(insertNops(p, less)), "nop überflüssig: " + p);
                }
            }
        }
    }

    @Test
    void reorderingKeepsSemanticsAndRemovesStalls() {
        PipelineHazards ex = new PipelineHazards();
        for (long seed = 0; seed < 400; seed++) {
            Exercise.Part a = ex.generate(new Random(seed));
            assertEquals(a, ex.generate(new Random(seed)));
        }
        int checked = 0;
        for (long seed = 0; seed < 3000; seed++) {
            List<Instr> p = PipelineHazards.program(new Random(seed));
            for (List<Integer> order : PipelineHazards.validOrders(p)) {
                List<Instr> q = PipelineHazards.permute(p, order);
                for (long v = 0; v < 3; v++) {
                    assertEquals(execute(p, v), execute(q, v), p + " -> " + q);
                }
                checked++;
            }
            List<Integer> best = PipelineHazards.bestOrder(p);
            assertTrue(PipelineHazards.stalls(PipelineHazards.permute(p, best)) <= PipelineHazards.stalls(p));
        }
        assertTrue(checked > 3000);
    }

    @Test
    void generatedHazardTasksMeetConstraints() {
        PipelineHazards ex = new PipelineHazards();
        for (long seed = 0; seed < 300; seed++) {
            Exercise.Part a = ex.generate(new Random(seed));
            String s = a.antwort();
            int stalls = Integer.parseInt(s.substring(s.indexOf("Stalls mit FW=") + 14, s.indexOf(" (", s.indexOf("Stalls"))));
            assertTrue(stalls >= 1);
            assertTrue(a.loesung().contains("0 Stalls"));
        }
    }

    // --- new instruction (datapath model)

    /** The model must find the lecture instructions with the same cycle counts as Harris &amp; Harris. */
    @Test
    void datapathSearchReproducesLectureCycleCounts() {
        Map<String, Integer> expected = Map.of("lw", 5, "sw", 4, "jal", 4, "add", 4, "addi", 4);
        Map<String, Datapath.Goal> goals = Map.of(
                "lw", new Datapath.Goal("M[rs1+imm]", null, null, null),
                "sw", new Datapath.Goal(null, null, "rs1+imm", "rs2"),
                "jal", new Datapath.Goal("pc+4", "pc+imm", null, null),
                "add", new Datapath.Goal("rs1+rs2", null, null, null),
                "addi", new Datapath.Goal("rs1+imm", null, null, null));
        for (var e : goals.entrySet()) {
            List<List<Datapath.Step>> sols = Datapath.shortest(e.getValue(), 6);
            assertTrue(!sols.isEmpty(), e.getKey());
            assertEquals(expected.get(e.getKey()), sols.get(0).size() + 2, e.getKey());
            for (List<Datapath.Step> sol : sols) {
                for (long seed = 0; seed < 30; seed++) {
                    assertTrue(Datapath.simulate(e.getValue(), sol, seed), e.getKey() + " " + sol);
                }
            }
        }
        // lw via the lecture states: S2, S3, S4
        List<String> lw = Datapath.shortest(goals.get("lw"), 6).stream()
                .map(s -> s.stream().map(st -> NewInstructionFsm.match(st).map(Enum::name).orElse("?")).toList().toString())
                .toList();
        assertTrue(lw.contains("[S2, S3, S4]"), lw.toString());
    }

    /** Impossible without changing the datapath: two register writes, ALU on a memory value. */
    @Test
    void datapathRejectsImpossibleInstructions() {
        assertTrue(Datapath.shortest(new Datapath.Goal("rs1", null, null, null), 6).isEmpty(), "rs1 ohne ALU-Addition");
        assertTrue(Datapath.shortest(new Datapath.Goal("imm", null, null, null), 6).isEmpty(), "lui-artig ohne Null-Quelle");
    }

    @Test
    void everyCatalogPlanIsCorrectMinimalAndNeedsNewState() {
        int plans = 0;
        for (NewInstructionFsm.Given g : NewInstructionFsm.Given.values()) {
            for (NewInstructionFsm.Plan p : NewInstructionFsm.plans(g)) {
                plans++;
                assertTrue(p.newStates() >= 1, p.ins().mnemonic());
                for (long seed = 0; seed < 300; seed++) {
                    assertTrue(Datapath.simulate(p.ins().goal(), p.steps(), seed), p.ins().mnemonic() + " " + p.steps());
                }
                // minimal: no shorter sequence
                assertEquals(p.steps().size(), Datapath.shortest(p.ins().goal(), 6).get(0).size());
                // each state at most once in the path
                assertEquals((long) p.nodes().size(), p.nodes().stream().map(NewInstructionFsm.Node::id).distinct().count());
            }
        }
        assertTrue(plans >= 20, "genug Varianten: " + plans);
    }

    /** All combinations of building blocks: solution correct and minimal, and enough of them in the wanted range. */
    @Test
    void composedInstructionsAreCorrectAndMinimal() {
        List<String> rds = new ArrayList<>(NewInstructionFsm.RD_BLOCKS);
        List<String> pcs = new ArrayList<>(NewInstructionFsm.PC_BLOCKS);
        List<String> mems = new ArrayList<>(NewInstructionFsm.MEM_BLOCKS);
        for (List<String> l : List.of(rds, pcs, mems)) {
            l.add(null);
        }
        int plans = 0;
        for (String rd : rds) {
            for (String pc : pcs) {
                for (String mem : mems) {
                    for (NewInstructionFsm.Given g : NewInstructionFsm.Given.values()) {
                        var plan = NewInstructionFsm.compose(rd, pc, mem).flatMap(i -> NewInstructionFsm.plan(i, g));
                        if (plan.isEmpty()) {
                            continue;
                        }
                        plans++;
                        NewInstructionFsm.Plan p = plan.get();
                        for (long seed = 0; seed < 50; seed++) {
                            assertTrue(Datapath.simulate(p.ins().goal(), p.steps(), seed), p.toString());
                        }
                        assertEquals(p.steps().size(), Datapath.shortest(p.ins().goal(), 6).get(0).size());
                    }
                }
            }
        }
        assertTrue(plans >= 60, "genug Varianten: " + plans);
        assertTrue(NewInstructionFsm.compose("pc+4", null, null).isEmpty(), "Befehl ohne benutzten Operanden");
    }

    @Test
    void newInstructionTaskDeterministicAndTaskDoesNotRevealSolution() {
        NewInstructionFsm ex = new NewInstructionFsm();
        Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < 300; seed++) {
            Exercise.Part a = ex.generate(new Random(seed * 0x9E3779B97F4A7C15L));
            assertEquals(a, ex.generate(new Random(seed * 0x9E3779B97F4A7C15L)));
            assertTrue(!a.aufgabe().contains("[trNeu]") && !a.aufgabe().contains("[state,neu]"), a.frage());
            assertTrue(a.loesung().contains("[state,neu]"), "neuer Zustand in der Lösung");
            seen.add(a.frage().substring(0, a.frage().indexOf(", opcode")));
        }
        assertTrue(seen.size() >= 30, seen.size() + " " + seen);
        assertEquals(2, new NewInstructionFsm("jalm,lwi").describe().split(",").length);
    }
}
