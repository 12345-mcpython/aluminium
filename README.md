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

An enemy's HP follows the full game chain:
`HPBase × HardLevelGroup.HPRatio × MonsterConfig.HPModifyRatio × elite-group HPRatio × PhaseMaxHPRatio`.
`generate_enemy_scaling.py`, kept beside the main generator, merges `EliteGroup` and `InfiniteEliteGroup`
into `data/elite_groups.json`, resolves each monster's per-phase `CharacterPhaseConfig.PhaseMaxHPRatio`
into `data/monster_phase_hp.json`, and adds the per-wave `elite_groups` from
`StageInfiniteGroup → StageInfiniteMonsterGroup` to `data/stage.json` where those wave lists match the stage's
`MonsterList`. A dynamic `PhaseMaxHPRatio` that reads a `SkillParam` uses the monster's
`OverrideSkillParams` value when one exists (`-1` keeps that base slot). For example, the level-120 king's
third-phase ratio is 2.35, not the 2.222222 in the base skill table.

Each `PhaseMaxHPRatio` entry is the ceiling of one HP bar: the scaled base HP times that entry. The enemy
starts on the first bar; `Enemy.getMaxHp()` / `getCurrentHp()` read the bar that is current.
`Enemy.getHpBarCount()` / `getHpBarIndex()` expose the bar shape. A hit that empties a non-final bar is
clamped to the remainder of that bar (the excess neither carries into the next bar nor opens more than one
bar); the next bar becomes current at its own ceiling and is filled, and the enemy stays alive. Emptying the
final bar is the ordinary death. `ENEMY_PHASE_CHANGED` is fired for a non-final bar change with both actor
and target set to the enemy and `amount` equal to the one-based number of the new current bar. The HEALTH
attribute's base moves to the new bar's ceiling, so max-HP modifiers keep applying to every bar. An `hpFloor`
lock runs first, so a locked bar is not advanced by a blow it kept from emptying.

### 贪饕侵蚀 (gluttony HP)

`game/stage_invasions.json` is the checked-in snapshot of `StageMonsterInvasionParam` (invasion levels 1–4) and
the 33 `StageInvasionConfig` stage bindings. `StageFactory.load` gives a wave monster the five parameters of
its stage's invasion level only when its id is on that stage's `MonsterInvasionList`; an id absent from the
static wave (for example a script-spawned monster) is never guessed, and there is no "whole stage" fallback.
The source has no level-1 stage binding, but level 1 is authored and implemented. `EnemyFactory.create` always
installs 贪欢的神颅 (`503501202`)'s own `MCommon_Gluttony_Unique` rule, independent of stage invasion: its
overridden parameters are `[0.77, 1, 1, 3, 1]` and it runs only on phase 2 (the second of its three HP bars).

`Enemy.installGluttony(params, activePhase)` / `hasGluttony()` / `getGluttony()` expose the state.
`GluttonyHp` models the observable HP: before the first trigger there is only ordinary damage; the first mortal
hit rescales the current ceiling by `MaxHPRatio` (single bar) or `MaxHPRatioForMultHP` (multi-bar, including
ratios above 1) and refills. After that, damaging hits lose their main damage plus a converted loss
`min(D*c, H*c/(1+c))`, and `DirtyHPRatio` grows by that converted loss over the current Max HP (`c` is the
normal or Elation conversion coefficient). Reaching `KillThresh` releases the lock immediately, so the next
mortal hit takes the ordinary death path. A mortal hit below the threshold is stopped and refilled without
charging progress. See `GluttonyHp` and `DamageService.settleUnderGluttony` for the exact damage-path hooks;
`HSR.md` §9 records the source values and the capture-verified arithmetic.

The model does not reproduce the task graph's visuals, inserted boss action/extra turns, the delayed full-heal
window at 1 HP, or the interruption of the remaining hits of a multi-hit cast on level 2+. It also lacks the
`Modifier_ChallengePeakBattle_BaseAbility_Plugins_0032_02` state that makes a normal attack count as Elation in
one Unique branch. Other boss-specific scripts around the bars remain unmodelled (for example `WaveTransition`
sequences and shared-HP groups), and there is no generic "lock at a fraction, then transition" trigger.
`Enemy.setPhaseSkill` / `activeSkill()` is a separate threshold-gated skill table; it reads the ratio of whichever
bar is current. Multiple toughness bars (`stanceCount`) remain a separate mechanic and are not HP bars.

### enemy action kits (`game/enemy_kits.json`)

