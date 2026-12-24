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

`src/main/resources/data` is ignored by `.gitignore`, with a few exceptions. The generator does not produce
`enemy_skills.json` at all; the other hand-maintained inputs must not be overwritten.

| file | why it is source |
|---|---|
| `enemy_skills.json` | legacy guessed enemy actions, never written by the generator; sourced moves live in `game/enemy_kits.json` |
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
records the round limit the game's table states and the stage effects it runs with. Effects are named by
project-internal keys, never by a game's buff number: the key is the rule file's name under
`game/mode_buffs/<key>.json` when the effect is modelled in the trigger DSL, and its display text (with parameters
filled in) always lives under `effects` in the catalog. It is derived from the game's
`ChallengeMazeConfig`, `ChallengeStoryMazeConfig`, `ChallengeBossMazeConfig` and `ChallengePeakConfig` families
(and the matching `Tierce` tables) plus `MazeBuff.json`; the per-stage monster tables it points into stay in the generated
`data/stage.json`. It lives in the repository because the engine catalog and the web stage picker must agree on the
same ids even when the generated data has not been rebuilt yet.

### stage effects (`game/mode_buffs/`)

Each modelled stage effect is a bare JSON array of trigger-DSL rules, the same vocabulary as
`game/characters/<cid>.json` (see `TRIGGER.md`). Rules are battle-wide: an `ALL` stage table is asked once per event
(after the party and warehouse listeners) with the first living ally as its rule owner, and `ROUND_START` marks the
beginning of each round (round 1 included; extra turns do not advance the round). A key with no rule file is display
text only; the catalog marks which effects are modelled.

### enemy HP scaling

An enemy's max HP follows the full game chain:
`HPBase × HardLevelGroup.HPRatio × MonsterConfig.HPModifyRatio × elite-group HPRatio × Σ PhaseMaxHPRatio`.
`generate_enemy_scaling.py`, kept beside the main generator, merges `EliteGroup` and `InfiniteEliteGroup`
into `data/elite_groups.json`, resolves each monster's per-phase `CharacterPhaseConfig.PhaseMaxHPRatio`
into `data/monster_phase_hp.json`, and adds the per-wave `elite_groups` from
`StageInfiniteGroup → StageInfiniteMonsterGroup` to `data/stage.json` where those wave lists match the stage's
`MonsterList`. The engine has no phase-transition state machine yet; an enemy's max HP is the sum of all its
phase bars. A dynamic `PhaseMaxHPRatio` that reads a `SkillParam` uses the monster's
`OverrideSkillParams` value when one exists (`-1` keeps that base slot). For example, the level-120 king's
third-phase ratio is 2.35, not the 2.222222 in the base skill table.

### enemy action kits (`game/enemy_kits.json`)

`game/enemy_kits.json` is the hand-authored action layer for monsters whose skills have been read
from `MonsterSkillConfig`, the named ability tasks and the raw character config. A kit lists
`moves` and the `rotation` the reference battle policy tries on normal turns. Each move carries
its real skill id, trigger key, element, damage type, share, hit or pack counts, formation
(`sweep` for a three-target sweep from one edge, `packet_multipliers` for unequal packs), and
`guessed: false`. This is an action layer, not a complete monster model: conditional AI, phases,
debuffs, summons and death triggers are only present where their kits say so. The load-once
loader fails loudly on a missing or malformed file and falls back to the legacy `COMMON` attack
for monsters without a kit.
