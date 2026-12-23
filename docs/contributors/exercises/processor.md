# Prozessor (`exercise.cpu`, Testat 3)

| Typ | Gefragt |
|---|---|
| `eintakt` | Takte, kritischer Pfad, Tc, Gesamtzeit |
| `mehrtakt` | Steuerwerk um einen Befehl der Vorlesung erweitern |
| `mehrtakt-neu` | dasselbe mit einem ausgedachten Befehl |
| `hazards` | Abhängigkeiten, minimale `nop`s, Stalls und Pipeline-Diagramm, Umordnung |

Die Modelle müssen zur Vorlesung passen. Weicht sie ab, reicht jeweils eine Stelle:

## Eintakt

`SingleCycleTiming.Kind` enthält die Pfade, ohne Ergebnis-Mux und Extend-Einheit. Tc ist der langsamste Befehl des
**Prozessors** (immer `lw`), nicht des Programms. Fehlt `lw` im Programm, weist die Lösung darauf hin.

## Mehrtakt

`MulticycleFsm.State` enthält die Zustände S0–S10 nach Harris & Harris. Das Schaltbild des Prozessors ist nicht dabei.

Bei `mehrtakt-neu` steht die Lösung nirgends, sie wird gesucht: `Datapath` rechnet mit Ausdrücken wie `rs1+imm` und
probiert, mit welchen Signalen das Ziel in den wenigsten Takten erreicht wird. Pro Takt gibt es eine ALU-Operation, einen
Speicherzugriff und einen Registerschreibzugriff. Das ALU-Ergebnis geht im selben Takt nur in den PC, sonst über ALUOut.
Neue Zustände heißen S11, S12, …

## Neuer Befehl im Katalog

Eine Zeile in `NewInstructionFsm.CATALOG`, hier ein `jalm` für `rd ← PC+4; PC ← Mem[rs1+imm]`:

```java
new Instr("jalm", "jalm rd, imm(rs1)", "I-Typ", null, new Goal("pc+4", "M[rs1+imm]", null, null)),
```

`Goal` beschreibt die Wirkung: Wert für rd, Wert für den PC, Speicheradresse, Speicherwert (`null` = nichts).
Was der Datenpfad nicht kann, z. B. zwei Registerschreibzugriffe, wird automatisch verworfen.
Den Namen auch in [choose-exercises.md](../../tutors/choose-exercises.md#parameter) ergänzen.

## Pipeline

`PipelineHazards`: Das Registerfeld schreibt in der ersten und liest in der zweiten Takthälfte. Mit Forwarding gibt es nur
nach `lw` einen Stall, wenn der nächste Befehl den Wert braucht. Umordnen darf keine Abhängigkeit umdrehen und kein `sw` über
ein `lw` oder `sw` schieben.

Genommen werden nur Programme mit mindestens zwei Konflikten, einem Load-Use-Stall und einer Umordnung ohne Stall.

## Kontrolle

`CpuTest` vergleicht mit einer taktgenauen Simulation: Takte, ausreichende und minimale `nop`s, gleiche Ergebnisse nach jeder
erlaubten Umordnung und die Taktzahlen der Vorlesung (`lw` 5, `sw`/R/I/`jal` 4, `beq` 3).