`game/enemy_kits.json` is the hand-authored action layer for monsters whose skills have been read
from `MonsterSkillConfig`, the named ability tasks and the raw character config. A kit lists
`moves` and the `rotation` the reference battle policy tries on normal turns. Each move carries
its real skill id, trigger key, element, damage type, share, hit or pack counts, formation
(`sweep` for a three-target sweep from one edge, `packet_multipliers` for unequal packs), and
`guessed: false`. A raw row with no damage task is an authored turn that still announces its
real cast, but has `non_damaging: true`, `multiplier: 0` and an action count (`hits`) of 1; it
reaches its owner's trigger rules without damage, toughness reduction, `ENEMY_HIT` or
`ENEMY_ATTACK`. A kit may also list `modes`, each with an `id`, a `while_at_least` map of the
monster's own resources and a `rotation`. The first mode whose resources all meet their
thresholds owns an independent action sequence; changing the active mode restarts that
sequence at its first entry, while no matching mode falls back to the kit's `rotation`.
A kit may also set `extra_actions_per_turn` (an optional non-negative integer; absent means 0): the
source's per-turn `OneMorePerTurn` allowance. The ordinary turn opens with that many extra actions and
`AutoPolicy` takes the next move from the same rotation/mode sequence. Each extra action is a real extra
turn (`EXTRA_TURN_STARTED` / `EXTRA_TURN_ENDED`; the clock and round do not advance and buff durations do not
tick), not a second cast inside the same turn. Only a real enemy skill cast - the path that fires
`ENEMY_SKILL_CAST` - earns one; a turn skipped without casting spends nothing and earns nothing. The next
ordinary turn resets the allowance to the quota, while an extra turn continues it, so a quota of N appends
at most N extra turns. `Enemy.getExtraActionsPerTurn()` / `getExtraActionsRemaining()` read the state.
No shipped kit sets this to a non-zero value yet: the per-monster source conditions (which skills add or
remove `OneMorePerTurn`, whether the AI sees `OneMore`, and the `AIFlag` branches that use it) are still
missing. The source AI is not universally "one normal plus one extra action": some monsters attach
`OneMorePerTurn` on entry, some only during a state, and some remove or restore it in specific skills.
This is an action layer, not a complete monster model: phases, debuffs, summons and death
triggers are only present where their kits say so. The load-once
loader fails loudly on a missing or malformed file and falls back to the legacy `COMMON` attack
for monsters without a kit.

### enemy-owned rules (`game/enemies/<monsterId>.json`)

An enemy can own a trigger table, in the same rule language as a character file. These
hand-written files live under `src/main/resources/game/enemies/`. They are objects of the form
`{ "schema": 1, "enemy": 2012010, "rules": [...] }`; optional `resources` are registered on
the monster. `EnemyFactory` loads the table once per monster id and `TriggerBus` delivers
battle events to it. A missing file is an empty table, while a malformed file fails loudly.
The reference policy still chooses actions from `enemy_kits.json` (its conditional `modes` or
fallback `rotation`): a rule table records the mechanics that happen around those actions,
not a replacement for their sequencing.

The owner is the monster, so `self` and owner-relative selectors/conditions read the monster's
camp. `all_allies`, `party`, `other_allies`, `ally_count`, `enemy_count` and `random_enemy`
mean the monster's side when the table belongs to an enemy. `scale: "self_attr:ATTACK"` reads
the monster's own attack. `from_skill_id` in an enemy rule is the real monster ability row
(for example `201201001`), not a player skill slot.

The monster events are `ENEMY_SKILL_CAST` (once before the hits), `ENEMY_HIT` (once after each
settled damage instance, with its victim as `target`) and `ENEMY_ATTACK` (once after a
connecting action, with its identity victims as `attack_hit_targets`). The first two carry
their `from_skill_id`. `random_enemies_without_state:<STATE>:<count>` selects up to `count`
distinct living opponents that do not already hold that named state. These hooks are what
let a rule say "per projectile" or "after this specific ability".

Current enemy-owned content is deliberately partial and states its gaps in each file.
`2012010` has its sourced skill 201201001 retarget/debuffs and the 烛花 deathrattle;
`2022050` and `2022051` apply their sourced electric-charge DOT after 狼餐;
`8003020` adds one fire-burn layer for every connected 咆哮之火 or 净炎之雨 projectile,
models 汲取炎华 and 熔聚 as non-damaging casts, accumulates up to three +30% ATK layers in
the ignited phase and clears the ignition, sign and attack layers on a sign-bearing break;
`2023030` adds its windshear layer after every connected hit from the three damaging moves,
with the sourced 3-turn duration and five-layer tick ceiling.
Enemy AI priorities, per-monster phase scripts, summoning, stance and many status interactions remain
unimplemented; each file's `_gaps` array records its own missing work.
