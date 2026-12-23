# LaTeX-Projekt

Das erzeugte ZIP nutzt die TU-Klasse `tudaexercise`. Sie ist im ShareLaTeX der TU vorhanden.

| Datei im ZIP | Inhalt | Kommt aus |
|---|---|---|
| `main.tex` | Aufgaben | `DocumentBuilder` |
| `loesungen.tex` | dieselben Blätter mit Lösungen | `DocumentBuilder` |
| `blaetter/123456.tex` | ein Blatt je Matrikelnummer | die Aufgaben |
| `zusatz.tex` | Pakete, die diese Aufgaben brauchen | `Exercise.preamble()` |
| `header.tex` | Kurztitel, Semester, Autor:innen | `src/main/resources/latex/` |
| `preamble.tex` | gemeinsame Einstellungen | `src/main/resources/latex/` |
| `riscv.tex` | Farben für RISC-V-Code | `src/main/resources/latex/` |

`main.tex` und `loesungen.tex` binden dieselben Blätter ein. Nur die Klassenoption `solution=true` entscheidet, ob Lösungen
gedruckt werden.

- **Dauerhaft ändern:** Datei in `src/main/resources/latex/`, danach [Prüfsummen neu schreiben](tests.md#fingerprinttest).
- **Nur für einen Druck ändern:** direkt in ShareLaTeX.
- **Logo fehlt:** `tuda_logo.pdf` ins ShareLaTeX-Projekt hochladen.
