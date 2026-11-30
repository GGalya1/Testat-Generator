int f(int n) {
    return f(n + 1);
}
int main() {
    return f(0);
}

// Erwartetes Ergebnis (ProbelaufBeispieleTest):
// ERWARTET: FEHLER in Zeile 2: Rekursion zu tief
// ERWARTET-CLI: FEHLER in Zeile 2: Rekursion zu tief
