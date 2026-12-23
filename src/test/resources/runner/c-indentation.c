int x = 1;
int y = 0;
if (x == 0)
    y = 1;
    x = 5;

// Erwartetes Ergebnis (CodeRunnerExamplesTest):
// ERWARTET: Hinweis in Zeile 5: Diese Zeile gehört nicht mehr zu if (...) in Zeile 3
// ERWARTET: x = 5
// ERWARTET: y = 0
