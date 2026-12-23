# Funktionen und Speicher (`exercise.functions`, Testat 2)

| Typ | Gefragt | Kontrolle |
|---|---|---|
| `rekursion` | rekursive C-Funktion nach Aufrufkonvention in RISC-V, dazu ein Hauptprogramm | Simulator gegen C-Interpreter, normal und streng |
| `aufruf` | Blattfunktion g und Aufrufer f in RISC-V | wie `rekursion` |
| `stack` | `sp` und Stackinhalt beim ersten Basisfall, Ergebnis | Haltepunkt im Simulator |
| `array` | C-Schleife über Arrays mit `la`/`lw`/`sw` | Simulator gegen C-Interpreter |
| `shift` | mal und geteilt durch eine Konstante ohne `mul`/`div` | Simulator gegen Java, auch negative Zahlen, MIN, MAX |

Kombinationen, die nicht schnell enden oder zu große Werte liefern, werden verworfen.

## Formen

- **`rekursion`** (`RecursionForms`): Produkt, Summe, linear, Fibonacci, Potenz, ggT, Ziffernsumme, Bits, Collatz,
  Binomialkoeffizient, Summe über einen Bereich.
- **`aufruf`** (`CallChain`): g (Maximum, Abstand, Summe, Begrenzen, …) kombiniert mit f:

  | Form | f |
  |---|---|
  | `summe` | `for` mit `s += g(...)` |
  | `zählen` | `if (g(...) > K)` |
  | `iteration` | `x = g(x)`, bis `x <= K` |
  | `zwei_aufrufe` | `u = g(...)`, `v = g(...)`, dann `if`/`else` |
  | `bedingt` | `while`, g nur bei geraden oder ungeraden Werten |

- **`shift`:** Konstanten mit zwei gesetzten Bits, Konstanten 2^p − 2^q, Division durch 2^k mit Rundung Richtung 0.

## Strenge Kontrolle

`RiscvMachine.runStreng` überschreibt bei jedem Rücksprung `t0`–`t6` und `a1`–`a7` mit Zufallswerten. So fällt eine
Musterlösung auf, die sich nach einem Aufruf noch auf ein solches Register verlässt, auch wenn es zufällig noch stimmt.
`ConventionCheck.pruefe` lässt jede Lösung einmal normal und zweimal streng laufen.

Lösungen benutzen nur echte Befehle (`jal ra` statt `call`, `jalr zero, 0(ra)` statt `ret`). Nur so stimmen die Adressen in
der Stack-Aufgabe mit RARS überein.
