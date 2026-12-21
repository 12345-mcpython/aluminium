package com.laosun.aluminium.state;

import com.laosun.aluminium.enums.SkillType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-battle skill raises: level by slot, level by memosprite data slot, and extra hit segments.
 *
 * <p><b>Why this is separate.</b> A skill instance belongs to a character that a stage can put into
 * more than one battle, so writing a raised level onto it would stack once per battle. These are facts
 * about this combatant in this battle and share the skill-slot key space.
 */
public final class SkillBonuses {

    private final Map<SkillType, Integer> levels = new HashMap<>();
    private final Map<Integer, Integer> memospriteLevels = new HashMap<>();
    private final Map<Integer, Integer> characterDataSlotLevels = new HashMap<>();
    private final Set<Integer> freeSkillSlots = new HashSet<>();
    private final Set<Integer> nextFreeSkillSlots = new HashSet<>();

    /**
     * One 「弹射次数增加 N」 clause on a data slot, with an optional enemy-count window.
     *
     * <p>The window is the same shape {@link MultiplierAmendment} uses, because the sentences are the same shape:
     * 「当场上敌方目标数量等于 3 或以上 / 2 / 1 时…增加 1 / 2 / 4 次」 (1505's 瞰众乐). The count is read at CAST time, so a
     * tier that only holds at some battlefield sizes has to be evaluated then, not when the rule was filed.
     */
    public record HitAmendment(int delta, Integer minEnemies, Integer maxEnemies) {
        boolean applies(int livingEnemies) {
            return (minEnemies == null || livingEnemies >= minEnemies)
                    && (maxEnemies == null || livingEnemies <= maxEnemies);
        }
    }

    private final Map<Integer, List<HitAmendment>> hitBonus = new HashMap<>();

    /**
     * @param slot       the data slot
     * @param delta      the extra hit segments
     * @param minEnemies lower enemy-count bound, or {@code null}
     * @param maxEnemies upper enemy-count bound, or {@code null}
     */
    public void raiseHits(int slot, int delta, Integer minEnemies, Integer maxEnemies) {
        if (slot > 0 && delta != 0) {
            hitBonus.computeIfAbsent(slot, key -> new java.util.ArrayList<>())
                    .add(new HitAmendment(delta, minEnemies, maxEnemies));
        }
    }

    /**
     * @param slot          the data slot
     * @param livingEnemies how many enemies are alive right now
     * @return the extra hit segments whose window holds; {@code 0} when none does
     */
    public int hitBonus(int slot, int livingEnemies) {
        List<HitAmendment> filed = hitBonus.get(slot);
        if (filed == null) {
            return 0;
        }
        int total = 0;
        for (HitAmendment amendment : filed) {
            if (amendment.applies(livingEnemies)) {
                total += amendment.delta();
            }
        }
        return total;
    }

    /**
     * @param slot  the skill slot
     * @param delta the level raise
     */
    public void raiseLevel(SkillType slot, int delta) {
        if (slot != null && delta != 0) {
            levels.merge(slot, delta, Integer::sum);
        }
    }

    /**
     * @param dataSlot the memosprite data slot
     * @param delta    the level raise
     */
    public void raiseMemospriteLevel(int dataSlot, int delta) {
        if (dataSlot > 0 && delta != 0) {
            memospriteLevels.merge(dataSlot, delta, Integer::sum);
        }
    }

    /**
     * Raises one of the character's OWN skills addressed by its DATA slot rather than a {@link SkillType}. Used by
     * enhanced/replaced rows that have no enum spelling (1506's slots 8/10/12/18).
     *
     * @param dataSlot the character skill's data slot
     * @param delta    level raise
     */
    public void raiseCharacterDataSlotLevel(int dataSlot, int delta) {
        if (dataSlot > 0 && delta != 0) {
            characterDataSlotLevels.merge(dataSlot, delta, Integer::sum);
        }
    }

    /**
     * @param dataSlot a character skill's data slot
     * @return level raise filed for that data slot
     */
    public int characterDataSlotLevel(int dataSlot) {
        return characterDataSlotLevels.getOrDefault(dataSlot, 0);
    }

    /**
     * Waives the skill-point cost of one data slot for this battle.
     *
     * @param dataSlot the skill's data slot
     */
    public void waiveCost(int dataSlot) {
        if (dataSlot > 0) {
            freeSkillSlots.add(dataSlot);
        }
    }

