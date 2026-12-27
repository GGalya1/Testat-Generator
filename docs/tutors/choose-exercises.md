# Aufgaben auswählen

Alles hier geht ohne Programmieren. Die vollständige Liste zeigt immer:

```
java -jar testat-generator.jar --liste
```

## Fertige Vorlage

```
java -jar testat-generator.jar group_A.werk --vorlage spruenge
```

| Vorlage | Aufgaben |
|---|---|
| `grundlagen` | Testat 1: `asm2bin` `bin2asm` `c2asm` `asm2c` |
| `funktionen` | Testat 2: `rekursion` `aufruf` `stack` `array` |
| `prozessor-neu` | Testat 3: `eintakt` `mehrtakt-neu` `hazards` |
| `prozessor` | wie Testat 3, aber mit einem Befehl der Vorlesung: `eintakt` `mehrtakt` `hazards` |
| `speicherhierarchie` | Testat 4: `cache-bits` `cache-sim` `cache-prog` `amat` `vm` |
| `kodierung` (Standard) | `asm2bin` `bin2asm` |
| `kodierung-stufen` | `asm2bin` leicht, mittel, schwer, dazu `bin2asm` |
| `spruenge` | `asm2bin:B` `asm2bin:J` `bin2asm:B,J` |
| `speicher` | `asm2bin:S` `bin2asm:Load` |
| `kontrollstrukturen` | `c2asm` `asm2c` |
| `verzweigungen` | `c2asm:if` `asm2c:if` |
| `schleifen` | `c2asm:schleife` `asm2c:schleife` |

## Eigenes Testat zusammenstellen

`--aufgaben` nimmt eine Liste `typ` oder `typ:parameter`, getrennt durch Leerzeichen.
Die Reihenfolge ist die auf dem Blatt.

```
java -jar testat-generator.jar group_A.werk --titel "Mini-Testat" --aufgaben "asm2bin:B,J asm2bin:sw rekursion:fib"
```

## Parameter

Ohne Parameter ist alles zufällig. Mehrere Werte mit Komma trennen.

| Typ | Erlaubt |
|---|---|
| `asm2bin`, `bin2asm` | Klasse `R` `I` `Shift` `Load` `jalr` `S` `B` `U` `J` oder ein Befehl wie `beq` |
| `c2asm`, `asm2c` | `if`, `schleife` oder genauer: `if-if` `if-elseif` `if-else` `while` `for` `do-while` |
| `rekursion` | `prod` `summe` `linear` `fib` `fib_mul` `potenz` `ggt` `ziffern` `bits` `collatz` `binom` `bereich` `baukasten` |
| `aufruf` | `summe` `zählen` `iteration` `zwei_aufrufe` `bedingt` |
| `array` | `skalarprodukt` `summe_größer` `maximum` `zählen` `umrechnen` `umdrehen` `präfixsumme` `baukasten` |
| `mehrtakt` | `sw` `add` `sub` `and` `or` `mul` `addi` `andi` `ori` `beq` `jal` oder Klasse `R` `I` |
| `mehrtakt-neu` | `jalr` `lwr` `lwpc` `swpc` `lwi` `swi` `jrr` `jalrr` `jm` `jalm` `jmpc` |
| `cache-bits` | `vorwärts` `rückwärts` (nur einer) |
| `cache-sim` | `direkt` `assoziativ` `voll` (nur einer) |
| `cache-prog` | `schleife` `array` (nur einer) |
| `stack` `shift` `eintakt` `hazards` `amat` `schreiben` `vm` | keine Parameter |

`baukasten` heißt: aus Bausteinen zusammengesetzt, fast jedes Blatt ist anders. Ohne Parameter kommt das bei `rekursion` und
`array` in zwei von drei Fällen, sonst eine bekannte Form. Bei `mehrtakt-neu` wird der Befehl ohne Parameter immer zusammengesetzt.

`shift` und `schreiben` stehen in keiner Vorlage, nur über `--aufgaben`.

Soll die Zusammenstellung dauerhaft einen Namen bekommen? Dann [als Vorlage eintragen](../contributors/add-template.md).
