# aluminium

a game like HSR written by java

## generator

You can use [this](https://gist.github.com/12345-mcpython/7a4032165da00a74dbc7bccdbe3d9500#file-generate_data-py) Python script and [turnbasedgamedata](https://gitlab.com/Dimbreath/turnbasedgamedata) to generate data.

The generated files must be placed under **`src/main/resources/data`** (that directory is the
target of the `/data/` classpath prefix that `JSONReader` reads from). Placing them in
`src/main/resources/` itself will not work.

From the repository root (the script writes into `src/main/resources/data`):

```
python /path/to/generate_data.py
```

## what is checked in

`src/main/resources/data` is ignored by `.gitignore`, with three exceptions. The generator does not produce
`enemy_skills.json` at all; the other two are hand-maintained inputs that the generator must not overwrite.

| file | why it is source |
|---|---|
| `enemy_skills.json` | self-built: the game data has no enemy skill table, so the generator never writes it |
| `skill_effects_rules.json` | hand-written whitelist `{ "<cid>": [slot, ...] }`: the slots the generator must **not** generate. They are either delivered by the rule table (`"effect": "Rules"`) or read differently because of a hand key |
| `skill_effects.json` | generated, and the generator writes each row as its **pure** derivation (`SkillDesc` + `ConfigAbility`); it inherits nothing from the previous row. Hand decisions live in `skill_effects_rules.json` above, so no row can end up with a hand `_note` next to a regenerated `effect` |

⚠ The whitelist exists because a merge that "keeps the extra keys" used to keep the hand `_note` of a row whose
`effect` it had just recomputed - a record that contradicted itself, with the effect going out twice (`1409/2`).

`data_path.txt` is ignored on purpose - it records where `turnbasedgamedata` lives on *this* machine, and the generator
writes its output next to it. Everything else must be generated before the engine can start, and a missing table fails
loudly with its own file name.

## endgame catalog

`src/main/resources/game/endgame_modes.json` is checked in beside the hand-authored `game/` content. It lists the four
endgame modes (Memory of Chaos / Pure Fiction / Apocalyptic Shadow / Anomaly Arbitration), their seasons, entries,
node stage ids and, where the game has one, the Starward variant of an entry. Each entry and Starward variant also
records the round limit the game's table states and the MazeBuff ids the stage runs with; the buff texts (with
their parameters filled in) live once under `buffs`. It is derived from the game's
`ChallengeMazeConfig`, `ChallengeStoryMazeConfig`, `ChallengeBossMazeConfig` and `ChallengePeakConfig` families
(and the matching `Tierce` tables) plus `MazeBuff.json`; the per-stage monster tables it points into stay in the generated
`data/stage.json`. It lives in the repository because the engine catalog and the web stage picker must agree on the
same ids even when the generated data has not been rebuilt yet.
