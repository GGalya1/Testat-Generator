int s = 0;
for i in range(5):
    s = s + i

// Erwartetes Ergebnis (CodeRunnerExamplesTest):
// ERWARTET: FEHLER in Zeile 2: 'for ... in range(...)' gibt es in C nicht
// ERWARTET: for (int i = 0; i < 5; i++)
