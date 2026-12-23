# How the hot/cold numbers were made

These are the numbers in the graphic and the Simulation section of [PR #13](https://github.com/osrs-pathfinding/shortest-clue/pull/13). They come from a simulation, not from clues played in game. The simulator was written with Claude Opus 5.6.

## Results

**Same teleports for both plugins** (the graphic), 13,363 clues:

| | Average time | Median time | Average feels | Average damage | 6+ feels | Most feels |
|---|---|---|---|---|---|---|
| **Shortest Clue** | 53.3s | 44.1s | 4.14 | 23 | 6% | 8 |
| **Hot Cold Helper**, following every "Move" hint (in the graphic) | 55.7s | 47.1s | 5.06 | 28 | 38% | 10 |
| Hot Cold Helper, only green hints | 55.8s | 47.4s | 4.68 | 26 | 24% | 10 |
| Hot Cold Helper, no hints | 56.8s | 48.0s | 4.52 | 25 | 19% | 9 |
| Hot Cold Helper, no hints, always the most useful of its five teleports | 54.8s | 45.3s | 4.09 | 22 | 5% | 8 |

The last row is a perfect guess: the plugin doesn't say which of its five tells you the most. Hot Cold Helper, following every hint, was quicker than Shortest Clue on 30% of clues.

Clues by number of feels:

| | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8+ |
|---|---|---|---|---|---|---|---|---|
| Shortest Clue | 145 | 535 | 2,653 | 5,081 | 4,134 | 649 | 121 | 45 |
| Hot Cold Helper, every hint | 104 | 396 | 1,096 | 2,928 | 3,779 | 3,249 | 1,251 | 560 |

**Shortest Path's maxed profile**, 13,365 clues:

| | Average time | Median time | Average feels | 6+ feels | Most feels |
|---|---|---|---|---|---|
| **This PR** | 43.5s | 39.6s | 4.25 | 8% | 7 |
| Rel's version | 45.5s | 41.1s | 5.03 | 36% | 12 |

This PR is 4.5% faster than Rel's here.

## What was simulated

- **Spots:** 135 of RuneLite's 136 master hot/cold spots, each used as the answer. The Isle of Serpents is left out because the simulated player couldn't reach it.
- **Starting places:** 99, where the other master clue steps take you: 27 coordinates, 30 cryptics, 26 emotes, 16 anagrams and Sherlock. That is 100 steps, and two share a tile. Not added: Viggora's cryptic (his location varies) and three-step cryptics. Puzzles and light boxes have no place.
- **Clues:** every starting place with every spot, so 99 × 135 = 13,365. With the same teleports, two clues are left out for everyone, because one of the extra ways of playing Hot Cold Helper that I tried never finished them.

Nothing is random, so running it again gives the same numbers.

## One clue, step by step

1. The player gets the clue at the starting place, with the device, a spade and every spot still possible.
2. The plugin says where to feel next, and the player goes there.
3. The device gives its reading for the real answer: the temperature, and warmer, colder or the same as the last feel.
4. Spots that don't fit are ruled out, using the same rules as RuneLite's clue plugin.
5. This repeats until one spot is left. The player goes there and digs, and the clock stops.

If the player digs at a wrong spot, it costs 3 ticks, and they feel there next.

## Time, feels and damage

- Routes come from Shortest Path's own code, with its map and its times for teleports and other travel.
- The player always runs, 2 tiles a tick, and never runs out of energy.
- Each feel counts as 4 ticks (2.4 seconds), for using the device, looking at the result and healing now and then.
- Damage is 5.5 per feel. The [OSRS Wiki](https://oldschool.runescape.wiki/w/Strange_device) says each feel deals 3 to 8, and I assumed each amount is equally likely.

## The two setups

**Same teleports.** Both plugins could only use the 93 teleports Hot Cold Helper shows with its default settings:

- Each takes 4 ticks and works from anywhere up to level 20 Wilderness, with no items or levels needed.
- One lands a tile over, because the plugin's tile for Varrock can't be stood on.
- Other teleports, fairy rings, spirit trees, gliders, balloons, minecarts, quetzals, canoes, mushtrees, house portals and Wilderness obelisks are off.
- Walking, stairs, shortcuts, boats, ships, magic carpets, levers and fixed portals still work.

**Maxed profile.** The `maxed` account from Shortest Path's tooling: level 99 in every skill, every quest and elite diary, a full house, and a bank with the teleport items. It starts with a max cape, a diary cape, a house tablet and coins, and has to visit a bank for anything else.

## How each plugin was played

**Shortest Clue:** its own `HotColdPlanner` picks each tile, from Shortest Path's routes to the spots left. As in the plugin, it asks for one route per spot when 12 or fewer are left and one per area before that. After a teleport, it checks if feeling where you landed is good enough.

**Hot Cold Helper:** its own released code ranks the teleports and picks the "Move" hint, with default settings.

- It feels at the starting place first. If that is off the main map (underground, say) or in the Wilderness (34 of the 99), it goes straight to its first teleport instead.
- After each feel it follows the "Move" hint, if there is one. A hint into a wall is ignored.
- Otherwise it takes the first of the five teleports that can rule anything out. The plugin doesn't say which can't, so this helps it a little.
- If none of the five can, it goes to the nearest spot and digs.

Its README orders teleports by how useful they are and calls the "Move" hints advised, so that is how it was played for the graphic.

**Rel's version:** its own `HotColdPlanner` with the default of 10% for **Feel when it clears at least**, checked again as the player moves.

## Checks

- All 752,354 readings in the main run were also given to RuneLite's own `HotColdSolver`. It left the same spots every time.
- The teleports given to both plugins were compared with the list Hot Cold Helper's code offers. Only the Varrock tile differs.
- An earlier version of the graphic used my own copy of Hot Cold Helper's rules and said 41% of its clues needed 6 or more feels. With its real code, it is 38%.
- An earlier version of the PR tested Rel's version at 25% instead of its default 10%, and said this PR was 3% faster.

## What it can't show

- Real players don't play like this. They misclick, stop to heal, run out of energy, and pick teleports they have or like.
- Teleports land on one fixed tile here. In game many land a few tiles off.
- Few players have all 93 teleports ready, so the first setup compares the plugins' choices, not real clue times.
- The averages count every spot and starting place equally.

## Versions

| | |
|---|---|
| Shortest Clue | PR #13 at [`93b6cc0`](https://github.com/rsbfox/shortest-clue/commit/93b6cc0257a0e1e208d045de311eae6eaf1f32e6) |
| Rel's version | `cacd325` |
| Hot Cold Helper | [`88ee947`](https://github.com/lalochazia/hot-cold-helper/commit/88ee947b83052d784a82e212173937340eb0e845), the Plugin Hub version |
| Shortest Path | [`1b9bc43`](https://github.com/Skretzo/shortest-path/commit/1b9bc43e), plus two unmerged fixes for boats |
| RuneLite | 1.13.10 |
| Run on | 2026-12-23 |
