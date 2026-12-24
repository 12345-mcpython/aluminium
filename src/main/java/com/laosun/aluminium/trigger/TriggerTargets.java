package com.laosun.aluminium.trigger;

import com.laosun.aluminium.engine.port.BattlePort;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.enums.Path;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.trigger.TriggerTable.TriggerContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.laosun.aluminium.trigger.SelectorPrefix.*;

/**
 * Answers "which units does this effect reach?" -- the half of the trigger language that
 * turns an effect's {@code target} into combatants.
 *
 * <p><b>Why this is its own class.</b> A rule says what happens; a selector says to whom.
 * The two are independent enough that the same selector is read by dozens of ops
 * ({@code resolveTargets} alone has 21 callers), and the vocabulary that spells them --
 * plain names like {@code all_allies}, parameterised ones like {@code holder_of:同袍}, and
 * {@code cid:} / {@code allies_of_path:} -- is a language of its own, with its own reasons
 * for each spelling.
 *
 * <p><b>The selectors are a closed set on purpose.</b> An unrecognised target used to fall
 * back to "the rule's owner", so a typo behaved exactly like {@code self}: a wrong answer
 * that reports nothing. The set is checked at load time (see {@link TriggerValidator}), and
 * everything here assumes it already passed.
 *
 * <p>Note: Resolution needs a {@code Battle} for the group selectors -- "all enemies" is a
 * question about a camp, not about an effect -- while the single-target selectors answer
 * from the context alone. Both shapes live here because they share the vocabulary and the
 * {@code holder_of:} parsing that decides which one is being asked for.
 */
public final class TriggerTargets {

    private TriggerTargets() {
    }


    public static CanHit resolveTarget(EffectSpec effect, TriggerContext ctx) {
        return resolveSelector(normalizeTarget(effect), effect, ctx);
    }

    /**
     * Who an effect applies to, as a list, for the ops that can reach more than one party member.
     *
     * <p>{@code "all_allies"} (alias {@code "party"}) is what makes "all allies' ATK +X%" expressible.
     * It matters more than it looks: most buff talents in this game's data are party-wide, so without
     * this selector the trigger table would only cover self-buffs. It is resolved against
     * {@code Battle#allies} - the camp, <b>not</b> {@code characters} - so a player-side summon counts as
     * "our side" and receives the party buff too; and it therefore needs a battle, which the single-target
     * selectors do not.
     *
     * @param battle the running battle (may be {@code null} only when the selector is single-target)
     * @param effect the effect
     * @param ctx    the context
     * @return the entities the effect applies to (never empty for the single-target selectors)
     * @throws IllegalStateException when {@code all_allies} is used without a battle
     */
    public static List<CanHit> resolveTargets(BattlePort battle, EffectSpec effect, TriggerContext ctx) {
        List<CanHit> resolved = resolveTargetsUnfiltered(battle, effect, ctx);
        if (ctx.targetFilter().isEmpty()) {
            return resolved;
        }
        List<CanHit> filtered = new ArrayList<>();
        for (CanHit candidate : resolved) {
            if (candidate != null && ctx.passesTargetFilter(candidate)) {
                filtered.add(candidate);
            }
        }
        return List.copyOf(filtered);
    }

