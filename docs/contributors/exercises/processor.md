# Prozessor (`exercise.cpu`, Testat 3)

| Typ | Gefragt |
|---|---|
| `eintakt` | Takte, kritischer Pfad, Tc, Gesamtzeit |
| `mehrtakt` | Steuerwerk um einen Befehl der Vorlesung erweitern |
| `mehrtakt-neu` | dasselbe mit einem ausgedachten Befehl |
| `hazards` | Abhängigkeiten, minimale `nop`s, Stalls und Pipeline-Diagramm, Umordnung |

Die Modelle müssen zur Vorlesung passen. Weicht sie ab, reicht jeweils eine Stelle:

## Ein-Takt

`SingleCycleTiming.Kind` enthält den längsten Pfad jeder Befehlsklasse, wie im Schaltbild der Vorlesung. Der Direktwert
läuft parallel zum Lesen des Registerfelds und ist schneller, darum zählt der Multiplexer vor der ALU nur bei R-Typ und
`beq` (rs2). Mit den Zahlen aus der Vorlesung ergibt `lw` 750 ps (`CpuTest`). Tc ist der langsamste Befehl des
**Prozessors**, nicht des Programms. Beim Prozessor der Vorlesung ist das immer `lw`. Darum nimmt die Hälfte der Aufgaben eine
vereinfachte Fassung ohne `lw` (`SingleCycleTiming.REDUCED`), dort muss man die Klassen vergleichen.

## Mehrtakt

`MulticycleFsm.State` enthält die Zustände S0–S10 nach Harris & Harris. Das Schaltbild des Prozessors ist nicht dabei.

Bei `mehrtakt-neu` steht die Lösung nirgends, sie wird gesucht: `Datapath` rechnet mit Ausdrücken wie `rs1+imm` und
probiert, mit welchen Signalen das Ziel in den wenigsten Takten erreicht wird. Pro Takt gibt es eine ALU-Operation, einen
Speicherzugriff und einen Registerschreibzugriff. Das ALU-Ergebnis geht im selben Takt nur in den PC, sonst über ALUOut.
Neue Zustände heißen S11, S12, …

Ohne Parameter wird der Befehl aus Bausteinen zusammengesetzt (`RD_BLOCKS`, `PC_BLOCKS`, `MEM_BLOCKS`): ein oder zwei Wirkungen,
4–6 Takte, 2–3 neue Zustände. Dieselben Bausteine gibt es bei „Automat üben“ unter „Eigener Befehl“, jeder Befehl lässt sich also üben.

## Neuer Befehl im Katalog

Der Katalog gilt für die Auswahl per Parameter und für „Automat üben“. Eine Zeile in `NewInstructionFsm.CATALOG`, hier ein `jalm` für `rd ← PC+4; PC ← Mem[rs1+imm]`:

```java
new Instr("jalm", "jalm rd, imm(rs1)", "I-Typ", null, new Goal("pc+4", "M[rs1+imm]", null, null)),
```

`Goal` beschreibt die Wirkung: Wert für rd, Wert für den PC, Speicheradresse, Speicherwert (`null` = nichts).
Was der Datenpfad nicht kann, z. B. zwei Registerschreibzugriffe, wird automatisch verworfen. Nicht geprüft wird das Format:
U-Typ (`auipc`) geht nicht, weil die Extend-Einheit der Vorlesung nur I-, S-, B- und J-Immediates kennt.
Den Namen auch in [choose-exercises.md](../../tutors/choose-exercises.md#parameter) ergänzen.

## Pipeline

`PipelineHazards`: Das Registerfeld schreibt in der ersten und liest in der zweiten Takthälfte. Mit Forwarding gibt es nur
nach `lw` einen Stall, wenn der nächste Befehl den Wert braucht. Umordnen darf keine Abhängigkeit umdrehen und kein `sw` über
ein `lw` oder `sw` schieben.

Genommen werden nur Programme mit mindestens zwei Hazards, einem Load-Use-Stall und einer Umordnung ohne Stall.

## Kontrolle

`CpuTest` vergleicht mit einer taktgenauen Simulation: Takte, ausreichende und minimale `nop`s, gleiche Ergebnisse nach jeder
erlaubten Umordnung und die Taktzahlen der Vorlesung (`lw` 5, `sw`/R/I/`jal` 4, `beq` 3).
