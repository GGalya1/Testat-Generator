# Blätter für die eigene Gruppe

Du brauchst Java 17 oder neuer, die [`.werk`-Datei](werk-file.md) deiner Gruppe und `testat-generator.jar`
(vom Testat-Team oder [selbst gebaut](../contributors/getting-started.md)).

1. Erzeugen:
   ```
   java -jar testat-generator.jar group_A.werk --vorlage grundlagen
   ```
2. Im selben Ordner liegen jetzt zwei Dateien:

   | Datei | Inhalt |
   |---|---|
   | `group_A_grundlagen_<Zeit>.zip` | Projekt für ShareLaTeX |
   | `group_A_grundlagen_<Zeit>_zuordnung.csv` | Matrikelnummer, Seed und Lösung jeder Aufgabe |

3. In ShareLaTeX: **New Project → Upload Project** und die ZIP hochladen.
4. `main.tex` drucken: ein Blatt pro Matrikelnummer.
5. Lösungen: **Menu → Main document** auf `loesungen.tex` stellen.

> **ZIP und CSV enthalten die Lösungen.** Nur mit Tutor:innen teilen, nicht über Moodle oder öffentliche Links.

## Die vier Testate

| Testat | `--vorlage` |
|---|---|
| 1 Grundlagen Assembler | `grundlagen` |
| 2 Funktionen und Speicher | `funktionen` |
| 3 Prozessor | `prozessor-neu` (mit einem Befehl der Vorlesung: `prozessor`) |
| 4 Speicherhierarchie | `speicherhierarchie` |

Ohne `--vorlage` kommt `kodierung` (nur Befehlskodierung). Weitere: [choose-exercises.md](choose-exercises.md).
