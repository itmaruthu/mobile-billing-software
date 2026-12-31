# Design guide

The app follows its own small guide, written here, and uses the public WCAG 2.2 AA standard for readable contrast. It is not a copy of Material Design or any ready-made theme.

## Where the colours come from

The things already on a shop counter: blue ballpoint on white ruled paper, the red margin and red-pen dues, and a yellow highlighter. Red, yellow and blue are the three primary colours, so they stay easy to tell apart in bright light and on a cheap screen.

| Name | Code | Means | Contrast (needs 4.5) |
|---|---|---|---|
| Paper | `#FFFFFF` | Background | |
| Ink blue | `#1C3F94` | What you wrote, what you can press | 9.6 on paper |
| Night | `#15192B` | Totals and main text | 17.4 on paper |
| Pen red | `#B5202C` | Money owed, remove | 6.5 on paper |
| Highlighter | `#FFE45C` | Check this before billing | 13.7 with Night text |
| Pencil grey | `#575D74` | Secondary text | 6.5 on paper |

## Rules

- One colour, one meaning. Never use red for decoration or yellow for a button that is not a question.
- Colour never works alone: a due also says பாக்கி, a doubt also has a question mark.
- About 85% paper, 10% blue, 5% red and yellow.
- One typeface, Anek Tamil. Item names 19 px, totals 33 px and up, smallest 15 px.
- Main buttons are at least 52 px high; other buttons at least 46 px.
- Bright theme only in version 1, because counters are sunlit.

## Still to check with real people

Shop owners over 45 reading it at arm's length, red and blue for colour-blind users, and every label with a native Tamil speaker who runs a shop.
