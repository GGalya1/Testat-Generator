# Gewohnheiten aus ARM: Befehle, Register, '#' vor Zahlen, eckige Klammern
main:
    mov  t0, #5
    ldr  t1, [sp, #4]
    add  r0, t0, t1
    addi t0, t0, #1
    lw   t1, 4[sp]
    sw   0(sp), t0
    cmp  t0, t1
    lsl  t0, t0, 2
    bx   lr

# Erwartetes Ergebnis (CodeRunnerExamplesTest):
# ERWARTET: Syntax: 9 Fehler
# ERWARTET: Unbekannter Befehl 'mov' - eine Zahl lädt man mit li t0, 5
# ERWARTET: Unbekannter Befehl 'ldr' - aus dem Speicher lädt man mit lw
# ERWARTET: Unbekanntes Register 'r0' - die Register heißen hier x0-x31
# ERWARTET: gefunden: 2 - '#' beginnt einen Kommentar
# ERWARTET: Eckige Klammern gibt es hier nicht
# ERWARTET: Die Operanden sind vertauscht
# ERWARTET: Unbekannter Befehl 'cmp' - es gibt keine Flags
# ERWARTET: Unbekannter Befehl 'lsl' - Schieben nach links
# ERWARTET: Unbekannter Befehl 'bx' - zurück aus einer Funktion geht es mit ret
