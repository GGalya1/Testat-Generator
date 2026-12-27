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
  Binomialkoeffizient, Summe über einen Bereich. Dazu `baukasten`, siehe unten.
- **`aufruf`** (`CallChain`): g (Maximum, Abstand, Summe, Begrenzen, …) kombiniert mit f:

  | Form | f |
  |---|---|
  | `summe` | `for` mit `s += g(...)` |
  | `zählen` | `if (g(...) > K)` |
  | `iteration` | `x = g(x)`, bis `x <= K` |
  | `zwei_aufrufe` | `u = g(...)`, `v = g(...)`, dann `if`/`else` |
  | `bedingt` | `while`, g nur bei geraden oder ungeraden Werten |

- **`array`:** Skalarprodukt, Summe, Maximum, Zählen, Umrechnen, Umdrehen, Präfixsumme und `baukasten`.
- **`shift`:** Konstanten mit zwei gesetzten Bits, Konstanten 2^p − 2^q, Division durch 2^k mit Rundung Richtung 0.

## Baukasten

Damit man nicht ein paar Musterlösungen auswendig lernen kann, werden viele Aufgaben zusammengesetzt:

| Klasse | Bausteine |
|---|---|
| `ComposedRecursion` | Basisfall, Schritt (`n - 1`, `n - 2`, `n / 2`, `n / 3`), Term (`n * n`, `n % k`, `x + n`, …), Verknüpfung, Sonderfall für gerade `n` |
| `ComposedLoop` | Laufrichtung und Schritt, Wert (`a[i] + b[i]`, `a[i] * i`, …), Bedingung, Summe / Zählen / Speichern |

Für `rekursion` gilt: Mindestens ein Wert muss den Aufruf überleben, die Funktion hat 14–20 Befehle.
`stack` benutzt ebenfalls `ComposedRecursion`, mit 3 oder 4 Aufrufen. Was gesichert wird (`n`, `x` oder ein Zwischenergebnis) und
in welcher Reihenfolge es im Rahmen liegt, ist zufällig. Man muss also den Code lesen.

Neuer Baustein: Wert im passenden `enum` ergänzen, der Compiler zeigt alle Stellen, an denen C-Code, Assembler und Wert fehlen.

## Strenge Kontrolle

`RiscvMachine.runStreng` überschreibt bei jedem Rücksprung `t0`–`t6` und `a1`–`a7` mit Zufallswerten. So fällt eine
Musterlösung auf, die sich nach einem Aufruf noch auf ein solches Register verlässt, auch wenn es zufällig noch stimmt.
`ConventionCheck.pruefe` lässt jede Lösung einmal normal und zweimal streng laufen.

Lösungen benutzen nur echte Befehle (`jal ra` statt `call`, `jalr zero, 0(ra)` statt `ret`). Nur so stimmen die Adressen in
der Stack-Aufgabe mit RARS überein.
