# Testat zum Üben erzeugen

Seite: [Testate](https://ggalya1.github.io/Testat-Generator/)

1. Testat 1–4 wählen, oder **Eigene Auswahl** für einzelne Aufgaben.
2. **ZIP erzeugen** drücken.
3. Im [ShareLaTeX der TU](https://sharelatex.tu-darmstadt.de/saml/login): **New Project → Upload Project** und die ZIP hochladen.
4. Die Aufgaben stehen in `main.tex`.
5. Lösungen: **Menu → Main document** auf `loesungen.tex` stellen, dann **Recompile**.

## Eigene Auswahl

Bei vielen Aufgaben kannst du einen Parameter angeben. Leer heißt zufällig. Beispiele:

| Aufgabe | Parameter | Ergebnis |
|---|---|---|
| Assembler → Maschinencode | `B,J` | nur Branches und Jumps |
| C → RISC-V | `while,for` | nur diese Schleifen |
| Rekursive Funktion | `fib` | eine Funktion wie Fibonacci |
| Zugriffsfolge im Cache | `direkt` | nur direkt abgebildete Caches |

Was erlaubt ist, steht unter dem Feld.

## Dasselbe Testat mit anderen üben

Nach dem Erzeugen steht unter „Mit anderen dasselbe Testat üben“ ein **Seed**, z. B. `50199483148dfef8`.
Gleiche Auswahl und gleicher Seed (unter „Weitere Optionen“) ergeben genau dasselbe Testat.
