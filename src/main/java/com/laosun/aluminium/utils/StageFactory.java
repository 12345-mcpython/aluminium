package com.laosun.aluminium.utils;

import com.laosun.aluminium.battle.WaveManager;
import com.laosun.aluminium.content.Constant;
import com.laosun.aluminium.content.GameData;
import com.laosun.aluminium.data.EndgameModes;
import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.data.StageBuffs;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.Path;
import com.laosun.aluminium.equipment.RelicSuit;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.model.StageBean;
import com.laosun.aluminium.model.WeaponData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;

/**
 * Stage factory: given a {@code stage_id}, assemble a {@link Battle} that is ready to fight.
 *
 * <pre>{@code
 * Battle battle = StageFactory.load(103201);
 * while (!battle.isOver()) {
 *     battle.stepForward();   // currentMove = the current actor
 *     battle.beforeMove();
 *     // …take the action…
 *     battle.afterMove();
 *     if (battle.getWaveManager().isCurrentWaveCleared()
 *             && battle.getWaveManager().hasNextWave()) {
 *         battle.getWaveManager().nextWave();
 *         battle.processRequests();
 *     }
 * }
 * }</pre>
 *
 * <p>Difficulty comes from the stage itself: {@code StageBean}'s {@code hardLevelGroup} +
 * {@code level} are fed straight to
 * {@link com.laosun.aluminium.entity.EnemyFactory#create(int, int, int)}, so "the same monster is
 * not equally strong in different stages" is decided by the data and the caller does not need to
 * pass any multiplier.
 *
 * <p>Note: <b>The team is real</b>: {@link #load(int)} builds the 4-character team with
 * {@link #realTeam()}, which goes through {@code CharacterFactory} (real stat sheet, path, element,
 * energy cap, real skill slots), equips each character with a light cone of its own path from
 * {@code weapons.json}, and - with a real relic suit - its 4-piece and 2-piece set bonuses
 * are applied ({@link #referenceRelics()}). Earlier this method used a placeholder team built from
 * {@code Character.fromAttributes}.
 */
public final class StageFactory {

    /**
     * The level the assembled team is built at.
     *
     * <p>80 is the current cap, so the team is a "fully levelled" reference team: the point is
     * to fight with real sheets, and a mid-level team would make any disagreement with the data harder
     * to spot.
     */
    private static final int TEAM_LEVEL = 80;

    /**
     * The light cone level. Same reasoning as {@link #TEAM_LEVEL}.
     */
    private static final int WEAPON_LEVEL = 80;

    /**
     * The star rating of the reference team's relics: 5, because that is what the 5-star cavern and planar
     * sets come in and what a "reference" build means in this game.
     */
    private static final int RELIC_STAR = 5;

    /**
     * The relic level: 15 is the cap, matching {@link #TEAM_LEVEL} and {@link #WEAPON_LEVEL}.
     */
    private static final int RELIC_LEVEL = 15;

    /**
     * The cavern set the reference team wears: 102, <b>Musketeer of Wild Wheat</b>.
     *
     * <p>Chosen because both its tiers are plain stats in the data - 2 pieces grant +12% ATK, 4 pieces
     * another +6% SPD - so the team exercises a real 4-piece bonus end to end instead of a bonus that is
     * only a named ability the engine cannot run yet (most 4-piece bonuses are exactly that; see
     * {@code RelicSet.Effect#hasAbility()}).
     */
    private static final int CAVERN_SET = 102;

    /**
     * The planar ornament set: 301, <b>Space Sealing Station</b> (+12% ATK at 2 pieces).
     *
     * <p>A character-agnostic choice: the planar sets' second tier is an ability in every case, and of the
     * stat-only first tiers this one is the general-purpose one. See {@link RelicFactory} for why the
     * sphere's main attribute is ATK% here rather than an element boost.
     */
    private static final int PLANAR_SET = 301;

    /**
     * The reference team: Jing Yuan / Seele / Clara / Natasha.
     *
     * <p>Chosen to cover four different paths (Erudition / Hunt / Destruction / Abundance) and four
     * different roles, so that a stage battle exercises more than one damage shape.
     *
     * <p>A fixed roster is deliberate for now: assembling a team from an arbitrary pool needs
     * team-building rules the project does not have, and the point of this task is "the stage uses
     * real characters", not "the game picks a team".
     */
    private static final int[] TEAM = {
            1204,   // Jing Yuan - Erudition, thunder, 130 energy
            1102,   // Seele - Hunt, quantum, 120
            1107,   // Clara - Destruction, physical, 110
            1105,   // Natasha - Abundance, physical, 90
    };

    private StageFactory() {
    }

    /**
     * Assemble a battle already under way from a stage id: the real team is in place, wave 1 has
     * entered and been ordered onto the action bar.
     *
     * <p>Callers who want a fixed seed should use {@link #load(int, List, Random)}.
     *
     * @param stageId stage id (see {@code StageBean})
     * @return a battle that can be {@code stepForward()}ed right away
     * @throws IllegalArgumentException if the stage does not exist (including the case where
     *                                  {@code stage.json} has not been generated)
     */
    public static Battle load(int stageId) {
        return load(GameData.DEFAULT, stageId);
    }

