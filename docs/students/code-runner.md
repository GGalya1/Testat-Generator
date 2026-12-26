# Code ausprobieren

Seite: [Code ausprobieren](https://ggalya1.github.io/Testat-Generator/code-runner.html)

Code einfügen, **Ausführen** drücken (oder Strg + Enter). Du siehst Fehler mit Zeile und die Werte am Ende.
Gelb heißt: Das Programm lief bis zum Ende, aber etwas daran ist verdächtig.
Ob deine Lösung zur Aufgabe passt, wird **nicht** geprüft.

## Assembler

```asm
    addi t0, zero, 5
    addi t1, t0, 5000
```

```
FEHLER in Zeile 2: Wert 5000 liegt außerhalb des erlaubten Bereichs -2048 .. 2047
(12-Bit-Immediate; größere Werte mit li laden)
```

- Geht: RV32I, Multiplikation und Division, Pseudobefehle (`li`, `la`, `mv`, `call`, `ret`, …), `.data` und `.text`,
  `ecall` 1, 4, 11, 34 (Ausgabe) und 10 (Ende).
- Adressen und Startwerte sind wie in RARS.
- Steht eine Funktion über `main`, beginnt das Programm bei `main`. RARS beginnt ohne Umstellen immer in der ersten Zeile.
- **Jeden Befehl zeigen:** was jeder Befehl geändert hat.
- **Aufrufkonvention streng prüfen:** meldet zum Beispiel ein `s0`, das du nicht gesichert hast.

## C

```c
int arr[3] = {1, 2, 3};
int n = arr.length;
```

```
FEHLER in Zeile 2: 'arr.length' gibt es in C nicht - ein Array hat dort keine Attribute oder Methoden.
Die Länge (hier 3) selbst angeben, z. B. int n = 3;
```

| Geht | Geht nicht |
|---|---|
| `int` und `int`-Arrays | Zeiger, `struct`, mehrdimensionale Arrays |
| Funktionen, auch rekursiv | `char`, `float`, `long`, Strings als Variablen |
| `if`, `while`, `do`, `for`, `break`, `continue` | `switch`, `goto` |
| `printf`, `putchar`, `puts`, `#define N 10` | `scanf`, `malloc`, `sizeof` |

`main` brauchst du nicht, einzelne Anweisungen reichen.

## Häufige Meldungen

| Meldung | Bedeutung |
|---|---|
| wäre als 12-Bit-Immediate negativ | `0x987` hat das Vorzeichenbit gesetzt und bedeutet in `addi` -1657, nicht 2439. |
| Schrittlimit erreicht | Meist eine Endlosschleife. Ändert sich die Bedingung in der Schleife? |
| läuft ohne Aufruf in die Funktion … hinein | Dein Hauptprogramm endet nicht vor der Funktion darunter. |
| Der Rücksprung geht … hinter den Aufruf … | In `ra` steht nicht mehr die richtige Adresse. Die Meldung steht bei der Zeile, an der es liegt. |
| steht `sp` … tiefer als beim Aufruf | Die Funktion gibt nicht so viel Stack frei, wie sie reserviert hat. |
| Dieser Aufruf hat mit `sp` nur … Byte reserviert | Eine Funktion schreibt in den Stack-Bereich der Funktion, die sie aufgerufen hat. |
| liest `t0`, aber beim Aufruf von … | Die aufgerufene Funktion hat dasselbe Register benutzt. |
| Rekursion zu tief | Der Abbruchfall fehlt oder wird nie erreicht. Auf der Seite gehen höchstens 500 Aufrufe ineinander. |
| steht aber erst in Zeile … | Du rufst eine Funktion auf, die weiter unten steht. Anders als in Java zählt in C die Reihenfolge. |
| wird gelesen, bevor … einen Wert hat | Der Variablen oder dem Array-Element wurde noch nichts zugewiesen. |

## Ohne Browser

Mit Java 17 geht es auch im Terminal. Das jar baut man [selbst](../contributors/getting-started.md):

```
java -jar testat-generator-runner.jar loesung.s
java -jar testat-generator-runner.jar loesung.s --schritte --streng
java -jar testat-generator-runner.jar loesung.txt --c
```

Bei `.txt` wird die Sprache erkannt; `--c` und `--asm` erzwingen sie.
