# Kontrollstrukturen (`exercise.control`, Testat 1)

Typen `c2asm` und `asm2c`.

```
ProgramGenerator ──► Programm ──┬──► CRenderer      ──► C-Code
                                ├──► RiscvRenderer  ──► RISC-V ──► Simulator ──┐
                                └──► Interpreter ──────────────────────────────┴──► gleiche Endwerte?
```

- **Formen** (`Shape`): `if-if`, `if-elseif`, `if-else`, `while`, `for`, `do-while`, ohne Verschachtelung.
- **Zufällig:** Variablennamen, Register, Vergleiche, Konstanten und wie die Schleife übersetzt wird (Prüfung oben oder unten).
- Jedes Programm beginnt mit zwei Konstanten und einer Multiplikation.
- **Verworfen** werden Programme, die nicht enden, deren Schleife nicht 2–6 Mal läuft oder bei denen (bei `if-if`) kein
  Zweig greift.
- Bei `c2asm` sichert die Musterlösung ein benötigtes Hilfsregister auf dem Stack.
