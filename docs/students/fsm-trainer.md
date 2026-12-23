# Automat üben

Seite: [Automat üben](https://ggalya1.github.io/Testat-Generator/fsm-trainer.html)

Du ergänzt das Steuerwerk des Mehrtakt-Prozessors um einen Befehl, wie in Testat 3.

1. Befehl wählen: aus der Vorlesung, einen ausgedachten oder einen eigenen aus Bausteinen.
2. S0 (Fetch) und S1 (Decode) sind gegeben. Lege die Zustände danach an, 1 bis 6 Stück.
3. Trage in jedem Zustand die Signale ein und drücke **Prüfen**.

## Schreibweise

| Signal | So eintragen | Nicht genannt heißt |
|---|---|---|
| Multiplexer, ALUOp | `ALUSrcA = 10`, `AdrSrc = 1` | unbestimmt |
| Schreibsignal | `RegWrite`, `MemWrite`, `PCUpdate`, `Branch` | 0 |

## Was die Prüfung sagt

Sie zeigt den **ersten** falschen Zustand und den Grund, aber nicht die Lösung. Beispiel für `add`:

```
RegWrite fehlt: In diesem Zustand wird nichts ins Registerfeld geschrieben.
```

„Bis Z1 stimmt alles, es fehlt noch mindestens ein Zustand.“ heißt: weitermachen, bisher ist alles richtig.

Eine längere Folge zählt hier auch als richtig. Im Testat ist die kürzeste gefragt.
