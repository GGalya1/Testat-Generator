# Kommandozeile

```
java -jar testat-generator.jar <datei.werk> [Optionen]
```

| Option | Bedeutung | Standard |
|---|---|---|
| `--vorlage <id>` | fertige Vorlage | `kodierung` |
| `--aufgaben "<liste>"` | eigene Liste statt Vorlage | – |
| `--titel "<text>"` | Überschrift, nur mit `--aufgaben` | `Testat` |
| `--out <ordner>` | Ausgabeordner | Ordner der `.werk`-Datei |
| `--seed <hex> --matrikel <nr>` | ein einzelnes Blatt | – |
| `--liste` | alle Vorlagen, Aufgabentypen und Parameter | – |

## Ein Blatt noch einmal erzeugen

Seed und Matrikelnummer stehen in der Zuordnungsdatei. Vorlage bzw. Aufgabenliste muss dieselbe sein wie damals:

```
java -jar testat-generator.jar --seed 50199483148dfef8 --matrikel 123456 --vorlage kodierung
```

## Code von Studierenden ausführen

```
java -jar testat-generator.jar ausfuehren loesung.s --streng
```

Mehr dazu: [Code ausprobieren](../students/code-runner.md#ohne-browser).

## Wenn etwas nicht geht

| Meldung | Lösung |
|---|---|
| `Unbekannte Vorlage: …` | Name mit `--liste` nachsehen |
| `Unbekannte Form: …`, `cache-sim: Parameter …` | Parameter falsch geschrieben, [erlaubte Werte](choose-exercises.md#parameter) |
| `Keine gültige Matrikelnummer gefunden.` | [Format der `.werk`-Datei](werk-file.md#regeln) prüfen |
| ShareLaTeX findet `tuda_logo.pdf` nicht | Logo in das Projekt hochladen |