    /**
     * The same resolution, for a selector that is not the effect's own {@code target}
     * ({@code cast_target},) - one switch, so the two spellings cannot drift apart.
     *
     * @param selector the selector token (already lower-cased and trimmed)
     *                 "to Hyacine (风堇)...": a selector that names a character by cid.
     */
    static CanHit resolveSelector(String selector, EffectSpec effect, TriggerContext ctx) {
        if (selector.startsWith(ALLY_CID_PREFIX)) {
            int cid = Integer.parseInt(selector.substring(ALLY_CID_PREFIX.length()).trim());
            return require(allyWithCid(ctx, cid), selector, ctx);
        }
        if (selector.startsWith(SelectorPrefix.RANDOM_ALLY_OF_PATH_PREFIX)) {
            return randomAllyOfPath(ctx, selector);
        }
        return switch (selector) {
            // The teammate who actually entered the fight (by their technique or a map basic attack). At a
            // BATTLE_START this is the holder a technique mark lands on, even when another teammate cast it.
            case "entrant" -> require(livingEntrant(ctx), "entrant", ctx);
            case "self" -> ctx.owner();
            case "target" -> require(ctx.target(), "target", ctx);
            case "attacker" -> require(ctx.actor(), "attacker", ctx);
            // Note: `actor` is the same unit as `attacker`, under the name the CONDITION language and the event
            // vocabulary already use (`actor == self`, "the event's actor"). It was missing here, so an op could read
            // the actor in its conditions but had no way to ADDRESS it - which is why 1503's extra-turn reward ("that
            // extra turn begins: the ARCHETYPE gains 30") could not be written even though EXTRA_TURN_STARTED fires
            // with exactly that unit as its actor.
            case "actor" -> require(ctx.actor(), "actor", ctx);
            // "使【无量忿怒】倒计时行动延后 15%" (1507 Eidolon 1): the countdown a rule owner PLACED is a real unit
            // on the action order; START_COUNTDOWN created it and COUNTDOWN_TURN watched it expire, but nothing could
            // act on it until this selector.
            case "countdown" -> require(theCountdown(ctx), "countdown", ctx);
            case "summon" -> requireSummon(ctx);
            // "the rule-level pick": one unit chosen once per firing, shared by every effect that names it.
            case "pick" -> require(
                    ctx.battle() == null ? null : ctx.battle().currentRulePick(), "pick", ctx);
            // "randomly 1 enemy target": the roll is the battle's own seeded one, so the same seed picks the
            // same unit -- and the judge can therefore pin both determinism and genuine variation.
            // "our next other target to act"(cone 21025): the unit that will act after this one, walking the
            // queue forward and wrapping, skipping the other side and the owner itself. The text says
            // "next to act" -- the NEXT to act, not the party's first ally (which would be the one who just
            // acted). Read from the queue; the head alone is not enough (measured: peekNext() can be the
            // acting unit itself).
            case "next_ally" -> require(nextAllyToAct(ctx), "next_ally", ctx);
            // "first place in the party"(relic 31): the FIRST CHARACTER of the party, in party order -- read from
            // battle.characters, not battle.allies (summons are appended to that one).
            case "party_first" -> require(partyFirst(ctx), "party_first", ctx);
            case "random_ally_below_half_energy" ->
                    require(randomAllyBelowHalfEnergy(ctx), "random_ally_below_half_energy", ctx);
            case TriggerVocabulary.TARGET_RANDOM_ALLY ->
                    require(randomAlly(ctx), TriggerVocabulary.TARGET_RANDOM_ALLY, ctx);
            // The enemy that entered with the current wave: a commanded cast needs ONE aim, and `wave_monsters` is the set.
            // Fails loudly on an empty wave -- an aim that resolves to nobody is the silence this engine refuses.
            case "wave_monster" -> require(
                    ctx.battle() == null || ctx.battle().waveMonsters().isEmpty()
                            ? null
                            : ctx.battle().waveMonsters().getFirst(),
                    "wave_monster", ctx);
            case TriggerVocabulary.TARGET_RANDOM_HIT_ENEMY ->
                    require(randomHitEnemy(ctx), TriggerVocabulary.TARGET_RANDOM_HIT_ENEMY, ctx);
            // Among the LIVING units this attack hit first ("优先选择本次【冰海潜游式】的主目标及其相邻目标"), falling back
            // to any living opponent when the whole hit set is already down.
            case TriggerVocabulary.TARGET_RANDOM_HIT_ENEMY_ELSE_RANDOM_ENEMY ->
                    require(randomHitEnemyElseRandomEnemy(ctx),
                            TriggerVocabulary.TARGET_RANDOM_HIT_ENEMY_ELSE_RANDOM_ENEMY, ctx);
            // Among the units this attack hit, the one with the highest CURRENT HP.
            case "highest_hp_attack_hit" -> require(highestHitTarget(ctx), "highest_hp_attack_hit", ctx);
            // Seele (1102) current Skill: among the attack's hit enemies that are alive and at or below
            // half HP, the one with the lowest CURRENT HP; if every qualifying hit enemy died (or no hit
            // enemy is alive below half), fall back to the living enemy with the lowest current HP.
            case "lowest_hp_attack_hit_below_half_else_lowest_hp_enemy" -> require(lowestHalfHitTargetElseLowestHp(ctx),
                    "lowest_hp_attack_hit_below_half_else_lowest_hp_enemy", ctx);
            // The fallback: "if the target is defeated ..., launch it at a random single enemy". The preferred target
            // is the trigger's own, and CanHit has a real "defeated" flag orthogonal to invulnerability (CanHit:88-90),
            // so a dead preferred target -- and only that -- falls through to the battle's seeded random opponent.
            case "target_else_random_enemy" -> {
                CanHit preferred = ctx.target();
                yield preferred != null && !preferred.isDeath()
                        ? preferred
                        : require(ctx.battle() == null ? null
                        : ctx.battle().randomOpponent(ctx.owner()), "target_else_random_enemy", ctx);
            }
            case TriggerVocabulary.TARGET_RANDOM_ENEMY -> {
                // 「本次伤害**优先选择**韧性值大于0且有火属性弱点的目标」 (1222's talent, 星魂 6 and 行迹 遗爇): a preference
                // narrows the draw but must never EMPTY it. With no candidate satisfying it, the sentence still says the
                // attack lands somewhere - hence the fallback to the whole side, which is the one difference between this
                // and a `target_when` filter.
                CanHit preferred = preferredRandomEnemy(ctx);
                // ⚠ The draw answers NULL when the other side is already empty, and that is a battlefield STATE, not an
                // authoring mistake: 「随后造成 5 次伤害，每次对随机单体」 (1511's Ultimate) can spend its last repetition on
                // a side it just cleared. It used to go through `require(...)`, which threw "this event has no such party"
                // mid-settlement - measured, the first rider killed the only enemy and the second one aborted the cast.
                // Note: Still loud when there is NO battle at all; that one is an engine fault.
                if (ctx.battle() == null) {
                    throw new IllegalStateException(
                            "Effect targets \"" + TriggerVocabulary.TARGET_RANDOM_ENEMY
                                    + "\" but this event carries no battle to draw from");
                }
                yield preferred != null ? preferred : ctx.battle().randomOpponent(ctx.owner());
            }
            // 「对陷入【负债证明】状态下的敌方单体造成…」 (1112 托帕&账账): a random enemy HOLDING the state named by `require_state`,
            // not just any enemy. `random_enemy` draws from the whole side and would hit a target the sentence excludes - the
            // "wrong number with no symptom" this project refuses - so it gets its own spelling. Nobody holding it => no target.
            case "random_enemy_with_state" -> randomEnemyWithState(ctx, effect);
            // 「优先攻击指定敌方单体」 (1404's next Godslayer): prefer the enemy HOLDING the state named by
            // `require_state`; when nobody does (never marked, or the last holder is dead) fall back to the first
            // living opponent - the same aim a commanded cast with no `cast_target` already takes.
            case "enemy_with_state_else_first_enemy" -> {
                CanHit holder = randomEnemyWithState(ctx, effect);
                yield holder != null ? holder
                        : require(firstLivingOpponent(ctx), "enemy_with_state_else_first_enemy", ctx);
            }
            case "random_adjacent_enemy" ->
                    require(ctx.battle() == null ? null : ctx.battle().randomAdjacentEnemy(ctx.target()),
                            "random_adjacent_enemy", ctx);
            // "the enemy target with the highest HP" - ALL of the opponents, not the ones this attack happened to hit.
            // Reader: 1506 Silver Wolf LV.999's 【超超超大剑】 - 「对生命值最高的敌方目标额外造成…真实伤害」 - which fires from a
            // Skill-Point event that carries no hit set at all, so `highest_hp_attack_hit` (same pool as
            // `random_hit_enemy`) cannot answer it. The pair is exactly like `random_hit_enemy` / `random_enemy`.
            case "highest_hp_enemy" -> require(highestHpEnemy(ctx), "highest_hp_enemy", ctx);
            // 「若不存在【饲饵】…生命值最低的敌方单体」 (1504's Skill and Bait hand-over): the living opponent with the
            // lowest CURRENT HP, the counterpart of `lowest_hp_ally`.
            case "lowest_hp_enemy" -> require(lowestHpEnemy(ctx), "lowest_hp_enemy", ctx);
            // "the character holding [同袍]": the single-target path asks the same question the list path does, and a
            // single-target op has to name ONE unit -- so "nobody holds it" surfaces through `require`'s message
            // rather than silently applying to nobody (the list path's empty answer is documented on the prefix).
            default -> {
                if (selector.startsWith(SelectorPrefix.HOLDER_OF_PREFIX)) {
                    List<CanHit> holders = holderOf(ctx.battle(), selector, ctx);
                    yield require(holders.isEmpty() ? null : holders.getFirst(), selector, ctx);
                }
                // 「叠加给场上存活的【烬煨】层数最低的敌人」 (1218 Jiaoqiu's Eidolon 6): ONE enemy, picked by a counter rather than
                // by health — the counterpart of `lowest_hp_ally`, which is our side and reads HP. Ties keep roster order.
                if (selector.startsWith(SelectorPrefix.HIGHEST_STACKS_ENEMY_PREFIX)) {
                    String state = selector.substring(SelectorPrefix.HIGHEST_STACKS_ENEMY_PREFIX.length()).trim();
                    yield require(highestStackedEnemy(ctx, state), selector, ctx);
                }
                if (selector.startsWith(SelectorPrefix.LOWEST_STACKS_ENEMY_PREFIX)) {
                    String state = selector.substring(SelectorPrefix.LOWEST_STACKS_ENEMY_PREFIX.length()).trim();
                    yield require(lowestStackedEnemy(ctx, state), selector, ctx);
                }
                throw new IllegalStateException(
                        "Effect names the target selector '" + selector + "', which can reach several units: it needs "
                                + "an op that takes a list, not one that resolves a single target");
            }
        };
    }