    /**
     * Waives the skill-point cost of one cast of a data slot.
     *
     * @param dataSlot the skill's data slot
     */
    public void waiveNextCost(int dataSlot) {
        if (dataSlot > 0) {
            nextFreeSkillSlots.add(dataSlot);
        }
    }

    /**
     * @param dataSlot the skill's data slot
     * @return whether that slot costs no skill points this battle
     */
    public boolean waivesCost(int dataSlot) {
        return freeSkillSlots.contains(dataSlot) || nextFreeSkillSlots.contains(dataSlot);
    }

    /**
     * Consumes a one-use waiver when that data slot is settled. Permanent waivers are left untouched.
     *
     * @param dataSlot the skill's data slot
     * @return whether this cast costs no skill point
     */
    public boolean consumeWaivedCost(int dataSlot) {
        if (nextFreeSkillSlots.remove(dataSlot)) {
            return true;
        }
        return freeSkillSlots.contains(dataSlot);
    }

    /**
     * @param dataSlot the memosprite data slot
     * @return the level raise
     */
    public int memospriteLevel(int dataSlot) {
        return memospriteLevels.getOrDefault(dataSlot, 0);
    }

    /**
     * @param slot the skill slot
     * @return the level raise
     */
    public int level(SkillType slot) {
        return slot == null ? 0 : levels.getOrDefault(slot, 0);
    }

    /**
     * Clears EVERY per-battle raise a new battle must not inherit: both level maps, the extra hit segments and
     * the row multipliers.
     *
     * <p>It used to clear only the two level maps, so a combatant put into a second battle carried the first
     * one's extra hit segments and its raised row share with it - even though this class's own javadoc and
     * {@link MultiplierAmendment}'s both call those per-battle bookkeeping "exactly like the level raises".
     * Measured: 2 extra segments and a x1.5 row share survived a second {@code startBattle()}.
     */
    public void clearForNewBattle() {
        levels.clear();
        memospriteLevels.clear();
        characterDataSlotLevels.clear();
        freeSkillSlots.clear();
        nextFreeSkillSlots.clear();
        hitBonus.clear();
        multipliers.clear();
    }
    /**
     * One 「伤害倍率提高 N%」 clause on a slot's row share, with an optional enemy-count window.
     *
     * <p>Kept HERE (not on the combatant) because it is per-battle bookkeeping about skill slots, exactly like the level
     * raises above - and because {@code CanHitCompositionTest} refuses raw collections on the combatant.
     */
    public record MultiplierAmendment(double percent, Integer minEnemies, Integer maxEnemies) {
        boolean applies(int livingEnemies) {
            return (minEnemies == null || livingEnemies >= minEnemies)
                    && (maxEnemies == null || livingEnemies <= maxEnemies);
        }
    }

    private final Map<SkillType, List<MultiplierAmendment>> multipliers = new HashMap<>();

    /**
     * Files 「<b>that slot's</b> damage multiplier is raised by {@code percent}」 (2.4 = ×3.4).
     *
     * <p>Several clauses may be filed for one slot; at read time the ones whose enemy-count window holds are ADDED
     * (content uses disjoint windows - the tiers of one sentence - which is why a sum is the right reading).
     *
     * @param slot       the skill slot
     * @param percent    the share the row is raised by
     * @param minEnemies lower enemy-count bound, or {@code null}
     * @param maxEnemies upper enemy-count bound, or {@code null}
     */
    public void raiseMultiplier(SkillType slot, double percent, Integer minEnemies, Integer maxEnemies) {
        if (slot == null) {
            return;
        }
        multipliers.computeIfAbsent(slot, key -> new java.util.ArrayList<>())
                .add(new MultiplierAmendment(percent, minEnemies, maxEnemies));
    }

    /**
     * @param slot          the skill slot
     * @param livingEnemies how many enemies are alive right now
     * @return the factor that slot's row share is multiplied by; {@code 1} when nothing applies
     */
    public double multiplier(SkillType slot, int livingEnemies) {
        List<MultiplierAmendment> filed = multipliers.get(slot);
        if (filed == null) {
            return 1;
        }
        double factor = 1;
        for (MultiplierAmendment amendment : filed) {
            if (amendment.applies(livingEnemies)) {
                factor += amendment.percent();
            }
        }
        return factor;
    }

}
