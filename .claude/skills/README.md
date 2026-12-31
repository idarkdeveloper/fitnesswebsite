# Claude skills

Skills written by other people, copied in on 2026-12-31 so Claude can use them on this project.
They are tools for building Mizan. They are not part of the website or the Android app, and
`deploy-pages.yml` leaves this folder out of the published site.

| Skill | What it is for | Copied from | Commit | Licence |
|---|---|---|---|---|
| `reverse-engineer-anything` (REA) | Look inside a finished app or file | morluto/rea | ec47190 | MIT |
| `ponytail` (+ `-review`, `-audit`, `-debt`, `-help`) | Smallest change that fully works | DietrichGebert/ponytail | c018488 | MIT |
| `hallmark` | New pages that do not look AI-made | Nutlope/hallmark | 04977e1 | MIT |
| `impeccable` | Design, review and polish screens | pbakaus/impeccable | 98b3a9d | Apache-2.0 |
| `ui-ux-pro-max` | Searchable design guidance | nextlevelbuilder/ui-ux-pro-max-skill | c5bf3c9 | MIT |
| `diagram-design` | Diagrams as HTML and SVG | cathrynlavery/diagram-design | faa9d4f | MIT |
| `humanizer` | Make text read naturally | blader/humanizer | 4440bf2 | MIT |
| `last30days` | What people said online this month | mvanhorn/last30days-skill | 9b89f81 | MIT |
| `scrapling-official` | Read data from web pages | D4Vinci/Scrapling | 5ada7ab | BSD-3-Clause |

Left out on purpose: test data, unused media, and every hook and installer setting that would
make a skill run by itself. `ponytail-task-to-pr` and `ponytail-gain` were not copied.

- `impeccable` downloads its helper program from its GitHub releases on first use and checks it
  against `scripts/engine-checksums.txt`.
- `last30days` can read browser cookies or use API keys, but only after a yes. Never commit a key.
- `scrapling-official` needs its Python package installed first. Respect each site's terms.
- `reverse-engineer-anything` uses the `rea-agents` npm package, which is not installed here. Only for
  software you own or may examine: see its `DISCLAIMER.md`.
- Onyx was not copied: its skill only sends questions to an Onyx server, and this project has none.
- This project's own `DESIGN.md` wins over any design advice in these skills.
