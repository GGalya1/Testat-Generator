# Konventionen

## Sprache

| Was | Sprache |
|---|---|
| Datei-, Paket- und Klassennamen, neue Methoden und Variablen | Englisch (ältere sind zum Teil noch deutsch) |
| Kommentare im Code | Englisch, kurz |
| Alles, was Studierende und Tutor:innen lesen, auch diese Dokumentation | Deutsch |

„Testat“ bleibt als Name der Prüfung, ebenso die Dateien im ZIP (`loesungen.tex`, `blaetter/`, `zusatz.tex`).

## Quellen angeben

Beruht eine Klasse auf einem bekannten Verfahren, steht das im Javadoc:

```java
/**
 * SplitMix64: independent seed per position.
 *
 * <p>Sources: [Vigna], [SLF14]. See SOURCES.md.
 */
```

1. Kürzel aus [SOURCES.md](../../SOURCES.md) verwenden, neue Quellen dort eintragen.
2. Eine Zeile in der passenden Tabelle ergänzen: [Aufgaben](sources/exercises.md), [Code-Runner](sources/code-runner.md)
   oder [Generator und Webseite](sources/generator.md).

Alle Stellen zu einer Quelle findet z. B. `grep -rn "\[HH21" src web`. In JavaScript steht `// Sources: …` im Kopf der Datei.

## Dokumentation

- Eine Seite, ein Thema. Neue Seiten in [docs/README.md](../README.md) verlinken.
- Lieber ein Beispiel als eine Beschreibung. Befehle vorher ausprobieren.

## Nie committen

`.werk`-Dateien, erzeugte ZIPs und Zuordnungsdateien: Sie enthalten Schlüssel, Matrikelnummern oder Lösungen
(`.gitignore` fängt sie ab, außer `example/`).
