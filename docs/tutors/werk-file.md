# Die `.werk`-Datei

Eine Textdatei: oben ein geheimer Schlüssel, darunter eine Matrikelnummer pro Zeile.

```
# Gruppe A
mein-geheimer-schluessel-x8Fq2
123456
234567   # Kommentar, z. B. der Name
```

Beispiel im Projekt: [`example/group_A.werk`](../../example/group_A.werk).

## Regeln

- **Schlüssel:** mindestens ein Zeichen, das keine Ziffer ist; besser 12 zufällige Zeichen oder mehr.
  Er gilt genau so, wie er dasteht, ein `#` darin gehört dazu.
- **Matrikelnummer:** 6 oder 7 Ziffern. Ungültige und doppelte Zeilen werden mit Warnung übersprungen.
- Leere Zeilen und Zeilen mit `#` am Anfang zählen nicht.

## Wozu der Schlüssel?

| | Mit Schlüssel | Ohne Schlüssel |
|---|---|---|
| Datei noch einmal ausführen | dieselben Aufgaben | neue Aufgaben |
| Aufgaben vorhersagbar? | nein, solange der Schlüssel geheim ist | nein |
| Blatt später wiederherstellen | mit der `.werk`-Datei | nur mit der [Zuordnungsdatei](command-line.md#ein-blatt-noch-einmal-erzeugen) |

Für einen **Nachtermin** einen neuen Schlüssel nehmen, sonst kommen dieselben Aufgaben.
Verschiedene Vorlagen ergeben auch mit demselben Schlüssel verschiedene Aufgaben.