    /**
     * The same, reading the spawned monsters from a chosen data pack.
     *
     * @param data    the data pack
     * @param stageId the stage id
     * @return the battle
     */
    public static Battle load(GameData data, int stageId) {
        return load(data, stageId, realTeam(data), new Random());
    }

    /**
     * Assemble a battle from a stage id plus the given team/random source.
     *
     * @param stageId stage id
     * @param team    our team (must not be empty)
     * @param rng     random source; a fixed seed makes the whole battle reproducible
     * @return a battle that can be {@code stepForward()}ed right away
     * @throws IllegalArgumentException if the stage does not exist or the team is empty
     */
    public static Battle load(int stageId, List<Character> team, Random rng) {
        return load(GameData.DEFAULT, stageId, team, rng);
    }

    /**
     * The same, reading the spawned monsters from a chosen data pack.
     *
     * @param data    the data pack
     * @param stageId the stage id
     * @param team    our team
     * @param rng     the random source
     * @return the battle
     */
    public static Battle load(GameData data, int stageId, List<Character> team, Random rng) {
        return load(data, stageId, team, rng, null, null);
    }

    /**
     * Assembles a stage battle with stated technique releases and a hook that runs after the first wave's
     * monsters exist but before the opening hooks.
     *
     * <p>The hook exists for a caller that must declare the entrance: a map basic attack has to name the very
     * monster object that is about to enter, and the declaration is read durably by {@code startBattle()}.
     * The wave is prepared first and entered after the opening, so its monsters receive the same
     * {@code ENEMY_ENTERED} and {@code WAVE_START} events as in any other stage battle.
     *
     * @param data        the data pack
     * @param stageId     the stage id
     * @param team        our team (must not be empty)
     * @param rng         the random source; a fixed seed makes the battle reproducible
     * @param techniques  which characters released their technique, or {@code null} for none
     * @param beforeStart called with the battle and the prepared first-wave monsters, or {@code null}
     * @return a battle that is already under way
     */
    public static Battle load(GameData data, int stageId, List<Character> team, Random rng,
                              Battle.Techniques techniques, BiConsumer<Battle, List<Enemy>> beforeStart) {
        StageBean stage = requireStage(stageId);
        if (team == null || team.isEmpty()) {
            throw new IllegalArgumentException("the team must not be empty (stage " + stageId + ")");
        }
        // the enemy team starts as an empty list: monsters are prepared by the WaveManager and enter after the opening
        Battle battle = new Battle(team, new ArrayList<>(), rng == null ? new Random() : rng, data, techniques);
        applyStageRules(battle, stageId);
        WaveManager waves = new WaveManager(battle, stage, data,
                GluttonyRules.stage(stageId));
        if (!waves.prepareNextWave()) {
            throw new IllegalArgumentException("stage " + stageId + " has no monsters in any wave");
        }
        if (beforeStart != null) {
            beforeStart.accept(battle, waves.preparedEnemies());
        }
        battle.startBattle();
        waves.enterPreparedWave();
        battle.processRequests();          // monsters entering is a "queued entry": it MUST be settled once before they go on the action bar
        return battle;
    }

    /**
     * Applies the catalog rules that belong to a stage battle: its round limit and its trigger-DSL effect tables.
     *
     * @param battle  the battle being assembled
     * @param stageId the stage it was assembled from
     */
    public static void applyStageRules(Battle battle, int stageId) {
        if (EndgameModes.hasStage(stageId)) {
            battle.setRoundLimit(EndgameModes.roundsOf(stageId));
            for (String effect : EndgameModes.effectsOf(stageId)) {
                com.laosun.aluminium.trigger.TriggerTable table = StageBuffs.of(effect);
                if (!table.isEmpty()) {
                    battle.registerStageTable(table);
                }
            }
        }
    }

    /**
     * Get the stage data.
     *
     * @param stageId stage id
     * @return the stage data
     * @throws IllegalArgumentException if the stage does not exist, or the data file was not generated
     */
    public static StageBean requireStage(int stageId) {
        StageBean stage = Constant.stages().get(stageId);
        if (stage == null) {
            throw new IllegalArgumentException(Constant.stages().isEmpty()
                    ? "stage data not loaded (stage.json is generator output; see the generator section of the README)"
                    : "unknown stage id: " + stageId);
        }
        return stage;
    }

    /**
     * Whether the stage exists (and its data has been generated).
     */
    public static boolean hasStage(int stageId) {
        return Constant.stages().containsKey(stageId);
    }

