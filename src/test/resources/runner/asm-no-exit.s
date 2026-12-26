# Das Hauptprogramm endet nicht vor der Funktion
main:
    li   a0, 3
    jal  ra, quadrat
    mv   s0, a0
quadrat:
    mul  a0, a0, a0
    ret

# Erwartetes Ergebnis (CodeRunnerExamplesTest):
# ERWARTET: FEHLER in Zeile 5: Schrittlimit erreicht.
# ERWARTET: ohne Aufruf in die Funktion quadrat hinein
# ERWARTET: hinter den Aufruf in Zeile 4
# ERWARTET-STRENG: ohne Aufruf in die Funktion quadrat hinein
