int summe(int arr[], int k) {
    int s = 0;
    for (int i = 0; i < arr.length; i++) {
        s += arr[i];
    }
    return s + k;
}

// Erwartetes Ergebnis (CodeRunnerExamplesTest):
// ERWARTET: FEHLER in Zeile 3: 'arr.length' gibt es in C nicht
// ERWARTET: übergeben werden: int summe(int arr[], int k, int n)