    /**
     * The real 4-character reference team, each with a light cone of its own path and a real
     * relic suit.
     *
     * <p>Every member comes from {@link CharacterFactory#create(int, int)}, so it carries a real stat
     * sheet (level scaling, traces), path, element, aggro, energy cap, real skill slots and
     * its data-driven trigger table and stack resources.
     *
     * <p><b>On the light cones</b>: the cone is picked by path (the same key
     * {@code Path.fromMt} uses for characters), and the <b>smallest matching id</b> wins. That rule is
     * arbitrary but deterministic, which matters more here than "which cone is best": a
     * non-deterministic pick would make every stage battle irreproducible. Note: Only the cone's
     * <b>panel</b> is applied - its passive is not (a weapon passive needs the buff system).
     *
     * <p><b>On the relics</b>: every member wears the same {@link #referenceRelics()} build - four
     * pieces of Musketeer of Wild Wheat (set 102) plus two pieces of Space Sealing Station (set 301) - so
     * both a 4-piece and a 2-piece set bonus are live on every sheet. The build is a pure function of the
     * data ({@link RelicFactory}), with no rolled main attributes and no rolled sub-stats, because a
     * non-deterministic build would make every stage battle irreproducible in exactly the way the cone
     * choice above is designed to avoid. Note: An <b>ability</b>-type set bonus is still not applied: the
     * engine has no ability interpreter (see the class docs of {@code RelicSuit}).
     *
     * @return a fresh team; each call builds new characters and new relics, so two calls never share state
     */
    public static List<Character> realTeam() {
        return realTeam(GameData.DEFAULT);
    }

    /**
     * The same team, read from a chosen data pack.
     *
     * @param data the data pack
     * @return a fresh team
     */
    public static List<Character> realTeam(GameData data) {
        List<Character> team = new ArrayList<>();
        for (int cid : TEAM) {
            // The cone is chosen before the character is built: the stat-sheet pipeline consumes
            // the weapon during build(), so assigning it afterwards would set the field but never
            // reach the sheet (see CharacterFactory.create's weapon overload).
            //
            // The path comes straight from the data rather than from a throwaway character just to
            // read it back.
            Path path = Path.fromMt(CharacterFactory.data(data, cid).mt());
            team.add(CharacterFactory.create(data, cid, TEAM_LEVEL, true, samePathWeapon(data, path),
                    referenceRelics()));
        }
        return team;
    }

    /**
     * The relic build the reference team wears: a 4-piece cavern set plus a 2-piece planar ornament set,
     * both at {@link #RELIC_STAR}/{@link #RELIC_LEVEL}, from the real set data.
     *
     * <p>Public because "what is the reference team actually wearing" is something a test (or a reader
     * comparing two runs) should be able to ask without rebuilding it by hand; the sets themselves are
     * documented on {@link #CAVERN_SET} and {@link #PLANAR_SET}.
     *
     * @return a fresh suit on every call, so no two characters share mutable relic state
     */
    public static RelicSuit referenceRelics() {
        return RelicFactory.combinedSuit(RELIC_STAR, RELIC_LEVEL, CAVERN_SET, PLANAR_SET);
    }

    /**
     * The light cone used for a path: the highest rarity, ties broken by the smallest weapon id.
     *
     * <p>Rarity first because a level-80 team holding a 3-star starter cone would be a strange
     * reference team; the id tie-break then makes the choice deterministic, which matters more here
     * than "which cone is best" - a non-deterministic pick would make every stage battle
     * irreproducible.
     *
     * <p>Note: Only the cone's <b>panel</b> is applied. Its passive is not: a weapon passive needs the
     * buff system.
     *
     * @param path the character's path
     * @return the cone, or {@code null} when no weapon of that path exists (the caller then leaves the
     * character unequipped rather than failing - a weapon is not required to fight)
     */
    static Weapon samePathWeapon(Path path) {
        return samePathWeapon(GameData.DEFAULT, path);
    }

    /**
     * The same pick against a chosen data pack.
     *
     * @param data the data pack
     * @param path the character's path
     * @return the cone, or {@code null}
     */
    static Weapon samePathWeapon(GameData data, Path path) {
        if (path == null || path == Path.OTHER) {
            return null;
        }
        int bestId = -1;
        int bestRarity = Integer.MIN_VALUE;
        for (Map.Entry<Integer, WeaponData> entry : data.weapons().entrySet()) {
            WeaponData weaponData = entry.getValue();
            if (weaponData == null || weaponData.type() == null) {
                continue;
            }
            // `weapons.json` stores the path in `type`, using the same words as `Path`'s mt values
            // ("all"/"single"/"destruction"/"healing"/...), so Path is the join key rather than a
            // second hand-written table.
            if (Path.fromMt(weaponData.type()) != path) {
                continue;
            }
            if (weaponData.rarity() > bestRarity
                    || (weaponData.rarity() == bestRarity && entry.getKey() < bestId)) {
                bestRarity = weaponData.rarity();
                bestId = entry.getKey();
            }
        }
        return bestId < 0 ? null : Weapon.build(bestId, WEAPON_LEVEL);
    }
}
