package com.laosun.aluminium.entity;

import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.data.SkillData;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.enums.*;
import com.laosun.aluminium.skill.Skill;
import com.laosun.aluminium.trigger.TriggerPayload;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Enemy skill: data-driven from an enemy action row, not hard-coded.
 *
 * <p>Difference from character skills: it does not go through {@link SkillData}/the multiplier
 * table (that is the character-skill structure); instead it deals damage directly as
 * "attack x multiplier x hits". That is why {@link #getData()} returns {@code null} and
 * {@link #execute} is fully custom - and also why {@code SkillExecutor} must not be reused for it
 * (the character-skill toughness-reduction/shape-dispatch logic does not apply to enemies: enemies
 * do not attack the toughness bar).
 *
 * <p>Each hit goes through {@link Battle#applyDamage} independently: each hit rolls crit and
 * settles on its own (consistent with character skills).
 *
 * <p>Memosprites (忆灵): the class also serves memosprites. Their damage is written in the documents the same way
 * an enemy's is (one number times one of the caster's attributes) - "对敌方单体造成等同于'长夜'50%生命上限的
 * 冰属性伤害" - so the only thing that had to change was naming the attribute ({@link #getBaseAttribute()})
 * and taking the target side from the caster's camp rather than assuming "the enemy is casting".
 *
 * <p>Rows come from either the old guessed {@code enemy_skills.json} or the sourced
 * current-arbitration kits in {@code game/enemy_kits.json}; see
 * {@link com.laosun.aluminium.model.EnemySkillData}. Shape dispatch covers single target,
 * all opponents, blast, a redrawn victim per bounce shot, and a three-target sweep from either
 * formation edge. A row can also carry unequal pack shares.
 */
public class EnemySkill extends Skill {

    /**
     * The monster ability row this action came from, or {@code 0} for a hand-built skill. It is
     * carried as {@code from_skill_id} on ENEMY_SKILL_CAST / ENEMY_ATTACK so an enemy-owned rule
     * can say "after this particular move" without branching on the monster's id.
     */
    @Getter
    @Setter
    private int sourceId;

    /**
     * A cast whose raw monster row has no damage task. It still announces ENEMY_SKILL_CAST with
     * its real source id, so the monster's own rules can apply a buff or form change; it must not
     * enter the hit path (which would turn a missing multiplier into minimum damage and would
     * raise an attack event the source does not have).
     */
    @Getter
    @Setter
    private boolean nonDamaging;

    @Getter
    private final DamageElement element;
    @Getter
    private final double multiplier;
    @Getter
    private final int hits;
    @Getter
    private final DamageType type;
    @Getter
    private final SkillEffectType effect;
    /**
     * Which of the user's attributes the multiplier applies to ({@link #getBaseAttribute()}).
     */
    @Getter
    private final AttributeType baseAttribute;
    /**
     * Toughness this attack removes per hit, or {@code 0} for "does not touch the bar".
     *
     * <p>Enemies never had a value here (they do not attack a toughness bar), so 0 is the default and their
     * behaviour is unchanged. A memosprite's attack does: the documents state "破韧值 单体 30" beside its damage.
     */
    @Getter
    private final double stanceDamage;

    /**
     * What a <b>Blast's neighbours</b> take instead of {@link #multiplier}, or {@code null} for "the same".
     *
     * <p>Reader: 1402's 忆灵技能 1 - 「对敌方单体造成等同于…110%…，对其相邻目标造成 66%…」. One {@code multiplier} would
     * over-hit every neighbour, which is a wrong number with no symptom (the aimed enemy is right).
     */
    @Getter
    private final Double neighbourMultiplier;

    /**
     * The toughness a Blast's neighbours lose instead of {@link #stanceDamage}, or {@code null} for "the same".
     *
     * <p>Reader: the same sentence's 破韧值 单体 30 / 扩散 15.
     */
    @Getter
    private final Double neighbourStanceDamage;

    /**
     * "left" or "right" for an attack that sweeps three consecutive enemies from one end of the
     * opposing formation. {@code null} keeps the ordinary shape behaviour.
     */
    @Getter
    private final String sweep;

    /**
     * The per-pack shares of an attack whose packs are not all equal, or {@code null} for the
     * ordinary "same share {@link #hits} times" rule. The list's length is the number of packs.
     */
    @Getter
    private final List<Double> packetMultipliers;

    /**
     * @param element    damage element (already resolved at construction time from the data / the
     *                   monster's {@code stance_type}, never null)
     * @param multiplier multiplier (damage base = {@code baseAttribute} x multiplier)
     * @param hits       number of hits (at least 1)
     * @param type       damage type
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type) {
        this(element, multiplier, hits, type, SkillEffectType.SINGLE_ATTACK);
    }

    /**
     * @param effect the skill's shape; {@code null} = single target, which is what every earlier
     *               entry relied on, so the default keeps them bit-for-bit unchanged
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect) {
        this(element, multiplier, hits, type, effect, AttributeType.ATTACK, 0);
    }

    /**
     * @param baseAttribute which of the user's attributes the multiplier applies to; {@code null} =
     *                      {@link AttributeType#ATTACK}, which is what every enemy entry means
     *                      (their damage is written as a share of their ATK), so the default keeps
     *                      them bit-for-bit unchanged. A memosprite's damage is written instead as
     *                      "等同于忆灵 X% 生命上限" - the same class, told which number to read.
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect, AttributeType baseAttribute) {
        this(element, multiplier, hits, type, effect, baseAttribute, 0);
    }

    /**
     * @param stanceDamage toughness removed per hit; {@code 0} or less leaves the bar alone, which is what an
     *                     enemy's attack has always meant
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect, AttributeType baseAttribute, double stanceDamage) {
        this(element, multiplier, hits, type, effect, baseAttribute, stanceDamage, null, null);
    }

    /**
     * @param neighbourMultiplier   a Blast's neighbour share, or {@code null} for the same as the main target
     * @param neighbourStanceDamage a Blast's neighbour toughness, or {@code null} for the same
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect, AttributeType baseAttribute, double stanceDamage,
                      Double neighbourMultiplier, Double neighbourStanceDamage) {
        this(element, multiplier, hits, type, effect, baseAttribute, stanceDamage,
                neighbourMultiplier, neighbourStanceDamage, null);
    }

    /**
     * @param sweep "left"/"right" for a sweep from that end of the opposing formation, or
     *              {@code null} for the ordinary skill shape
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect, AttributeType baseAttribute, double stanceDamage,
                      Double neighbourMultiplier, Double neighbourStanceDamage, String sweep) {
        this(element, multiplier, hits, type, effect, baseAttribute, stanceDamage,
                neighbourMultiplier, neighbourStanceDamage, sweep, null);
    }

    /**
     * @param packetMultipliers per-pack shares when they differ, or {@code null} for equal hits
     */
    public EnemySkill(DamageElement element, double multiplier, int hits, DamageType type,
                      SkillEffectType effect, AttributeType baseAttribute, double stanceDamage,
                      Double neighbourMultiplier, Double neighbourStanceDamage, String sweep,
                      List<Double> packetMultipliers) {
        this.element = element == null ? DamageElement.PHYSICAL : element;
        this.multiplier = multiplier;
        this.hits = Math.max(1, hits);
        this.type = type == null ? DamageType.NORMAL : type;
        this.effect = effect == null ? SkillEffectType.SINGLE_ATTACK : effect;
        this.baseAttribute = baseAttribute == null ? AttributeType.ATTACK : baseAttribute;
        this.stanceDamage = stanceDamage;
        this.neighbourMultiplier = neighbourMultiplier;
        this.neighbourStanceDamage = neighbourStanceDamage;
        this.sweep = sweep;
        this.packetMultipliers = packetMultipliers == null ? null : List.copyOf(packetMultipliers);
    }

    @Override
    public int getLevel() {
        return 1;
    }

    /**
     * {@inheritDoc}
     *
     * @return always {@code null}: enemy skills do not use the character multiplier table; the
     * execution logic lives entirely in {@link #execute}
     */
    @Override
    public SkillData getData() {
        return null;
    }

    /**
     * Applies the skill to whoever its shape says it reaches: the primary target ({@code SingleAttack}),
     * the user's whole opposing camp ({@code AoEAttack}), or the primary target plus its neighbours
     * ({@code Blast}). {@link #hits} segments land on <b>each</b> of them, each settling independently
     * (so each rolls crit on its own).
     *
     * <p>Before this dispatch existed, every enemy skill hit the primary target - a multi-target enemy skill in the
     * data had no way to reach a second character, so an AoE would silently under-hit. The dispatch
     * mirrors {@code SkillExecutor}'s character-skill shapes so the two sides read the same way, without
     * sharing code: enemies do not reduce toughness and do not expand parameters, which is why
     * {@link #execute} stays custom (see the class Javadoc).
     *
     * @param battle the battle in progress
     * @param user   the applier (an enemy, or a memosprite)
     * @param target the list chosen by the caller (only the first is used, as the main target)
     */
    @Override
    public void execute(Battle battle, CanHit user, List<? extends CanHit> target) {
        if (target == null || target.isEmpty()) {
            return;
        }
        CanHit victim = target.getFirst();
        if (victim == null || victim.isDeath() || victim.isUntargetable()) {
            return;
        }
        // "敌方主动施放技能时无论是否攻击云璃": a connected hit is announced later by ENEMY_ATTACK; this
        // one is the act of casting itself, so it fires once before any hit settles and for every enemy
        // skill (a buff or a skill aimed at another ally connects with nobody yet was still cast).
        if (user instanceof com.laosun.aluminium.entity.Enemy enemy) {
            // This is a real enemy action (not a skipped turn), so it may earn the kit's extra-action allowance.
            enemy.noteActionTaken();
            battle.fire(TriggerPayload.Cast.of(TriggerEvent.ENEMY_SKILL_CAST, user, victim, 0, 0,
                    null, sourceId, 0, List.of()));
        }
        if (nonDamaging) {
            return;
        }
        Set<CanHit> hitTargets = new LinkedHashSet<>();
        double total = 0;
        CanHit announcedTarget = victim;
        if (effect == SkillEffectType.BOUNCE) {
            // Every shot draws a living victim again; it is not one target receiving N segments.
            for (int i = 0; i < hits; i++) {
                CanHit shot = battle.randomOpponent(user);
                if (shot == null || shot.isDeath() || shot.isUntargetable()) {
                    break;
                }
                if (i == 0) {
                    announcedTarget = shot;
                }
                // `hits` already counts the projectiles: this loop draws one victim per projectile.
                // Each shot is ONE instance of the per-hit share, not the whole volley again.
                total += strike(battle, user, shot, hitTargets, multiplier, stanceDamage, 1);
            }
        }
        for (CanHit struck : struckBy(victim, user, battle)) {
            if (effect == SkillEffectType.BOUNCE) {
                break;
            }
            if (packetMultipliers != null) {
                total += strikePackets(battle, user, struck, hitTargets, packetMultipliers, stanceDamage);
                continue;
            }
            // "the aimed enemy takes 110%, the neighbours 66%": a Blast's neighbours may state their own numbers, and
            // anything else (single target, AOE with no neighbour share) keeps the one multiplier it always had.
            boolean neighbour = struck != victim;
            double share = neighbour && neighbourMultiplier != null ? neighbourMultiplier : multiplier;
            double stance = neighbour && neighbourStanceDamage != null ? neighbourStanceDamage : stanceDamage;
            total += strike(battle, user, struck, hitTargets, share, stance);
        }
        // Memosprites (忆灵) / a summon's attack is an attack, so our side hears about it exactly once, after
        // every segment has been settled -- the same notification a character's skill raises. Otherwise a
        // memosprite's attack tells nobody, so a buff on the memosprite itself
        // ({@code "target": "summon"} + {@code "until": "next_attack"}) is never consumed and simply stays.
        battle.fireAfterAttack(user, announcedTarget, hitTargets, total);
        // ...and the data-facing half of the same fact: a rule can subscribe to "a summon attacked"
        // (TriggerEvent.SUMMON_ATTACK), which is what "装备者的忆灵攻击时" needs. Fired for a summon of
        // either camp -- it is delivered to every character's table, so `actor == summon` is what narrows it
        // to the rule owner's own. Not raised when nothing was hit: "an attack happened" is not "a unit
        // existed".
        if (!hitTargets.isEmpty()) {
            // Through the port's guarded announcement: a DAMAGE rider hung on SUMMON_ATTACK is not a second attack, and
            // firing this one bare would let that rider re-enter itself (measured: cone 23042's "next memosprite attack").
            battle.fireSummonAttack(user, hitTargets.iterator().next(), java.util.List.copyOf(hitTargets));
            // ...and the enemy's own half of the same fact. An enemy action runs its own path, so before this a
            // clause of the form "when an enemy attacks" had no event at all. The victim is passed as the target
            // (unlike the summon event, which passes null), because "an enemy attacked ME" is the clause that gets
            // written; a memosprite attacking through this same class raises SUMMON_ATTACK only.
            if (user instanceof com.laosun.aluminium.entity.Enemy) {
                battle.fire(TriggerPayload.Cast.of(TriggerEvent.ENEMY_ATTACK, user, announcedTarget,
                        hitTargets.size(), 0, null, sourceId, 0, List.copyOf(hitTargets)));
            }
        }
    }

    /**
     * Who this skill reaches, given the caller's main target.
     */
    private List<CanHit> struckBy(CanHit mainTarget, CanHit user, Battle battle) {
        // Note: Deliberately NOT filtered to the living here. A dead unit settles nothing and is not recorded as
        // hit, because strike answers both questions itself (it returns 0 without touching hitTargets) --
        // and that is the one guard a test can reach. An earlier version filtered here too, and mutation
        // testing showed the outer filter changed no observable outcome (removing it left every test green),
        // i.e. it was an untestable second guard for the same fact. One guard, exercised.
        // Note: Out-of-Bounds / untargetable units are skipped: they cannot be actively selected by either side
        // (1415 skill 3's definition of 界外). Dead units are still left to strike(), as before.
        // Note: The OPPOSING CAMP of the user, not `battle.allies` (the friendly half). An enemy AOE
        // has to reach a player-side summon too, and a memosprite's AOE has to reach the enemy
        // camp. Hard-coding `allies` made every AOE one-sided: it read right while only enemies cast
        // this skill, and silently hit nothing the moment our own summon did.
        List<CanHit> team = new ArrayList<>();
        for (CanHit unit : battle.getOpponents(user)) {
            if (unit != null && !unit.isUntargetable()) {
                team.add(unit);
            }
        }
        if ("left".equals(sweep) || "right".equals(sweep)) {
            if (team.isEmpty()) {
                return List.of();
            }
            int from = "left".equals(sweep) ? 0 : Math.max(0, team.size() - 3);
            int to = "left".equals(sweep) ? Math.min(team.size(), 3) : team.size();
            return List.copyOf(team.subList(from, to));
        }
        return switch (effect) {
            case AOE_ATTACK -> List.copyOf(team);
            case BLAST -> {
                int center = team.indexOf(mainTarget);
                if (center < 0) {
                    yield List.of(mainTarget);       // not one of ours: fall back to the single target
                }
                List<CanHit> reached = new ArrayList<>();
                reached.add(team.get(center));
                if (center > 0) {
                    reached.add(team.get(center - 1));
                }
                if (center < team.size() - 1) {
                    reached.add(team.get(center + 1));
                }
                yield reached;
            }
            default -> List.of(mainTarget);
        };
    }

    /**
     * Lands {@link #hits} segments on one character, recording what it reached and returning what it settled.
     *
     * <p><b>Which number the multiplier applies to</b> is {@link #baseAttribute}: an enemy's attack scales off
     * its ATK (the historical behaviour, and the default), while a memosprite's damage is written as
     * "等同于忆灵 X% <b>生命上限</b>" - so the same class serves both by naming the attribute instead of
     * assuming ATK. Only this one line ever cared which it was.
     *
     * <p>A target already down is not recorded and settles nothing: "the targets this attack connected with"
     * follows the same convention {@code SkillExecutor.hit} uses (a target that dies <em>during</em> the attack
     * still counts - it was hit).
     *
     * @param hitTargets collects the targets this segment reached, in hit order
     * @return the sum of the settled values of this target's segments
     */
    private double strike(Battle battle, CanHit user, CanHit victim, Set<CanHit> hitTargets,
                          double share, double stance) {
        return strike(battle, user, victim, hitTargets, share, stance, hits);
    }

    private double strike(Battle battle, CanHit user, CanHit victim, Set<CanHit> hitTargets,
                          double share, double stance, int instances) {
        if (victim == null || victim.isDeath()) {
            return 0;
        }
        hitTargets.add(victim);
        double base = user.damageBase(baseAttribute) * share;
        double total = 0;
        for (int i = 0; i < instances; i++) {
            if (victim.isDeath()) {
                break;                               // once killed mid-way, stop hitting (no overkill on a corpse)
            }
            double applied = battle.applyDamage(victim, new Damage(user, victim, element, type, base));
            total += applied;
            // After the damage, like SkillExecutor.hit does: the bar comes off a hit that landed, and a break it
            // causes is settled by Battle.reduceToughness itself. Only a real toughness bar takes one -- an attack
            // on a character has none, which is why the enemy path has always carried 0 here.
            if (stance > 0 && victim instanceof Enemy enemy) {
                battle.reduceToughness(user, enemy, element, stance);
            }
            announceEnemyHit(battle, user, victim, applied);
        }
        return total;
    }

    /**
     * Lands one pack for each listed share. This is the enemy data's variable-hit form: the
     * individual packs can differ (for example 100% followed by 400%), so there is no one
     * multiplier to repeat.
     */
    private double strikePackets(Battle battle, CanHit user, CanHit victim, Set<CanHit> hitTargets,
                                 List<Double> shares, double stance) {
        if (victim == null || victim.isDeath()) {
            return 0;
        }
        hitTargets.add(victim);
        double total = 0;
        for (double share : shares) {
            if (victim.isDeath()) {
                break;
            }
            double base = user.damageBase(baseAttribute) * share;
            double applied = battle.applyDamage(victim, new Damage(user, victim, element, type, base));
            total += applied;
            if (stance > 0 && victim instanceof Enemy enemy) {
                battle.reduceToughness(user, enemy, element, stance);
            }
            announceEnemyHit(battle, user, victim, applied);
        }
        return total;
    }

    /**
     * Reports the individual connected instance, before the next hit of the same action. Enemy
     * tables use this for "on projectile hit" riders; memosprite casters do not raise it.
     */
    private void announceEnemyHit(Battle battle, CanHit user, CanHit victim, double applied) {
        if (user instanceof Enemy) {
            battle.fire(TriggerPayload.Cast.of(TriggerEvent.ENEMY_HIT, user, victim, 1, applied,
                    null, sourceId, 0, List.of(victim)));
        }
    }
}
