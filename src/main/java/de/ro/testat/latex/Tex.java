package de.ro.testat.latex;

import de.ro.testat.rv.Encoder.Field;
import de.ro.testat.rv.FieldSpec;
import de.ro.testat.rv.Format;
import de.ro.testat.rv.Instance;
import de.ro.testat.rv.Registers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small LaTeX helpers used by several outputs. */
public final class Tex {

    private Tex() {
    }

    /**
     * String.format with Locale.ROOT: a German locale would write "1,50" and break TikZ coordinates.
     *
     * <p>Sources: [JavaLocale]. See SOURCES.md.
     */
    public static String f(String fmt, Object... args) {
        return String.format(Locale.ROOT, fmt, args);
    }

    /** Colour per origin (defined in the preamble). */
    static final Map<String, String> KIND_COLOR = Map.of(
            "opcode", "cMn", "funct3", "cMn", "funct7", "cMn", "mn", "cMn",
            "rd", "cRd", "rs1", "cRsA", "rs2", "cRsB", "shamt", "cSh");
    static final List<String> IMM_COLORS = List.of("cImmA", "cImmB", "cImmC", "cImmD");

    /** Immediate field with its colour. */
    public record ImmGroup(Field field, String color) {
    }

    public static List<ImmGroup> immGroups(List<Field> fields) {
        List<Field> imms = fields.stream().filter(fl -> fl.spec().isImm()).toList();
        List<ImmGroup> out = new ArrayList<>();
        if (imms.size() == 1) {
            out.add(new ImmGroup(imms.get(0), "cImmB"));
        } else {
            for (int i = 0; i < imms.size(); i++) {
                out.add(new ImmGroup(imms.get(i), IMM_COLORS.get(i % IMM_COLORS.size())));
            }
        }
        return out;
    }

    public static String fieldColor(Field field, List<ImmGroup> groups) {
        if (field.spec().isImm()) {
            for (ImmGroup g : groups) {
                if (g.field() == field) {
                    return g.color();
                }
            }
        }
        return KIND_COLOR.get(field.spec().name());
    }

    /** Bit string in groups of 4 from the right, with thin spaces. */
    public static String grp4(String bits) {
        List<String> parts = new ArrayList<>();
        String s = bits;
        while (!s.isEmpty()) {
            int cut = Math.max(0, s.length() - 4);
            parts.add(0, s.substring(cut));
            s = s.substring(0, cut);
        }
        return String.join("\\,", parts);
    }

    /** Number in math mode, so that the minus sign is typeset correctly. */
    public static String num(long n) {
        return n >= 0 ? "$" + n + "$" : "$-" + (-n) + "$";
    }

    /** 32-bit value with 8 hex digits; negative ints as two's complement ("0xFFFFFFFC"). */
    public static String hex8(long v) {
        return f("0x%08X", v & 0xFFFFFFFFL);
    }

    /** 32-bit value without leading zeros ("0x4C"). */
    public static String hex(int v) {
        return "0x" + Integer.toHexString(v).toUpperCase(Locale.ROOT);
    }

    /** Free text (e.g. a user heading) for LaTeX: special characters escaped, line breaks become spaces. */
    public static String text(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\textbackslash{}");
                case '{', '}', '#', '$', '%', '&', '_' -> sb.append('\\').append(c);
                case '~' -> sb.append("\\textasciitilde{}");
                case '^' -> sb.append("\\textasciicircum{}");
                case '\n', '\r', '\t' -> sb.append(' ');
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Text in \texttt; % is escaped. */
    public static String tt(String s) {
        return "\\texttt{" + s.replace("%", "\\%") + "}";
    }

    /** Assembly line in \texttt, optionally coloured per operand. */
    public static String asm(Instance in, boolean numeric, boolean colored) {
        long immFields = in.format().layout().stream().filter(FieldSpec::isImm).count();
        String immColor = immFields == 1 ? "cImmB" : "cImmGen";
        StringBuilder sb = new StringBuilder("\\texttt{");
        List<Instance.Token> toks = in.tokens(numeric);
        for (int i = 0; i < toks.size(); i++) {
            Instance.Token t = toks.get(i);
            if (colored && t.kind() != null) {
                String c = "imm".equals(t.kind()) ? immColor : KIND_COLOR.get(t.kind());
                sb.append("\\textcolor{").append(c).append("}{").append(t.text()).append('}');
            } else {
                sb.append(t.text());
            }
            if (i == 0) {
                sb.append(' ');
            }
        }
        return sb.append('}').toString();
    }

    public static String opcodeMeaning(Instance in) {
        return in.format() == Format.U ? "U-Typ (" + in.mn().text() + ")" : in.format().longName();
    }

    static String fieldMeaning(Field fl, Instance in) {
        String n = fl.spec().name();
        return switch (n) {
            case "opcode" -> opcodeMeaning(in);
            case "funct3", "funct7" -> "\\texttt{" + in.mn().text() + "}";
            case "rd", "rs1", "rs2" -> f("\\texttt{x%d} = \\texttt{%s}", in.reg(n), Registers.abi(in.reg(n)));
            case "shamt" -> "Shift um " + in.shamt();
            default -> "Immediate-Bits " + fl.spec().label().substring(3);
        };
    }

    /** Table field | bits | value | meaning. */
    public static String fieldsTable(Instance in, List<Field> fields) {
        List<ImmGroup> groups = immGroups(fields);
        StringBuilder sb = new StringBuilder();
        sb.append("\\begin{tabular}{llll}\n");
        sb.append("\\textbf{Feld} & \\textbf{Bits} & \\textbf{Wert} & \\textbf{Bedeutung} \\\\\n\\hline\n");
        for (Field fl : fields) {
            FieldSpec s = fl.spec();
            String bits = s.hi() == s.lo() ? Integer.toString(s.hi()) : s.hi() + "--" + s.lo();
            sb.append(f("\\textcolor{%s!80!black}{%s} & %s & \\texttt{%s} & %s \\\\\n",
                    fieldColor(fl, groups), s.label(), bits, fl.bits(), fieldMeaning(fl, in)));
        }
        return sb.append("\\end{tabular}").toString();
    }

    /** Binary split by fields. */
    public static String groupedBinary(List<Field> fields) {
        StringBuilder sb = new StringBuilder("\\texttt{");
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append("\\ \\,");
            }
            sb.append(fields.get(i).bits());
        }
        return sb.append('}').toString();
    }
}
