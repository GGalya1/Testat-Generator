# Quellen

Das Projekt wurde mit KI-Unterstützung (Claude) entwickelt. Diese Liste zeigt, auf welchen Lehrbüchern, Normen und Algorithmen
es beruht, damit man alles nachlesen und prüfen kann.

Im Code steht ein Kürzel, zum Beispiel `Sources: [Vigna], [SLF14]. See SOURCES.md.` Hier unten steht, was es bedeutet.

Welche Klasse worauf beruht: [Aufgaben](docs/contributors/sources/exercises.md) ·
[Code-Runner](docs/contributors/sources/code-runner.md) · [Generator und Webseite](docs/contributors/sources/generator.md).
Neue Quelle eintragen: [so geht es](docs/contributors/conventions.md#quellen-angeben).

- Die Zuordnung wurde **nachträglich** anhand des Codes erstellt. Sie sagt, welche Quelle dem Verfahren entspricht, nicht, was
  beim Schreiben aufgeschlagen war.
- Links wurden am 17.12.2026 aufgerufen oder über eine Suche gefunden. Bei „(Link nicht geprüft)“ ist nur die Literaturangabe
  gesichert.

## Lehrbücher

- **[HH21]** S. Harris, D. Harris: *Digital Design and Computer Architecture, RISC-V Edition.* Morgan Kaufmann, 2021. ISBN 978-0-12-820064-3. <https://shop.elsevier.com/books/digital-design-and-computer-architecture/harris/978-0-12-820064-3>
- **[PH20]** D. A. Patterson, J. L. Hennessy: *Computer Organization and Design RISC-V Edition*, 2. Aufl. Morgan Kaufmann, 2020. ISBN 978-0-12-820331-6. <https://shop.elsevier.com/books/computer-organization-and-design-risc-v-edition/patterson/978-0-12-820331-6>
- **[HP17]** J. L. Hennessy, D. A. Patterson: *Computer Architecture: A Quantitative Approach*, 6. Aufl. Morgan Kaufmann, 2017. (Link nicht geprüft)
- **[Larus]** J. R. Larus: *Assemblers, Linkers, and the SPIM Simulator.* Anhang A in den MIPS-Ausgaben von *Computer Organization and Design* (Patterson/Hennessy). (Link nicht geprüft)
- **[Knuth97]** D. E. Knuth: *The Art of Computer Programming, Vol. 2: Seminumerical Algorithms*, 3. Aufl. Addison-Wesley, 1997. (Link nicht geprüft)
- **[CLRS22]** T. H. Cormen, C. E. Leiserson, R. L. Rivest, C. Stein: *Introduction to Algorithms*, 4. Aufl. MIT Press, 2022. (Link nicht geprüft)
- **[ASU06]** A. V. Aho, M. S. Lam, R. Sethi, J. D. Ullman: *Compilers: Principles, Techniques, and Tools*, 2. Aufl. Addison-Wesley, 2006. (Link nicht geprüft)
- **[Beck97]** L. L. Beck: *System Software: An Introduction to Systems Programming*, 3. Aufl. Addison-Wesley, 1997. (Link nicht geprüft)
- **[Warren13]** H. S. Warren: *Hacker's Delight*, 2. Aufl. Addison-Wesley, 2013. ISBN 978-0-321-84268-8. Inhaltsverzeichnis: <https://www.oreilly.com/library/view/hackers-delight-second/9780133084993/>
- **[Nystrom21]** R. Nystrom: *Crafting Interpreters.* 2021. Online frei lesbar: <https://craftinginterpreters.com/contents.html> (Kap. 6: <https://craftinginterpreters.com/parsing-expressions.html>, Kap. 7: <https://craftinginterpreters.com/evaluating-expressions.html>)
- **[Feathers04]** M. Feathers: *Working Effectively with Legacy Code.* Prentice Hall, 2004. ISBN 0-13-117705-2. Kap. 13: <https://www.oreilly.com/library/view/working-effectively-with/0131177052/ch13.html>

## Spezifikationen und Normen

- **[RV-Unpriv]** *The RISC-V Instruction Set Manual, Vol. I: Unprivileged ISA*, Kapitel RV32I: <https://docs.riscv.org/reference/isa/unpriv/rv32.html>; Repository: <https://github.com/riscv/riscv-isa-manual>
- **[RV-M]** Ebenda, Kapitel „M“ Extension (Multiplikation/Division, Tabelle zu Division durch 0 und Überlauf): <https://docs.riscv.org/reference/isa/unpriv/m-st-ext.html>
- **[RV-psABI]** *RISC-V ELF psABI* (Calling Convention): <https://github.com/riscv-non-isa/riscv-elf-psabi-doc>
- **[RV-ASM]** *RISC-V Assembly Programmer's Manual* (Pseudobefehle): <https://github.com/riscv-non-isa/riscv-asm-manual>
- **[ISO-C]** ISO/IEC 9899:2011 (C11), insbesondere Abschn. 6.2.1 (Sichtbarkeit von Namen), 6.5 (Ausdrücke, Prioritäten), 6.5.2.2 (Funktionsaufrufe), 6.5.5 (Division rundet Richtung 0) und 7.21.6.1 (`printf`). (Norm kostenpflichtig; Link nicht geprüft)
- **[RFC2104]** H. Krawczyk, M. Bellare, R. Canetti: *HMAC: Keyed-Hashing for Message Authentication.* 1997. <https://www.rfc-editor.org/rfc/rfc2104>
- **[RFC4231]** M. Nystrom: *Identifiers and Test Vectors for HMAC-SHA-224, HMAC-SHA-256, HMAC-SHA-384, and HMAC-SHA-512.* 2005. <https://www.rfc-editor.org/rfc/rfc4231>
- **[FIPS180-4]** NIST: *Secure Hash Standard (SHS)*, FIPS 180-4, 2015. <https://doi.org/10.6028/NIST.FIPS.180-4>
- **[RFC4180]** Y. Shafranovich: *Common Format and MIME Type for CSV Files.* 2005. <https://www.rfc-editor.org/rfc/rfc4180>
- **[RFC8259]** T. Bray (Hrsg.): *The JavaScript Object Notation (JSON) Data Interchange Format.* 2017. <https://www.rfc-editor.org/rfc/rfc8259> (Link nicht geprüft)
- **[RFC1952]** P. Deutsch: *GZIP file format specification version 4.3*, Abschn. 8 (CRC-32). 1996. <https://www.rfc-editor.org/rfc/rfc1952> (Link nicht geprüft)
- **[APPNOTE]** PKWARE: *APPNOTE.TXT – .ZIP File Format Specification.* Laut dem Dokument selbst unter <http://www.pkware.com/appnote> (Link nicht geprüft). Beschreibung der Versionen bei der Library of Congress: <https://loc.gov/preservation/digital/formats/fdd/fdd000354.shtml>

## Artikel

- **[SLF14]** G. L. Steele, D. Lea, C. H. Flood: *Fast Splittable Pseudorandom Number Generators.* OOPSLA 2014, S. 453–472. <https://doi.org/10.1145/2660193.2660195>
- **[SMDS11]** J. K. Salmon, M. A. Moraes, R. O. Dror, D. E. Shaw: *Parallel Random Numbers: As Easy as 1, 2, 3.* SC11, 2011. PDF: <https://users.cs.utah.edu/~hari/teaching/bigdata/random123sc11.pdf>
- **[Lemire19]** D. Lemire: *Fast Random Integer Generation in an Interval.* ACM TOMACS 29(1), 2019. <https://arxiv.org/abs/1805.10941>
- **[Durstenfeld64]** R. Durstenfeld: *Algorithm 235: Random Permutation.* Communications of the ACM 7(7):420, 1964. <https://doi.org/10.1145/364520.364540>
- **[Levenshtein66]** V. I. Levenshtein: *Binary Codes Capable of Correcting Deletions, Insertions, and Reversals.* Soviet Physics Doklady 10(8):707–710, 1966. (Link nicht geprüft)
- **[Damerau64]** F. J. Damerau: *A Technique for Computer Detection and Correction of Spelling Errors.* Communications of the ACM 7(3):171–176, 1964. <https://doi.org/10.1145/363958.363994>
- **[WF74]** R. A. Wagner, M. J. Fischer: *The String-to-String Correction Problem.* Journal of the ACM 21(1):168–173, 1974. <https://doi.org/10.1145/321796.321811>
- **[Norvell]** T. Norvell: *Parsing Expressions by Recursive Descent.* 1999. <https://www.engr.mun.ca/~theo/Misc/exp_parsing.htm>
- **[Korf85]** R. E. Korf: *Depth-First Iterative-Deepening: An Optimal Admissible Tree Search.* Artificial Intelligence 27(1):97–109, 1985. <https://doi.org/10.1016/0004-3702(85)90084-0>
- **[Hill87]** M. D. Hill: *Aspects of Cache Memory and Instruction Buffer Performance.* Dissertation, UC Berkeley, UCB/CSD-87-381, 1987. <https://www2.eecs.berkeley.edu/Pubs/TechRpts/1987/5701.html>
- **[HS89]** M. D. Hill, A. J. Smith: *Evaluating Associativity in CPU Caches.* IEEE Transactions on Computers 38(12):1612–1630, 1989. <https://doi.org/10.1109/12.40842>
- **[Bernstein86]** R. Bernstein: *Multiplication by Integer Constants.* Software – Practice and Experience 16(7):641–652, 1986. Zusammenfassung: <https://research.ibm.com/publications/multiplication-by-integer-constants>
- **[McKeeman98]** W. M. McKeeman: *Differential Testing for Software.* Digital Technical Journal 10(1), 1998. (Link nicht geprüft)
- **[YCER11]** X. Yang, Y. Chen, E. Eide, J. Regehr: *Finding and Understanding Bugs in C Compilers.* PLDI 2011. <https://doi.org/10.1145/1993316.1993532>
- **[Lindig05]** C. Lindig: *Random Testing of C Calling Conventions.* AADEBUG 2005, S. 3–12. <https://doi.org/10.1145/1085130.1085132>; PDF: <https://www.st.cs.uni-saarland.de/publications/files/lindig-aadebug-2005.pdf>
- **[CH00]** K. Claessen, J. Hughes: *QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs.* ICFP 2000, S. 268–279. <https://doi.org/10.1145/351240.351266>
- **[Avizienis85]** A. Avizienis: *The N-Version Approach to Fault-Tolerant Software.* IEEE Transactions on Software Engineering SE-11(12):1491–1501, 1985. <https://doi.org/10.1109/TSE.1985.231893>
- **[BS05]** P. Brusilovsky, S. Sosnovsky: *Individualized Exercises for Self-Assessment of Programming Knowledge: An Evaluation of QuizPACK.* ACM Journal on Educational Resources in Computing 5(3), 2005. <https://doi.org/10.1145/1163405.1163411>
- **[WHZ15]** M. West, G. L. Herman, C. Zilles: *PrairieLearn: Mastery-based Online Problem Solving with Adaptive Scoring and Recommendations Driven by Machine Learning.* ASEE Annual Conference 2015. <https://doi.org/10.18260/p.24575>
- **[Becker19]** B. A. Becker u. a.: *Compiler Error Messages Considered Unhelpful: The Landscape of Text-Based Programming Error Message Research.* ITiCSE Working Group Reports 2019, S. 177–210. <https://doi.org/10.1145/3344429.3372508>
- **[KJH19]** H. Keuning, J. Jeuring, B. Heeren: *A Systematic Literature Review of Automated Feedback Generation for Programming Exercises.* ACM Transactions on Computing Education 19(1):1–43, 2019. <https://cs.ou.nl/members/bastiaan/AutomatedFeedbackGeneration.html>
- **[MARS06]** K. Vollmar, P. Sanderson: *MARS: An Education-Oriented MIPS Assembly Language Simulator.* SIGCSE 2006, S. 239–243. <https://doi.org/10.1145/1121341.1121415>

## Software und Dokumentation

- **[Vigna]** S. Vigna: `splitmix64.c` (Referenzimplementierung, gemeinfrei). <https://prng.di.unimi.it/splitmix64.c>
- **[JavaRandom]** Javadoc `java.util.Random` (beschreibt die vorgeschriebenen Algorithmen und verweist auf Knuth). <https://docs.oracle.com/javase/8/docs/api/java/util/Random.html>; gleicher Text bei Android: <https://developer.android.com/reference/java/util/Random.html>. Die Konstanten stehen auch im alten JDK-Quelltext: <https://sites.cc.gatech.edu/computing/pag/tmp/html_dir/java/util/Random.java.html>
- **[JavaZip]** Javadoc `java.util.zip.ZipOutputStream`. (Link nicht geprüft)
- **[JavaThread]** Javadoc `java.lang.Thread`, Konstruktor `Thread(ThreadGroup, Runnable, String, long stackSize)`. (Link nicht geprüft)
- **[JavaRecord]** Javadoc `java.lang.Record#hashCode`. (Link nicht geprüft)
- **[JavaLocale]** Javadoc `java.util.Locale#ROOT`. (Link nicht geprüft)
- **[RARS]** RARS – RISC-V Assembler and Runtime Simulator. <https://github.com/TheThirdOne/rars>
- **[RARS-Ecalls]** RARS-Wiki, *Environment Calls*. <https://github.com/TheThirdOne/rars/wiki/Environment-Calls>
- **[Ripes]** M. B. Petersen: *Ripes* – grafischer RISC-V-Simulator (Pipeline, Caches). <https://github.com/mortbopet/Ripes>
- **[LLVM-MC]** LLVM-Dokumentation zu `llvm-mc`. (Link nicht geprüft)
- **[GCC-Warn]** GCC-Handbuch, *Options to Request or Suppress Warnings*. <https://gcc.gnu.org/onlinedocs/gcc-11.5.0/gcc/Warning-Options.html>
- **[TeaVM]** TeaVM. <https://teavm.org>
- **[TeaVM-Modules]** TeaVM-Dokumentation, *Creating JavaScript modules* (`@JSExport`). <https://www.teavm.org/docs/runtime/js-modules.html>
- **[MDN-Workers]** MDN, *Using Web Workers*. <https://developer.mozilla.org/en-US/docs/Web/API/Web_Workers_API/Using_web_workers>
- **[WebDev-ModuleWorkers]** web.dev, Artikel zu Modul-Workern (`new Worker(url, { type: "module" })`). <https://web.dev/articles/module-workers>
- **[MDN-Storage]** MDN, `Window.localStorage`. (Link nicht geprüft)
- **[MDN-ColorScheme]** MDN, `prefers-color-scheme`. (Link nicht geprüft)
- **[Bootstrap]** Bootstrap 5.3, Dokumentation. <https://getbootstrap.com/docs/5.3/> (Link nicht geprüft). Lizenz: `web/bootstrap/LICENSE`
- **[GH-Pages]** GitHub-Dokumentation, *Configuring a publishing source for your GitHub Pages site*. <https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site>
- **[TUDa-CI]** M. Peischl: *TUDa-CI – LaTeX-Vorlagen im Corporate Design der TU Darmstadt* (enthält `tudaexercise.cls`). CTAN: <https://ctan.org/pkg/tuda-ci>; Repository: <https://github.com/tudace/tuda_latex_templates>
- **[PGF]** T. Tantau: *The TikZ and PGF Packages* (Handbuch), CTAN-Paket `pgf`. (Link nicht geprüft)
- **[Listings]** CTAN-Paket `listings`. (Link nicht geprüft)

## Offene Punkte

- `RecursionToAssembler`, `ShiftArithmetic`, `ArrayToAssembler`: Früher stand dort „wie Übung 3.4/3.6/3.7/3.10“. Unklar ist,
  ob das Übungsblätter der Vorlesung oder Aufgaben aus [HH21] sind. Bitte Quelle nachtragen.
- `SingleCycleTiming` („previous test“) und `Templates` („old Testat 1“, „sample test“) meinen interne Testate. Bitte Semester und
  Ablageort nachtragen.
- Einträge mit „(Link nicht geprüft)“.

## Lizenz

Das Projekt steht unter GPL-3.0. Ideen und Algorithmen sind frei verwendbar, nur übernommener Quelltext wäre lizenzrelevant.
Kopierter Code ist nicht bekannt, ein Textvergleich mit den Quellen wurde aber nicht gemacht. Wer sicher gehen will, vergleicht
`JdkRandom` und die Parser stichprobenartig. `JdkRandom` folgt der Beschreibung im Javadoc von `java.util.Random`, und
`splitmix64.c` ist gemeinfrei.