    static List<CanHit> resolveTargetsUnfiltered(BattlePort battle, EffectSpec effect, TriggerContext ctx) {
        String written = effect.getTarget() == null ? "" : effect.getTarget().trim();
        if (written.startsWith(RANDOM_ENEMIES_WITHOUT_STATE_PREFIX)) {
            if (battle == null) {
                throw new IllegalStateException(
                        "Effect targets \"" + written + "\" but no battle was supplied to read the opposing side");
            }
            String arguments = written.substring(RANDOM_ENEMIES_WITHOUT_STATE_PREFIX.length());
            int lastColon = arguments.lastIndexOf(':');
            if (lastColon <= 0 || lastColon == arguments.length() - 1) {
                throw new IllegalStateException(
                        "Effect targets \"" + written + "\"; the spelling is \""
                                + RANDOM_ENEMIES_WITHOUT_STATE_PREFIX + "<STATE>:<count>\"");
            }
            String excludedState = arguments.substring(0, lastColon).trim();
            int count;
            try {
                count = Integer.parseInt(arguments.substring(lastColon + 1).trim());
            } catch (NumberFormatException e) {
                throw new IllegalStateException(
                        "Effect targets \"" + written + "\" with a non-numeric count");
            }
            if (excludedState.isEmpty() || count < 1) {
                throw new IllegalStateException(
                        "Effect targets \"" + written + "\"; name a state and a positive count");
            }
            List<CanHit> candidates = new ArrayList<>();
            for (CanHit candidate : battle.getOpponents(ctx.owner())) {
                if (candidate != null && !candidate.isDeath() && !candidate.isUntargetable()
                        && !candidate.getBuffManager().hasState(excludedState)) {
                    candidates.add(candidate);
                }
            }
            java.util.Random random = battle.getRng();
            if (random != null) {
                java.util.Collections.shuffle(candidates, random);
            }
            return List.copyOf(candidates.subList(0, Math.min(count, candidates.size())));
        }
        String selector = normalizeTarget(effect);
        if (selector.startsWith(ENEMIES_WITH_STATE_PREFIX)) {
            // "对所有被标上【反击标记】的敌方目标…": the enemy side, filtered by a STATE. Reader: 1107 Clara's Skill.
            // An empty result is a real answer here (nobody is marked), so this does not throw the way a single-target
            // selector does.
            if (battle == null) {
                throw new IllegalStateException(
                        "Effect targets \"" + selector + "\" but no battle was supplied to read the enemy side");
            }
            String state = selector.substring(ENEMIES_WITH_STATE_PREFIX.length()).trim();
            if (state.isEmpty()) {
                throw new IllegalStateException(
                        "Effect targets \"" + selector + "\", which names no state; the spelling is "
                                + "\"" + ENEMIES_WITH_STATE_PREFIX + "<STATE>\"");
            }
            List<CanHit> marked = new java.util.ArrayList<>();
            for (CanHit enemy : battle.enemies()) {
                if (enemy.getBuffManager().hasState(state)) {
                    marked.add(enemy);
                }
            }
            return List.copyOf(marked);
        }
        if (selector.startsWith(SelectorPrefix.HOLDER_OF_PREFIX)) {
            return holderOf(battle, effect.getTarget(), ctx);
        }
        if (selector.startsWith(ALLIES_OF_PATH_EXCEPT_PREFIX)) {
            // Note: Before the plain `allies_of_path:` branch below, which would otherwise read this spelling's path
            // out of the middle of the exclusion list.
            return List.copyOf(alliesOfPathExcept(selector, ctx));
        }
        switch (selector) {
            case "entrant" -> {
                CanHit entrant = livingEntrant(ctx);
                return entrant == null ? List.of() : List.of(entrant);
            }
            case "wave_monsters" -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"wave_monsters\" but no battle was supplied to read the current wave");
                }
                return battle.waveMonsters();
            }
            case "allies_with_summons" -> {
                // 「若目标拥有召唤物」 (light cone 23051): every living ally of ours that OWNS at least one memosprite.
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"allies_with_summons\" but no battle was supplied to read the summons");
                }
                java.util.List<CanHit> owners = new ArrayList<>();
                for (CanHit ally : battle.allies()) {
                    if (!ally.isDeath() && !battle.summonsOf(ally).isEmpty()) {
                        owners.add(ally);
                    }
                }
                return java.util.List.copyOf(owners);
            }
            case "other_map_attackers" -> {
                // 「另一位开战的队友」 (light cone 23050): our units that declared a map attack before the battle, minus the
                // rule owner. An empty list is an ordinary answer (nobody triggered it, or the wearer did).
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"other_map_attackers\" but no battle was supplied to read the declarations");
                }
                java.util.List<CanHit> starters = new ArrayList<>();
                for (CanHit attacker : battle.battleStarters()) {
                    if (attacker != ctx.owner() && !attacker.isDeath()) {
                        starters.add(attacker);
                    }
                }
                return java.util.List.copyOf(starters);
            }
            case "first_other_map_attacker" -> {
                // 「另一位开战的队友」 with a one-teammate cap (1321 The Dahlia's Dance Partner pairing; its raw
                // ability uses MaxNumber=1). The plural selector above is deliberately left untouched for the light
                // cone that wants every declared starter. Nobody is an ordinary answer, not an error.
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"first_other_map_attacker\" but no battle was supplied to read the declarations");
                }
                for (CanHit attacker : battle.battleStarters()) {
                    if (attacker != ctx.owner() && !attacker.isDeath()) {
                        return java.util.List.of(attacker);
                    }
                }
                return List.of();
            }
            case "highest_break_effect_ally" -> {
                // 「击破特攻最高的队友」 (the same cone, fallback branch): the living other ally with the highest
                // BREAKING_EFFECT; ties keep roster order. No other ally is an empty answer, not an error.
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"highest_break_effect_ally\" but no battle was supplied to read the party");
                }
                CanHit best = null;
                double bestShare = Double.NEGATIVE_INFINITY;
                for (CanHit ally : battle.allies()) {
                    if (ally == ctx.owner() || ally.isDeath()) {
                        continue;
                    }
                    double share = ally.getAttribute(AttributeType.BREAKING_EFFECT).get();
                    if (share > bestShare) {
                        best = ally;
                        bestShare = share;
                    }
                }
                return best == null ? java.util.List.of() : java.util.List.of(best);
            }
            case "all_summons" -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"all_summons\" but no battle was supplied to take the summons from");
                }
                // EVERY memosprite on our side, not just the rule owner's: the clause is "raise the CRIT DMG of all of our memosprites", and `summonsOf` is keyed
                // by master -- so each of our characters is asked. `all_allies` answers "who is on that side" the same way.
                List<CanHit> everySummon = new ArrayList<>();
                for (com.laosun.aluminium.entity.Character ally : battle.characters()) {
                    everySummon.addAll(battle.summonsOf(ally));
                }
                return List.copyOf(everySummon);
            }
            case "all_hit_enemies" -> {
                // The frozen hit set of ATTACK_FINISHED: exactly the enemies this attack struck. Reader: 1103
                // Serval's Skill shock ("the enemy target(s) hit"), where the blast's neighbours are in the set too.
                return ctx.attackHitTargets().isEmpty() ? List.of() : List.copyOf(ctx.attackHitTargets());
            }
            case "other_hit_enemies" -> {
                // "同时对其**相邻目标**造成…": the hit set minus the unit the cast was aimed at, so a Blast does not pay
                // its main target twice (once as the main target, once as a "neighbour").
                java.util.List<com.laosun.aluminium.entity.CanHit> hit =
                        ctx.attackHitTargets().stream().filter(unit -> unit != null && !unit.isDeath()).toList();
                com.laosun.aluminium.entity.CanHit aimed = ctx.target();
                java.util.List<com.laosun.aluminium.entity.CanHit> others = hit.stream()
                        .filter(unit -> unit != aimed).toList();
                return others.isEmpty() ? java.util.List.of() : java.util.List.copyOf(others);
            }
            case "random_hit_enemy" -> {
                // "对随机 1 个**命中目标**追加…" (1502 爻光's talent): the choice is made INSIDE the set the attack struck,
                // not among every living enemy - `random_enemy` would be able to pick a unit this attack never touched.
                java.util.List<com.laosun.aluminium.entity.CanHit> hit =
                        ctx.attackHitTargets().stream().filter(unit -> unit != null && !unit.isDeath()).toList();
                if (hit.isEmpty()) {
                    return List.of();
                }
                java.util.Random rng = battle == null ? null : battle.getRng();
                return List.of(hit.get(rng == null ? 0 : rng.nextInt(hit.size())));
            }
            case "all_allies_lost_hp_this_action" -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets the allies that lost HP, but no battle was supplied to read that set");
                }
                return battle.lostHpThisAction();
            }
            case "all_allies_lethally_hit_this_action" -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"all_allies_lethally_hit_this_action\" but no battle was supplied to read its lethal set");
                }
                return battle.lethallyHitThisAction();
            }
        }

        if (TriggerVocabulary.TARGET_ALL_ALLIES.contains(selector) || TriggerVocabulary.TARGET_OTHER_ALLIES.equals(selector)) {
            if (battle == null) {
                throw new IllegalStateException(
                        "Effect targets \"" + selector
                                + "\" but no battle was supplied to take the party from");
            }
            List<CanHit> party = new ArrayList<>();
            // "Allies" is the rule owner's camp. Character and stage rules keep reading the
            // player roster; an enemy-owned rule reads the monster roster, including enemy
            // summons. This is what lets a deathrattle say "other allies" without naming a cid.
            List<CanHit> ownCamp = ctx.owner() != null
                    && ctx.owner().getCamp() == com.laosun.aluminium.enums.Camp.ENEMY
                    ? battle.enemies() : battle.allies();
            for (CanHit ally : ownCamp) {
                // `other_allies` is the same camp minus the rule's owner ("other than oneself"); the order is the
                // roster's either way, so a group effect reaches units in a stable order.
                if (TriggerVocabulary.TARGET_OTHER_ALLIES.equals(selector) && ally == ctx.owner()) {
                    continue;
                }
                party.add(ally);
            }
            return List.copyOf(party);
        }
        if (selector.startsWith(ALLIES_OF_PATH_PREFIX)) {
            // ALL of them, not the first (reader: 1141518 "raise the ATK of all 'Erudition' path characters..."): the sentence says "all", so the answer is the
            // whole path in roster order. Note: An unknown path name is a refused SPELLING, not an empty answer -- the validation refuses it at load, and this mirrors that.
            String rest = selector.substring(ALLIES_OF_PATH_PREFIX.length()).trim();
            Path wanted = pathNamed(rest);
            if (wanted == null) {
                throw new IllegalStateException("Effect targets \"" + selector + "\" but \"" + rest
                        + "\" is not a path (write its Chinese name, or the enum's)");
            }
            if (battle == null) {
                throw new IllegalStateException(
                        "Effect targets \"" + selector + "\" but no battle was supplied to take the party from");
            }
            List<CanHit> ofPath = new ArrayList<>();
            for (CanHit ally : battle.allies()) {
                if (ally instanceof com.laosun.aluminium.entity.Character character && character.getPath() == wanted) {
                    ofPath.add(ally);
                }
            }
            return List.copyOf(ofPath);
        }
        if (selector.startsWith(ALLY_CID_PREFIX)) {
            // "grant Hyacine (风堇) ...": a selector that NAMES a character is handled HERE, in the plural path, because absence is not an error --
            // it is a battle that does not contain that character, and the clause simply does nothing. The singular path's convention is the opposite (it throws), which is why
            // this must not be left to it. Same shape as `lowest_hp_ally` just below.
            int cid = Integer.parseInt(selector.substring(ALLY_CID_PREFIX.length()).trim());
            CanHit named = allyWithCid(ctx, cid);
            return named == null ? List.of() : List.of(named);
        }
        switch (selector) {
            // 「对陷入【负债证明】状态下的敌方单体造成…」 (1112 托帕&账账's 账账): the pool is the enemies HOLDING the state named by
            // `require_state`, so an empty pool is an EMPTY resolution - the op then does nothing, which is what the sentence says.
            // It must not go through the singular path, whose convention is to throw when there is no answer.
            case "random_enemy_with_state" -> {
                CanHit holder = randomEnemyWithState(ctx, effect);
                return holder == null ? List.<CanHit>of() : List.<CanHit>of(holder);
            }
            case "enemy_with_state_else_first_enemy" -> {
                CanHit holder = randomEnemyWithState(ctx, effect);
                if (holder == null) holder = firstLivingOpponent(ctx);
                return holder == null ? List.<CanHit>of() : List.<CanHit>of(holder);
            }
            case TriggerVocabulary.TARGET_LOWEST_HP_ALLY -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"" + TriggerVocabulary.TARGET_LOWEST_HP_ALLY
                                    + "\" but no battle was supplied to read the party's health from");
                }
                CanHit lowest = null;
                double lowestShare = Double.MAX_VALUE;
                for (CanHit ally : battle.allies()) {
                    if (ally == null || ally.isDeath() || !(ally.getMaxHp() > 0)) {
                        continue;                       // a corpse, or a unit with no health bar, has no share
                    }
                    double share = ally.getCurrentHp() / ally.getMaxHp();
                    // Strictly less than: a tie keeps the EARLIER unit, so the answer is the party order's, not luck.
                    if (share < lowestShare) {
                        lowestShare = share;
                        lowest = ally;
                    }
                }
                return lowest == null ? List.of() : List.of(lowest);
            }
            case TriggerVocabulary.TARGET_LOWEST_SHIELD_ALLY -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"" + TriggerVocabulary.TARGET_LOWEST_SHIELD_ALLY
                                    + "\" but no battle was supplied to read the party's shields from");
                }
                CanHit weakest = null;
                double least = Double.POSITIVE_INFINITY;
                for (CanHit ally : battle.allies()) {
                    if (ally == null || ally.isDeath()
                            || (ally instanceof com.laosun.aluminium.entity.Summon summon && summon.isPanelLess())) {
                        continue;
                    }
                    double shield = ally.getShield();
                    // Strictly less: a tie keeps the earlier unit, so the answer is roster order's, not luck.
                    if (shield < least) {
                        least = shield;
                        weakest = ally;
                    }
                }
                return weakest == null ? List.of() : List.of(weakest);
            }
            case TriggerVocabulary.TARGET_ALL_ENEMIES -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"" + TriggerVocabulary.TARGET_ALL_ENEMIES
                                    + "\" but no battle was supplied to take the opposing camp from");
                }
                // `getOpponents` is the one predicate for "the other side" (it also answers correctly for an enemy
                // owner), and it does not filter the dead -- the op does, because only the op knows whether a dead
                // unit is something it can act on.
                return List.copyOf(battle.getOpponents(ctx.owner()));
                // `getOpponents` is the one predicate for "the other side" (it also answers correctly for an enemy
                // owner), and it does not filter the dead -- the op does, because only the op knows whether a dead
                // unit is something it can act on.
            }
            // 「使指定敌方目标的**相邻目标**也陷入…」 (1109 Hook's Eidolon 4): BOTH neighbours, in roster order -- the
            // list twin of `random_adjacent_enemy`, which is one unit chosen from the same pair. A centre with no living
            // neighbour answers an empty list, and the ops that take a list then do nothing (the honest reading).
            case "adjacent_enemies" -> {
                if (battle == null || ctx.target() == null) {
                    return List.of();
                }
                return battle.adjacentEnemies(ctx.target());
            }
            // 「召唤物造成伤害时无视目标 40% 的防御力」 (1313 Sunday Eidolon 1): the CHOSEN ally summon ALONE, which
            // `target_and_summon` cannot say (it hands over the pair) and `summon` cannot either (that one is the rule
            // owner own memosprite). Empty when the ally has none - the clause simply does not apply.
            case "target_summon" -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"target_summon\" but no battle was supplied to look for that unit summons");
                }
                CanHit chosen = require(ctx.target(), "target_summon", ctx);
                return List.copyOf(battle.summonsOf(chosen));
            }
            // The mirror of `target_summon`: the unit that SUMMONED the chosen one - "that target's 忆师" (8007/8008 Eidolon 1:
            // 「…【迷迷的声援】的效果对该目标的忆灵/忆师也生效」). Nothing else can name it: `summon` is the rule owner's OWN
            // memosprite and `target` is the memosprite itself. A chosen unit that is not a memosprite, or a hand-built one with
            // no master, answers an EMPTY list - the clause simply does not apply, the convention `target_summon` follows.
            // Note: needs no battle: the master link lives on the summon itself (Summon.master).
            case "target_master" -> {
                CanHit chosen = require(ctx.target(), "target_master", ctx);
                if (!(chosen instanceof com.laosun.aluminium.entity.Summon memosprite)) {
                    return List.of();
                }
                CanHit master = memosprite.getMaster();
                return master == null ? List.of() : List.of(master);
            }
            case TriggerVocabulary.TARGET_AND_SUMMON -> {
                if (battle == null) {
                    throw new IllegalStateException(
                            "Effect targets \"" + TriggerVocabulary.TARGET_AND_SUMMON
                                    + "\" but no battle was supplied to look for that unit's summon");
                }
                CanHit chosen = require(ctx.target(), TriggerVocabulary.TARGET_AND_SUMMON, ctx);
                List<CanHit> pair = new ArrayList<>();
                pair.add(chosen);
                // `summonsOf` is the one predicate for "the summons this unit owns" (it already drops the dead ones),
                // so "and their summon" means the same thing here as it does for the `summon` selector.
                pair.addAll(battle.summonsOf(chosen));
                return List.copyOf(pair);
            }

            // "randomly 1 of ... our other targets whose current energy percentage is below 50%" (light cone 21021): this selector may
            // legitimately have NO candidate (the wearer is excluded, and everyone else may be full), and then the
            // clause does nothing. Note: Same shape as lowest_hp_ally just above -- empty list, not an error.
            // Note: Only THIS name is allowed to be empty: every other selector still goes through require(), so a
            // misspelling keeps failing loudly.
            case "random_ally_below_half_energy" -> {
                CanHit one = randomAllyBelowHalfEnergy(ctx);
                return one == null ? List.of() : List.of(one);
            }
        }
        CanHit single = resolveTarget(effect, ctx);
        // A single-target selector may legitimately answer "nobody": `random_enemy` on a side that is already empty
        // (1511's last rider hits a battlefield it just cleared). An empty list is that answer; `List.of(null)` would be
        // an NPE dressed as a bug report.
        return single == null ? List.of() : List.of(single);
    }

    /**
     * Normalises a selector token written outside an {@link EffectSpec} (the rule-level {@code pick}) the same way the
     * effect target is normalised: trimmed and lower-cased.
     */
    static String normalizeSelector(String selector) {
        return selector == null ? "" : selector.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeTarget(EffectSpec effect) {
        // `target` lives on the effect as an optional selector; absent means "self".
        return effect.getTarget() == null ? "self" : effect.getTarget().trim().toLowerCase(Locale.ROOT);
    }

    /**
     * The party member whose cid is this one, or {@code null} when nobody matches.
     * The party member whose cid is this one, or {@code null} when nobody matches.
     * The path a selector names, or {@code null} if it names none. Both spellings are accepted because the selector arrives lowercased: the Chinese name through
     * {@link Path#fromNameOrNull}, the enum's own through {@code valueOf} on the upper-cased text.
     * The allies of a Path, minus the units the selector excludes: {@code allies_of_path_except:欢愉:self,target}.
     *
     * <p>Shared by both resolution paths (one unit and a set), so a clause that names one of these cannot behave
     * differently from the same clause used as a group target.
     *
     * @throws IllegalStateException when the path is unknown or the selector names nobody to exclude - both are
     *                               SPELLING mistakes, and this vocabulary is closed on purpose (see
     *                               {@link TriggerValidator#requireSelectorSpelling})
     */
    static List<CanHit> alliesOfPathExcept(String selector, TriggerContext ctx) {
        String rest = selector.substring(ALLIES_OF_PATH_EXCEPT_PREFIX.length()).trim();
        int split = rest.lastIndexOf(':');
        if (split < 0) {
            throw new IllegalStateException("Effect targets \"" + selector
                    + "\" but no exclusion list follows the Path; write \""
                    + ALLIES_OF_PATH_EXCEPT_PREFIX + "<path>:self,target\"");
        }
        Path wanted = pathNamed(rest.substring(0, split).trim());
        if (wanted == null) {
            throw new IllegalStateException("Effect targets \"" + selector + "\" but \""
                    + rest.substring(0, split).trim() + "\" is not a path (write its Chinese name, or the enum's)");
        }
        List<CanHit> excluded = new ArrayList<>();
        for (String who : rest.substring(split + 1).split(",")) {
            String name = who.trim().toLowerCase(Locale.ROOT);
            if (name.isEmpty()) {
                continue;
            }
            CanHit unit = switch (name) {
                case "self", "owner" -> ctx.owner();
                case "target" -> ctx.target();
                case "actor", "attacker" -> ctx.actor();
                default -> throw new IllegalStateException("Effect targets \"" + selector
                        + "\" but \"" + name + "\" is not a unit this vocabulary knows; use self / target / actor");
            };
            if (unit != null) {
                excluded.add(unit);
            }
        }
        if (excluded.isEmpty()) {
            throw new IllegalStateException("Effect targets \"" + selector
                    + "\" but its exclusion list names nobody that exists in this event; a selector that excludes"
                    + " nothing is a different clause (use " + ALLIES_OF_PATH_PREFIX + " instead)");
        }
        if (ctx.battle() == null) {
            throw new IllegalStateException(
                    "Effect targets \"" + selector + "\" but no battle was supplied to take the party from");
        }
        List<CanHit> selected = new ArrayList<>();
        for (CanHit ally : ctx.battle().allies()) {
            if (ally instanceof com.laosun.aluminium.entity.Character character && character.getPath() == wanted && !excluded.contains(ally)) {
                selected.add(ally);
            }
        }
        return selected;
    }

    static Path pathNamed(String text) {
        Path byName = Path.fromNameOrNull(text);
        if (byName != null) {
            return byName;
        }
        try {
            return Path.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException notAPath) {
            return null;
        }
    }

    static CanHit allyWithCid(TriggerContext ctx, int cid) {
        if (ctx.battle() == null) {
            return null;
        }
        for (com.laosun.aluminium.entity.Character member : ctx.battle().characters()) {
            if (member.getCid() == cid) {
                return member;
            }
        }
        return null;
    }

    static List<CanHit> holderOf(BattlePort battle, String rawSelector, TriggerContext ctx) {
        String raw = rawSelector.trim();
        String state = raw.substring(SelectorPrefix.HOLDER_OF_PREFIX.length()).trim();
        if (battle == null || ctx.owner() == null) {
            throw new IllegalStateException(
                    "Effect targets \"" + raw + "\" but this rule was evaluated without a battlefield, so the "
                            + "units that could hold 【" + state + "】 cannot be listed");
        }
        CanHit holder = holderOfOrNull(battle, state, ctx.owner());
        return holder == null ? List.of() : List.of(holder);
    }

    /**
     * The stated entrant when still alive, otherwise {@code null}: a defeated unit cannot receive an
     * effect. No stated entrance is also an empty answer.
     */
    private static CanHit livingEntrant(TriggerContext ctx) {
        CanHit entrant = ctx.battle() == null ? null : ctx.battle().entrant();
        return entrant != null && !entrant.isDeath() ? entrant : null;
    }

    /**
     * The single unit on {@code querier}'s side carrying the state, or {@code null} when nobody does.
     *
     * <p>The one place "who holds it" is answered, shared by the {@code holder_of:<STATE>} target selector (where
     * "nobody" is a legal state of the world and the caller turns it into an empty list or a loud miss) and by the
     * {@code holder_attr:<STATE>:<ATTRIBUTE>} scale (where "nobody" cannot be turned into a number at all, so the
     * caller throws). The DEAD are skipped - a corpse holding a marker is not the unit the sentence is about.
     * First match wins, in the side's own order, so the answer is stable.
     *
     * @param battle  the battlefield, or {@code null} (then nobody can be found)
     * @param state   the state name
     * @param querier the unit whose SIDE is searched
     * @return the holder, or {@code null}
     */
    static CanHit holderOfOrNull(BattlePort battle, String state, CanHit querier) {
        if (battle == null || querier == null || state == null) {
            return null;
        }
        for (CanHit ally : battle.getSideOf(querier)) {
            if (ally != null && !ally.isDeath() && ally.getBuffManager().hasState(state)) {
                return ally;
            }
        }
        return null;
    }

    /**
     * The state named by a {@code holder_attr:<STATE>:<ATTRIBUTE>} scale.
     *
     * <p>The split is on the <b>last</b> colon, not the first: a state name may itself contain one
     * ({@code holder_attr:渲染理性，解构欢愉:DEFENCE} is a real state name of 1503's), so splitting on the first
     * colon would read the attribute out of the middle of the state and the state as a truncated prefix.
     *
     * @param effect the effect whose scale is being read
     * @return the state name (never blank; the loader refuses a blank one)
     */
    static String holderAttrState(Magnitude effect) {
        String raw = effect.getScale() == null ? "" : effect.getScale().trim();
        String rest = raw.substring(SelectorPrefix.HOLDER_ATTR_PREFIX.length());
        int lastColon = rest.lastIndexOf(':');
        if (lastColon < 0) {
            throw new IllegalStateException(
                    "the scale \"" + raw + "\" must state <STATE>:<ATTRIBUTE>, e.g. holder_attr:同袍:DEFENCE; the "
                            + "state name alone does not say which of the holder's stats to read");
        }
        return rest.substring(0, lastColon).trim();
    }

    /**
     * The attribute named by a {@code holder_attr:<STATE>:<ATTRIBUTE>} scale (the part after the last colon).
     */
    static AttributeType holderAttrAttribute(Magnitude effect) {
        String raw = effect.getScale() == null ? "" : effect.getScale().trim();
        String rest = raw.substring(SelectorPrefix.HOLDER_ATTR_PREFIX.length());
        int lastColon = rest.lastIndexOf(':');
        String name = (lastColon < 0 ? rest : rest.substring(lastColon + 1)).trim();
        return AttributeType.fromString(name);
    }

    /**
     * The most recent countdown the rule owner placed, or null.
     *
     * <p>The newest one: a kit that restarts its zone means the live one, and a rule that delays the countdown is
     * talking about the zone that is up now.
     */
    private static CanHit theCountdown(TriggerContext ctx) {
        if (ctx.battle() == null || ctx.owner() == null) {
            return null;
        }
        com.laosun.aluminium.entity.Countdown newest = null;
        for (var countdown : ctx.battle().countdowns()) {
            if (countdown.getOwner() == ctx.owner()) {
                newest = countdown;
            }
        }
        return newest;
    }

    /**
     * The owner's summon, for the {@code "summon"} selector.
     *
     * <p>A missing summon is an {@link IllegalStateException} rather than a quiet no-op, and the message says
     * what to do about it: an author who writes "装备者及其忆灵" without a {@code self_summon_count >= 1}
     * condition has a rule that fires exactly when the unit it names is not there. Silence would be a wrong
     * state; the loud version is a one-line fix in the rule file.
     */
    static CanHit requireSummon(TriggerContext ctx) {
        if (ctx.battle() == null || ctx.owner() == null) {
            throw new IllegalStateException(
                    "Effect targets \"summon\" but this rule was evaluated without a battlefield, so the "
                            + "owner's summon cannot be identified");
        }
        // A rule owned by the SUMMON itself ("the summon's own arrival"): `summon` is that unit, not "its master's summon".
        // Without this the arrival rules of 1413's 长夜 threw on their own arrival - measured: `memosprite_taunt_aggro`
        // fires on SUMMONED with `must be the summon` and its owner is the arriving summon.
        if (ctx.owner() instanceof com.laosun.aluminium.entity.Summon ownSummon) {
            return ownSummon;
        }
        CanHit summon = ctx.battle().summonOf(ctx.owner());
        if (summon == null) {
            throw new IllegalStateException(
                    "Effect targets \"summon\" but " + ctx.owner().getName() + " has no summon on the field"
                            + (ctx.ruleId() == null ? "" : " (rule \"" + ctx.ruleId() + "\")") + "; "
                            + "gate the rule with `self_summon_count >= 1` so it only fires when there is one "
                            + "(the summon perishes with its master, so a stale rule would otherwise fire "
                            + "every time)");
        }
        return summon;
    }

    public static CanHit require(CanHit entity, String what, TriggerContext ctx) {
        if (entity == null) {
            throw new IllegalStateException(
                    "Effect targets \"" + what + "\" but this event has no such party");
        }
        return entity;
    }

    /**
     * The first character of the party (relic 31), or null when there is no battle.
     */
    static CanHit partyFirst(TriggerContext ctx) {
        BattlePort battle = ctx.battle();
        if (battle == null || battle.characters().isEmpty()) {
            return null;
        }
        return battle.characters().getFirst();
    }

    /**
     * The next unit on OUR side to act after the current one, walking the queue forward and wrapping.
     *
     * <p>For cone 21025's "raise the damage dealt by our next other target to act". "Next to act" is read from the queue order, and the
     * walk starts AFTER the acting unit: the head alone is wrong (measured -- {@code peekNext()} returns the head, which
     * can be the acting unit itself), and taking the party's first ally is wrong too (that is the unit who just acted).
     */
    static CanHit nextAllyToAct(TriggerContext ctx) {
        BattlePort battle = ctx.battle();
        if (battle == null || battle.queue() == null) {
            return null;
        }
        List<CanHit> order = new java.util.ArrayList<>();
        for (var signal : battle.getQueueSnapshot()) {
            order.add(signal.getCanHit());
        }
        if (order.isEmpty()) {
            return null;
        }
        int start = order.indexOf(ctx.owner()) + 1;
        for (int i = 0; i < order.size(); i++) {
            CanHit candidate = order.get((start + i) % order.size());
            if (candidate != ctx.owner() && battle.allies().contains(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * "randomly 1 of our other targets whose current energy percentage is below 50%" (light cone 21021).
     *
     * <p>Note: FILTER FIRST, ROLL SECOND - the same order `randomHitEnemy` documents: a roll landing on an
     * excluded ally would be dropped rather than re-rolled, which is a wrong answer that reports nothing.
     * Note: The 50% is written in rather than carried by a field: the text states it once and no tier changes
     * it (the five tiers differ only in how much energy is restored).
     */
    static CanHit randomAllyBelowHalfEnergy(TriggerContext ctx) {
        BattlePort battle = ctx.battle();
        if (battle == null) {
            return null;
        }
        List<CanHit> eligible = new java.util.ArrayList<>();
        for (CanHit ally : battle.allies()) {
            if (ally == ctx.owner() || !(ally instanceof Character character)) {
                continue;
            }
            double max = character.getMaxEnergy();
            if (max > 0 && character.getCurrentEnergy() / max < 0.5) {
                eligible.add(character);
            }
        }
        return eligible.isEmpty() ? null
                : eligible.get(battle.getRng().nextInt(eligible.size()));
    }

    /**
     * "randomly heals an ally" (1211 Bailu's Skill): one living, targetable allied unit, chosen from our side with the
     * battle's seeded RNG. Unlike {@link #randomAllyBelowHalfEnergy} the sentence names no "other" or energy filter,
     * so the healer herself is eligible. The roster keeps battlefield order, so the same seed picks the same unit.
     */
    static CanHit randomAlly(TriggerContext ctx) {
        BattlePort battle = ctx.battle();
        if (battle == null) {
            return null;
        }
        List<CanHit> eligible = new java.util.ArrayList<>();
        for (CanHit ally : battle.allies()) {
            if (ally != null && !ally.isDeath() && !ally.isUntargetable()) {
                eligible.add(ally);
            }
        }
        return eligible.isEmpty() ? null
                : eligible.get(battle.getRng().nextInt(eligible.size()));
    }

    /**
     * One living, targetable ally on any of the comma-separated paths after the prefix, chosen with the battle's
     * seeded RNG. Returns {@code null} when nobody qualifies (the caller skips the rule rather than failing).
     */
    static CanHit randomAllyOfPath(TriggerContext ctx, String selector) {
        String rest = selector.substring(SelectorPrefix.RANDOM_ALLY_OF_PATH_PREFIX.length()).trim();
        if (rest.isEmpty()) {
            throw new IllegalStateException("Effect targets \"" + selector
                    + "\" but names no path after the prefix");
        }
        List<Path> wanted = new ArrayList<>();
        for (String piece : rest.split(",")) {
            String name = piece.trim();
            if (name.isEmpty()) {
                continue;
            }
            Path path = pathNamed(name);
            if (path == null) {
                throw new IllegalStateException("Effect targets \"" + selector + "\" but \"" + name
                        + "\" is not a path (write its Chinese name, or the enum's)");
            }
            wanted.add(path);
        }
        if (ctx.battle() == null || wanted.isEmpty()) {
            return null;
        }
        List<CanHit> eligible = new ArrayList<>();
        for (com.laosun.aluminium.entity.Character ally : ctx.battle().characters()) {
            if (ally != null && !ally.isDeath() && !ally.isUntargetable() && wanted.contains(ally.getPath())) {
                eligible.add(ally);
            }
        }
        return eligible.isEmpty() ? null
                : eligible.get(ctx.battle().getRng().nextInt(eligible.size()));
    }

    /**
     * The unit with the highest <b>current HP</b> among the ones the attack behind this context hit.
     *
     * <p>The pool is the same one {@link #randomHitEnemy} reads: an {@code ATTACK_FINISHED} context carries the
     * attack's frozen hit set, while a per-hit context ({@code DEALING_DAMAGE}) only has its instance's snapshot.
     * Reading {@code attackHitTargets} alone answers "empty" on precisely the event this selector is for.
     *
     * <p>The comparison is current HP -- absolute, not a percentage -- and the pool is filtered to the owner's
     * opponents, because the sentence deals damage to the unit it picks. Returns {@code null} when nothing
     * qualifies; the caller turns that into an error.
     */
    static CanHit highestHitTarget(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        java.util.Set<CanHit> pool = !ctx.attackHitTargets().isEmpty()
                ? new java.util.LinkedHashSet<>(ctx.attackHitTargets())
                : (ctx.damage() == null ? java.util.Set.of() : ctx.damage().hitTargets());
        CanHit highest = null;
        for (CanHit hit : pool) {
            if (hit == null || hit.isDeath()
                    || !ctx.battle().getOpponents(ctx.owner()).contains(hit)
                    || !ctx.passesTargetFilter(hit)) {
                continue;
            }
            if (highest == null || hit.getCurrentHp() > highest.getCurrentHp()) {
                highest = hit;
            }
        }
        return highest;
    }

    /**
     * The lowest-CURRENT-HP hit enemy that is still alive and at or below half HP; otherwise the
     * lowest-CURRENT-HP living enemy overall. Seele's current Skill's automatic cast: 「被攻击目标当前生命值
     * 百分比小于等于 50%…若不存在可攻击的目标，则攻击生命值最低的敌方单体目标」.
     *
     * <p>The half line is stated here rather than read from the Skill row because this selector is the
     * content's fixed rule: the row's fourth cell is 0.5 at every level. The rule that uses it states the
     * matching condition <b>lowest_hit_enemy_hp_percent <= 0.5</b>, so the rule fires only when some hit
     * enemy really crossed the line.
     */
    static CanHit lowestHalfHitTargetElseLowestHp(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        java.util.List<? extends CanHit> opponents = ctx.battle().getOpponents(ctx.owner());
        java.util.Set<CanHit> pool = !ctx.attackHitTargets().isEmpty()
                ? new java.util.LinkedHashSet<>(ctx.attackHitTargets())
                : (ctx.damage() == null ? java.util.Set.of() : ctx.damage().hitTargets());
        CanHit lowest = null;
        for (CanHit hit : pool) {
            if (hit == null || hit.isDeath() || !opponents.contains(hit) || !ctx.passesTargetFilter(hit)) {
                continue;
            }
            if (hit.getMaxHp() <= 0 || hit.getCurrentHp() / hit.getMaxHp() > 0.5) {
                continue;
            }
            if (lowest == null || hit.getCurrentHp() < lowest.getCurrentHp()) {
                lowest = hit;
            }
        }
        return lowest != null ? lowest : lowestHpEnemy(ctx);
    }

    /**
     * The enemy with the highest CURRENT HP, over <b>all</b> of the owner's opponents.
     *
     * <p>Reader: 1506 Silver Wolf LV.999's 【超超超大剑】 - 「对生命值最高的敌方目标额外造成等同于本次总伤害值 20% 的真实伤害」. Its
     * trigger is a spent Skill Point, which carries no hit set, so {@link #highestHitTarget} - the ATTACK-HIT pool - cannot
     * answer it; this is the same pair of pools `random_enemy` and `random_hit_enemy` already distinguish. Like those, it
     * fails loudly when nothing qualifies rather than silently aiming at nobody.
     */
    static CanHit highestHpEnemy(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        CanHit highest = null;
        for (CanHit enemy : ctx.battle().getOpponents(ctx.owner())) {
            if (enemy == null || enemy.isDeath() || !ctx.passesTargetFilter(enemy)) {
                continue;
            }
            if (highest == null || enemy.getCurrentHp() > highest.getCurrentHp()) {
                highest = enemy;
            }
        }
        return highest;
    }

    /**
     * The enemy with the lowest CURRENT HP, over all the owner's opponents. The fallback of
     * {@code target_else_lowest_hp_enemy} ("若不存在可攻击的目标，则攻击生命值最低的敌方单体目标").
     * Dead enemies are skipped, and a target filter is honored exactly as the highest-HP selector does.
     */
    static CanHit lowestHpEnemy(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        CanHit lowest = null;
        for (CanHit enemy : ctx.battle().getOpponents(ctx.owner())) {
            if (enemy == null || enemy.isDeath() || !ctx.passesTargetFilter(enemy)) {
                continue;
            }
            if (lowest == null || enemy.getCurrentHp() < lowest.getCurrentHp()) {
                lowest = enemy;
            }
        }
        return lowest;
    }

    /**
     * The living enemy carrying the <b>fewest</b> applications of {@code state} — the selector 「敌方中该状态层数最低的那一个」.
     *
     * <p>Reader: 1218 Jiaoqiu's Eidolon 6, 「敌方目标被消灭时，其持有的【煨烬】会叠加给场上存活的【煨烬】层数最低的敌人」. The counterpart of
     * {@code lowest_hp_ally} (our side, by health) and of {@link #highestHpEnemy} (their side, by health): the ranking quantity
     * here is a counter, not a panel.
     *
     * <p>Note: Ties keep roster order — the failure that "first one wins" hides is a target picked by the hash order of a set.
     */
    static CanHit lowestStackedEnemy(TriggerContext ctx, String state) {
        if (ctx.battle() == null || state == null || state.isBlank()) {
            return null;
        }
        CanHit lowest = null;
        int fewest = Integer.MAX_VALUE;
        for (CanHit enemy : ctx.battle().getOpponents(ctx.owner())) {
            if (enemy == null || enemy.isDeath() || !ctx.passesTargetFilter(enemy)) {
                continue;
            }
            int stacks = enemy.getBuffManager().stacksOf(state);
            if (stacks < fewest) {
                fewest = stacks;
                lowest = enemy;
            }
        }
        return lowest;
    }

    /**
     * The enemy carrying the MOST of a named state - the mirror of {@link #lowestStackedEnemy}, for «为【集真赤】最多的敌方附上
     * 1 层» (1308 Acheron (黄泉) Eidolon 2).
     *
     * <p>Note: Ties keep roster order, for the same reason the lowest one does.
     */
    static CanHit highestStackedEnemy(TriggerContext ctx, String state) {
        if (ctx.battle() == null || state == null || state.isBlank()) {
            return null;
        }
        CanHit highest = null;
        int most = Integer.MIN_VALUE;
        for (CanHit enemy : ctx.battle().getOpponents(ctx.owner())) {
            if (enemy == null || enemy.isDeath() || !ctx.passesTargetFilter(enemy)) {
                continue;
            }
            int stacks = enemy.getBuffManager().stacksOf(state);
            if (stacks > most) {
                most = stacks;
                highest = enemy;
            }
        }
        return highest;
    }

    static CanHit randomHitEnemy(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        // TWO carriers, one selector: an ATTACK_FINISHED context carries the attack's FROZEN hit set,
        // while a per-hit context (DEALING_DAMAGE) only has its instance's snapshot -- so the attack-level set wins and
        // the instance is the fallback. Note: That is why the doc says what a reader sees depends on its event.
        java.util.Set<CanHit> pool = !ctx.attackHitTargets().isEmpty()
                ? new java.util.LinkedHashSet<>(ctx.attackHitTargets())
                : (ctx.damage() == null ? java.util.Set.of() : ctx.damage().hitTargets());
        if (pool.isEmpty()) {
            return null;                      // unknown or nothing hit: the caller turns this into an error
        }
        // FILTER FIRST, ROLL SECOND: `resolveTargets` resolves and only then applies the
        // effect's `target_when`, so a roll landing on an excluded unit would simply be dropped instead of
        // re-rolled -- "a random one of the hit targets NOT holding X" needs the exclusion inside the roll.
        List<CanHit> hitEnemies = pool.stream()
                .filter(ctx.battle().getOpponents(ctx.owner())::contains)
                .filter(ctx::passesTargetFilter)
                .toList();
        return hitEnemies.isEmpty() ? null : hitEnemies.get(ctx.battle().getRng().nextInt(hitEnemies.size()));
    }

    /**
     * The attack's hit set narrowed to the units that are still alive; when none is left, a random living opponent
     * (the text's 「优先」 still has to land somewhere). Same frozen attack-level set that {@link #randomHitEnemy} reads.
     *
     * <p>Reader: 1514 Ellen (艾莲) - 「对敌方随机单体造成…，优先选择本次【冰海潜游式】的主目标及其相邻目标」.
     */
    static CanHit randomHitEnemyElseRandomEnemy(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        java.util.Set<CanHit> pool = !ctx.attackHitTargets().isEmpty()
                ? new java.util.LinkedHashSet<>(ctx.attackHitTargets())
                : (ctx.damage() == null ? java.util.Set.of() : ctx.damage().hitTargets());
        List<CanHit> living = new java.util.ArrayList<>();
        for (CanHit hit : pool) {
            if (hit != null && !hit.isDeath() && ctx.battle().getOpponents(ctx.owner()).contains(hit)
                    && ctx.passesTargetFilter(hit)) {
                living.add(hit);
            }
        }
        if (!living.isEmpty()) {
            return living.get(ctx.battle().getRng().nextInt(living.size()));
        }
        return ctx.battle().randomOpponent(ctx.owner());
    }

    /**
     * The preferred half of a {@code random_enemy} draw, or {@code null} when the effect states no preference or nobody
     * satisfies it.
     *
     * <p>读者: 1222 Lingsha (灵砂) - 「本次伤害优先选择韧性值大于0且有火属性弱点的目标」 - where the preference is stated as ordinary
     * conditions ({@code target has_weakness Fire} + {@code target_toughness_percent > 0}) and read one candidate at a time
     * through {@code TriggerContext#passesPreferences}. The draw uses the battle's own seeded RNG, like every other random
     * selector here, so a judge can pin both determinism and genuine variation.
     *
     * @param ctx the firing context
     * @return one living enemy that satisfies every preference, or {@code null} (the caller then draws from everyone)
     */
    private static CanHit preferredRandomEnemy(TriggerContext ctx) {
        if (ctx.preferences().isEmpty() || ctx.battle() == null) {
            return null;
        }
        java.util.List<CanHit> preferred = new java.util.ArrayList<>();
        for (CanHit candidate : ctx.battle().getOpponents(ctx.owner())) {
            if (candidate != null && !candidate.isDeath() && ctx.passesPreferences(candidate)) {
                preferred.add(candidate);
            }
        }
        return preferred.isEmpty() ? null : preferred.get(ctx.battle().getRng().nextInt(preferred.size()));
    }

    /**
     * A random opponent HOLDING a named state ({@code require_state} on the effect), or {@code null} when nobody does.
     *
     * @param ctx    the trigger context
     * @param effect the effect whose {@code require_state} names the state
     * @return the drawn opponent, or {@code null}
     */
    private static CanHit randomEnemyWithState(TriggerContext ctx, EffectSpec effect) {
        if (ctx.battle() == null) {
            return null;
        }
        String state = effect.getRequireState();
        if (state == null || state.isBlank()) {
            throw new IllegalStateException(
                    "a target of \"random_enemy_with_state\" needs \"require_state\" to say which one (e.g. 负债证明)");
        }
        java.util.List<CanHit> holders = new java.util.ArrayList<>();
        for (CanHit candidate : ctx.battle().getOpponents(ctx.owner())) {
            if (candidate != null && !candidate.isDeath() && candidate.getBuffManager().hasState(state.trim())) {
                holders.add(candidate);
            }
        }
        return holders.isEmpty() ? null : holders.get(ctx.battle().getRng().nextInt(holders.size()));
    }

    /**
     * The first living opponent in roster order, or {@code null} when the other side is empty.
     */
    private static CanHit firstLivingOpponent(TriggerContext ctx) {
        if (ctx.battle() == null) {
            return null;
        }
        for (CanHit candidate : ctx.battle().getOpponents(ctx.owner())) {
            if (candidate != null && !candidate.isDeath()) {
                return candidate;
            }
        }
        return null;
    }
}
