# f ruft g auf und sichert ra nicht
main:
    li   a0, 3
    jal  ra, f
    li   a7, 10
    ecall
f:
    addi a0, a0, 1
    jal  ra, g
    ret
g:
    add  a0, a0, a0
    ret

# Erwartetes Ergebnis (CodeRunnerExamplesTest):
# ERWARTET: FEHLER in Zeile 10: Schrittlimit erreicht.
# ERWARTET: hinter den Aufruf in Zeile 9 statt hinter den Aufruf von f in Zeile 4
# ERWARTET-STRENG: FEHLER in Zeile 10: Aufrufkonvention: Rücksprung nach
