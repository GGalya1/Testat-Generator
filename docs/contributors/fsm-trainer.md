# Automat üben (`fsm`)

Prüft selbst gebaute Zustände des Mehrtakt-Steuerwerks. Bedienung: [für Studierende](../students/fsm-trainer.md).

```
Eingabe ──► FsmSignals ──► FsmDatapath (ein Takt, symbolisch) ──► FsmSearch (Ziel noch erreichbar?) ──► FsmFeedback
```

| Klasse | Aufgabe |
|---|---|
| `FsmTrainer` | Einstieg, findet den ersten falschen Zustand |
| `FsmCatalog` | wählbare Befehle und Bausteine für eigene |
| `FsmInstruction` | Format und Wirkung eines Befehls |
| `FsmValue` | symbolische Werte wie `rs1 + imm` |
| `web.FsmJson` | JSON für die Seite |

## Was als Fehler zählt

Der erste Zustand, der eine Regel verletzt, etwas Falsches schreibt oder nach dem das Ziel nicht mehr erreichbar ist.
Der Grund kommt aus dem Vergleich mit dem ähnlichsten passenden Zustand. Fehlen nur Zustände, sagt die Prüfung genau das.

Richtig, aber mit Hinweis: mehr Zustände als nötig, und eine feste ALU-Operation bei R- und I-Typ (`ALUOp = 00` für `add`),
weil sich alle Befehle mit demselben Opcode die Zustände teilen.

## Modell

- Alle Signale der Vorlesung: AdrSrc, IRWrite, ALUSrcA/B, ALUOp, ResultSrc, PCUpdate, Branch, RegWrite, MemWrite.
- Regeln wie in [`Datapath`](exercises/processor.md#mehrtakt), aber Verstöße werden gemeldet statt verworfen.
- Was nach einem Schreibzugriff aus dem Speicher gelesen wird, gilt als unbestimmt: Die Adressen könnten gleich sein.
- Eigene Befehle werden abgelehnt, wenn kein Format passt (z. B. rd + rs2 + imm) oder ein Zustand mehr als 5 Signale bräuchte.

## Neuer Befehl

Ein [Eintrag im Katalog](exercises/processor.md#neuer-befehl-im-katalog) erscheint automatisch auch hier.
Bausteine für eigene Befehle: `rdBausteine`, `pcBausteine`, `memBausteine` in `FsmCatalog`.

`FsmTrainerTest` rechnet über 15 000 veränderte Lösungen mit einer zweiten, unabhängigen Simulation nach.
