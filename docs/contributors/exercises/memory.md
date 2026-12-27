# Speicherhierarchie (`exercise.memory`, Testat 4)

Modell nach Harris & Harris, Kap. 8 (`CacheModel`):

- 32-Bit-Byteadresse, Wort = 4 Byte, Adresse = Tag | Set | Block-Offset | Byte-Offset.
- Ersetzt wird der am längsten nicht benutzte Block (LRU). Ein neuer Block kommt in den freien Way mit der kleinsten Nummer.

| Miss-Art | Wann |
|---|---|
| Compulsory | erster Zugriff auf den Block |
| Capacity | auch ein gleich großer vollassoziativer Cache verfehlt |
| Conflict | alle anderen |

| Typ | Gefragt | Kontrolle |
|---|---|---|
| `cache-bits` | Sets, Bitbreiten, Speicherbedarf, Adresse zerlegen; `rückwärts`: aus der Aufteilung zum Cache | Zerlegung mit Division und mit Bitmaske |
| `cache-sim` | Set, Tag, Hit/Miss und Miss-Art für 10–12 Zugriffe | zweite, anders geschriebene Simulation |
| `cache-prog` | Miss-Rate einer Schleife für zwei Caches | echte Speicherzugriffe im RISC-V-Simulator |
| `amat` | mittlere Zugriffszeit mit L1 und L2, nötige Miss-Rate, CPI | exakt und noch einmal in ganzen Zahlen |
| `schreiben` | Write-Through gegen Write-Back: Hits, Speicherzugriffe, Dirty-Blöcke | zweite Zählung |
| `vm` | Offset, VPN, PPN, Größe der Seitentabelle, Übersetzung mit TLB | Übersetzung mit Bits und mit Division |

Zugriffsfolgen werden nur genommen, wenn sie Hits, Verdrängung und Conflict- bzw. Capacity-Misses enthalten.
Bei `cache-sim` hat die Hälfte der nicht vollassoziativen Caches beide Arten. Sonst könnte man die Miss-Art an der Organisation
ablesen. Dafür (und bei vollassoziativ) hat der Cache nur 4 Blöcke: Mit 8 passt es kaum in 12 Zugriffe.
Bei `cache-prog` wechseln Schrittweite, Reihenfolge, Zahl der Durchläufe und Abstand der Arrays.
Die Zahlen aus den Beispielen von Harris & Harris stehen als Test in `MemoryTest`.
