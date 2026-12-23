# Probelauf für Studierende

Studierende können eigenen RISC-V-Assembler- oder C-Code ausführen und sehen Syntaxfehler,
Laufzeitfehler und die Werte am Ende. Es wird **nichts** mit einer Aufgabe verglichen und nichts
als richtig/falsch bewertet – das entscheiden die Tutor:innen.

```
java -jar testat-generator-runner.jar loesung.s          # eigenes kleines jar, ohne Generator
java -jar testat-generator-runner.jar loesung.txt        # Sprache wird erkannt (C: ';' oder {})
java -jar testat-generator-runner.jar loesung.txt --c    # Sprache erzwingen (--asm / --c)
java -jar testat-generator-runner.jar loesung.s --schritte   # jeden Befehl mit Registeränderung zeigen
java -jar testat-generator-runner.jar loesung.s --streng     # zusätzlich die Aufrufkonvention prüfen
java -jar testat-generator.jar ausfuehren loesung.s         # dasselbe im Generator-jar
```

Dasselbe gibt es auf der Webseite unter „Code ausprobieren“ (`code-runner.html`, siehe [WEBSITE.md](WEBSITE.md)).

- **Assembler:** RV32I + M-Extension, Pseudobefehle (`li`, `la`, `mv`, `j`, `call`, `ret`, `beqz`,
  `bgt`, `ble`, …), `.text`/`.data` (`.word`, `.byte`, `.asciz`, …), `ecall` (1, 4, 11, 34, 10).
  Start wie in RARS: `sp = 0x7FFFEFFC`, `gp = 0x10008000`, sonst 0. Adressen ebenfalls wie in RARS
  (`la`, `call`, `tail` und `li` mit mehr als 12 Bit belegen zwei Befehle; `.word`/`.half` richten aus,
  eine Marke davor rückt mit). Ausgabe: geänderte Register,
  geschriebener Speicher, ecall-Ausgabe. Fehler: unbekannte Befehle/Register, falsche Operanden,
  Immediate außerhalb des Bereichs, fehlende/doppelte Marken (alle auf einmal, mit Zeile);
  nicht ausgerichteter Zugriff, ungültiger Sprung, Schrittlimit (Endlosschleife).
- **C:** `int`-Variablen und -Arrays, Funktionen (auch rekursiv, Arrays als Parameter),
  if/else if/else, while, do-while, for, break/continue, return, alle int-Operatoren, `printf`
  (`%d %i %u %x %X %c %s`, mit Breite/Flags wie `%5d`, `%-3d`, `%04x`), `putchar`, `puts`, `#define NAME Wert`
  (`#include` wird ignoriert), `int *a` als Array-Parameter. Anweisungen ohne `main` und ohne Deklaration sind erlaubt (wie in den
  Testat-Aufgaben; es gibt einen Hinweis); Variablen dieser Hauptebene sind global. Fehler: erster Syntaxfehler mit Zeile/Spalte; zur
  Laufzeit Lesen ohne Wert, nicht deklarierte Variable, Division durch 0, Index außerhalb,
  Endlosschleife, zu tiefe Rekursion.
- C für Anfänger: verständliche Meldungen für typische Fehler (fehlende `}` vor der nächsten Funktion,
  `Int`/`retrun` mit „meinten Sie …?“, `break` außerhalb einer Schleife, `return` mit/ohne Wert, Zeiger,
  `switch`, `scanf`, `sizeof`, aus PDF kopierte Anführungszeichen/Striche) und Hinweise wie `gcc -Wall`
  (`if (x = 0)`, `;` direkt nach `if (...)`/`for (...)`, `1 < x < 3`). Schrittlimit und zu tiefe Rekursion
  unterscheiden Endlosschleife und „richtig, aber Eingabe zu groß“; der Grund steht auch in der Zeile „Ablauf“.
  Alle Arrays eines Laufs zusammen: höchstens 50 Millionen Elemente (sonst hängt oder stürzt der Browser-Tab ab).
  C-Code mit fehlendem `;` wird trotzdem als C erkannt.
- Gewohnheiten aus Java und Python erklärt `JavaPythonHints` (Texte an einer Stelle; `CParser` und `CInterpreter` finden die Stelle im Code):
  `arr.length`, `arr.length()`, `len(arr)` (mit der Länge aus der Deklaration bzw. dem Rat, sie als Parameter zu übergeben),
  `int[] a = new int[3]`, `[1, 2, 3]`, `a[-1]`, for-each, `for i in range(n)`, `elif`, `if x > 3:`, `and`/`or`/`not`, `**`, `//`, `>>>`,
  `true`, `null`, `print`, `System.out.println`, `"x = " + x`, `def`, `public static`, Klassen, Exceptions. Hinweise ohne Abbruch: `2 ^ 3`
  (XOR statt Potenz) und eine Zeile, die nur eingerückt ist, aber ohne `{ }` nicht zum `if`/`for` gehört. Die Wörter sind nur dort
  besonders, wo sie in C ein Fehler wären; eine Variable darf weiter `in` oder `len` heißen. Tests: `JavaPythonHintsTest`.
- Gemeldet wird immer der erste Fehler im Text, auch wenn weiter unten ein ungültiges Zeichen steht.
- Gleiche Hinweise (z. B. Division durch 0 in einer Schleife) erscheinen je Zeile nur einmal; sehr lange
  Ausgaben (über 500 Zeilen bzw. 20 000 Zeichen) und mehr als 256 geschriebene Speicherwörter werden gekürzt.
- **Strenger Modus** (`--streng`, auf der Webseite eine Option; nur Assembler): prüft zusätzlich die
  Aufrufkonvention und meldet jeden Verstoß als FEHLER mit Zeile:
  `sp` oder `s0`–`s11` beim Rücksprung anders als beim Aufruf; Rücksprung landet nicht hinter dem Aufruf
  (`ra` nicht gesichert); der Aufrufer liest nach einem Aufruf `t0`–`t6`/`a1`–`a7`, ohne sie neu zu setzen;
  die aufgerufene Funktion liest `t0`–`t6` des Aufrufers. Aufruf = `jal`/`jalr` mit `rd = ra` (also auch `call`),
  Rücksprung = `jalr zero, 0(ra)`/`ret`; `tail` wird richtig behandelt. Jede Stelle wird nur einmal gemeldet.
  Anders als `runStreng` (Generator, siehe [EXERCISES.md](EXERCISES.md#funktionen-und-speicher-exercisefunctions-testat-2)) werden keine Register überschrieben: Die Werte am Ende
  sind dieselben wie ohne `--streng`. Umgesetzt in `CallingConvention` (aufgerufen von `RiscvMachine.runMitKonvention`).
- `CodeRunner` liefert einen `Report` (Meldungen, Ausgabe, Register, Speicher, Schritte als Daten). `Report.text()` ist die
  Ausgabe der Kommandozeile, `web.CodeRunnerJson` gibt dieselben Daten an die Webseite, die daraus Tabellen baut
  (`code-runner.js`). Fehler stehen immer zuerst. `--schritte` zeigt geänderte Register und geschriebenen Speicher.
- Beispiele: `src/test/resources/runner/` (auch absichtlich fehlerhafte).
- Kontrolle: `CodeRunnerTest` führt alle vom Generator erzeugten Assembler- und C-Programme
  (6 Formen × 400 Seeds) im Probelauf aus und vergleicht mit dem Interpreter des Generators.
