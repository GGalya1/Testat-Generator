# Practice Sheets for Rechnerorganisation

**Open the site: https://ggalya1.github.io/Testat-Generator/**

Practice for the Testate in Rechnerorganisation (TU Darmstadt): generate Testat-style exercises yourself,
try out your own code and practice the control unit – right in your browser, no login needed.

> This README is for **students**. Everything about the project itself (command line for tutors,
> code structure, tests, building the site) is in **[ENTWICKLUNG.md](ENTWICKLUNG.md)** (in German).

## Contents

- [What the site is for](#what-the-site-is-for)
- [The three pages](#the-three-pages)
- [Tested browsers](#tested-browsers)
- [Tested platforms](#tested-platforms)
- [More about the project](#more-about-the-project)

## What the site is for

- **Main goal:** generate exercises like in the Testat yourself – as many as you want, newly randomized
  every time, with solutions.
- **Secondary goal:** feedback on your own solution: find mistakes without being given the answer.

These are practice sheets: the exercises in the real Testat are different. Everything runs in your browser;
nothing is sent or stored.

## The three pages

The site itself is in German.

| Page | What it is for |
|---|---|
| [Übungsblätter](https://ggalya1.github.io/Testat-Generator/) | Generate a whole Testat (1–4) or your own selection of exercises, with solutions, as a ZIP for ShareLaTeX. Share the seed and others get the same sheet. |
| [Code ausprobieren](https://ggalya1.github.io/Testat-Generator/probelauf.html) | Run your own RISC-V assembly or C code: you see errors and the values at the end. It does not grade whether your solution is correct. |
| [Automat üben](https://ggalya1.github.io/Testat-Generator/automat.html) | Practice the control unit (FSM) of the multicycle processor (Testat 3). Checking shows the first mistake, not the solution. |

## Tested browsers

<!-- Fill in after testing: ✅ / ⚠️ (with a note below) / ❌, plus version and date. -->

| Browser | Übungsblätter | Code ausprobieren | Automat üben |
|---|:---:|:---:|:---:|
| Chrome | ⏳ | ✅ | ✅ |
| Firefox | ⏳ | ✅ | ⏳ |
| Safari | ⏳ | ⚠️ | ⏳ |
| Edge | ⏳ | ✅ | ⏳ |

✅ works · ⚠️ works with limitations · ❌ does not work · ⏳ not tested yet

## Tested platforms

| Platform | Tested with | Result |
|---|---|:---:|
| Windows | Acer Aspire | ✅ |
| macOS | MacBook Air M2 | ✅ |
| Linux | – | ⏳ |
| Android | Redmi Note 14 Pro | ⚠️ |
| iOS / iPadOS | – | ⏳ |

## More about the project

How the exercises are generated, how tutors create the real Testate and how to contribute:
**[ENTWICKLUNG.md](ENTWICKLUNG.md)** (in German).

Which algorithms, textbooks and specifications the generator is based on, with links for further
reading: **[QUELLEN.md](QUELLEN.md)** (in German; the `Sources:` lines in the code use the same keys).
