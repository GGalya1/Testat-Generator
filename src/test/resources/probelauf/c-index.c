int a[3];
int i;
for (i = 0; i <= 3; i++) {
    a[i] = i;
}

// Erwartetes Ergebnis (ProbelaufBeispieleTest):
// ERWARTET: FEHLER in Zeile 4: Index 3 liegt ausserhalb von a[0..2]
// ERWARTET: a = {0, 1, 2}
