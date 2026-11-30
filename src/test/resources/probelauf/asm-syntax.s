main:
    addi t0, zero, 5000
    add  t1, t0
    lw   t2, 3(xx)
    mul  a0, t0, t1
    jal  ra, nirgendwo
	foo  a0, a1, a2
main:
    beq  t0, t1, main

# Erwartetes Ergebnis (ProbelaufBeispieleTest):
# ERWARTET: Syntax: 6 Fehler
# ERWARTET: FEHLER in Zeile 2
# ERWARTET: FEHLER in Zeile 3
# ERWARTET: FEHLER in Zeile 4
# ERWARTET: FEHLER in Zeile 6
# ERWARTET: FEHLER in Zeile 7
# ERWARTET: FEHLER in Zeile 8
