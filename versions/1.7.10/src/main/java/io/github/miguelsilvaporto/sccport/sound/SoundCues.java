/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound cues adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * calls in gear/BladeAbilities, BowAbilities, ExoEvents, GearEvents, ModuleEvents,
 * PlasmaSickleEntity, ShieldEvents, StarArrowEntity, StellarBladeItem, StellarBowItem,
 * StellarExoItem, StarAnvilMenu, ModuleActionPayload, ModuleSounds, GearChargeWarning,
 * GearLook, NetworkHum, JobSounds, GreatCrafterBlockEntity, UpgradeEffect and QuarrySurveyItem.
 * Volumes and pitches are the original values (in the original argument order).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every fixed volume/pitch cue of the ported feature set plus the original dynamic formulas. */
public final class SoundCues {

    public static final float JOB_VOLUME_DEFAULT = 0.6F;
    public static final long JOB_GAP_MS = 500L;

    private static final Map<String, SoundCue> ALL = new LinkedHashMap<String, SoundCue>();

    // Blade abilities (BladeAbilities.java).
    public static final SoundCue BLADE_FLASH_RESONATE = cue(
        "blade.flash.resonate",
        "AMETHYST_BLOCK_RESONATE",
        SccSoundEvents.AMETHYST_RESONATE,
        1.2F,
        1.8F);
    public static final SoundCue BLADE_FLASH_TWINKLE = cue(
        "blade.flash.twinkle",
        "FIREWORK_ROCKET_TWINKLE",
        SccSoundEvents.VANILLA_FIREWORKS_TWINKLE,
        0.8F,
        1.4F);
    public static final SoundCue BLADE_SICKLE_SWEEP = cue(
        "blade.sickle.sweep",
        "PLAYER_ATTACK_SWEEP",
        SccSoundEvents.VANILLA_HIT,
        1.0F,
        0.6F);
    public static final SoundCue BLADE_SICKLE_BEACON = cue(
        "blade.sickle.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.5F,
        2.0F);
    public static final SoundCue BLADE_GRAVITY_SMASH = cue(
        "blade.gravity.smash",
        "MACE_SMASH_GROUND_HEAVY",
        SccSoundEvents.SMASH_GROUND,
        1.0F,
        0.7F);
    public static final SoundCue BLADE_TIMESTOP_BELL = cue(
        "blade.timestop.bell",
        "BELL_RESONATE",
        SccSoundEvents.BELL_RESONATE,
        1.5F,
        0.5F);
    public static final SoundCue BLADE_TIMESTOP_DEACTIVATE = cue(
        "blade.timestop.deactivate",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        1.0F,
        0.6F);

    // Bow abilities (BowAbilities.java).
    public static final SoundCue BOW_FIRE_NORMAL = cue(
        "bow.fire.normal",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.25F,
        2.0F);
    public static final SoundCue BOW_FIRE_BOLT = cue(
        "bow.fire.bolt",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.5F,
        1.6F);
    public static final SoundCue BOW_GRAVITY_SMASH = cue(
        "bow.gravity.smash",
        "MACE_SMASH_GROUND_HEAVY",
        SccSoundEvents.SMASH_GROUND,
        0.8F,
        0.8F);

    // Exo armour (ExoEvents.java).
    public static final SoundCue EXO_RECHARGE_BEACON = cue(
        "exo.recharge.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.25F,
        1.8F);
    public static final SoundCue EXO_FLASH_BLOCK = cue(
        "exo.flash.block",
        "SHIELD_BLOCK",
        SccSoundEvents.VANILLA_IRONGOLEM_HIT,
        0.8F,
        1.4F);
    public static final SoundCue EXO_FLASH_DEACTIVATE = cue(
        "exo.flash.deactivate",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.4F,
        2.0F);
    public static final SoundCue EXO_SWALLOW_TELEPORT = cue(
        "exo.swallow.teleport",
        "ENDERMAN_TELEPORT",
        SccSoundEvents.VANILLA_ENDERMAN_PORTAL,
        0.35F,
        0.5F);

    // Drill vein finish (GearEvents.java).
    public static final SoundCue GEAR_VEIN_DEPLETE = cue(
        "gear.vein.deplete",
        "RESPAWN_ANCHOR_DEPLETE",
        SccSoundEvents.ANCHOR_DEPLETE,
        0.7F,
        0.6F);

    // Critical hit module (ModuleEvents.java).
    public static final SoundCue MODULE_CRIT_HIT = cue(
        "module.crit.hit",
        "PLAYER_ATTACK_CRIT",
        SccSoundEvents.VANILLA_HIT,
        1.0F,
        1.0F);

    // Plasma sickle (PlasmaSickleEntity.java).
    public static final SoundCue SICKLE_HIT_TRIDENT = cue(
        "sickle.hit.trident",
        "TRIDENT_HIT",
        SccSoundEvents.VANILLA_HIT,
        0.6F,
        1.4F);
    public static final SoundCue SICKLE_VANISH_FIZZ = cue(
        "sickle.vanish.fizz",
        "FIRE_EXTINGUISH",
        SccSoundEvents.VANILLA_FIZZ,
        0.35F,
        1.8F);

    // Star shield (ShieldEvents.java).
    public static final SoundCue SHIELD_REFLECT_BLOCK = cue(
        "shield.reflect.block",
        "SHIELD_BLOCK",
        SccSoundEvents.VANILLA_IRONGOLEM_HIT,
        1.0F,
        1.2F);
    public static final SoundCue SHIELD_REFLECT_CHIME = cue(
        "shield.reflect.chime",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        1.0F,
        1.6F);
    public static final SoundCue SHIELD_NOVA_BEACON = cue(
        "shield.nova.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.7F,
        1.9F);

    // Star arrow bolt hit (StarArrowEntity.java).
    public static final SoundCue ARROW_BOLT_HIT = cue(
        "arrow.bolt.hit",
        "AMETHYST_BLOCK_HIT",
        SccSoundEvents.AMETHYST_HIT,
        0.8F,
        1.6F);

    // Item charge chimes.
    public static final SoundCue BLADE_CHARGE_CHIME = cue(
        "blade.charge.chime",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        1.0F,
        0.6F);
    public static final SoundCue BOW_DRAW_CHIME = cue(
        "bow.draw.chime",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        0.5F,
        1.6F);

    // Putting Exo armour on (StellarGear material / StellarExoItem).
    public static final SoundCue ARMOR_EQUIP = cue(
        "armor.equip",
        "ARMOR_EQUIP_NETHERITE",
        SccSoundEvents.VANILLA_HORSE_ARMOR,
        1.0F,
        1.0F);

    // Star Anvil (StarAnvilMenu / BlockStarAnvil).
    public static final SoundCue ANVIL_UPGRADE_TABLE = cue(
        "anvil.upgrade.table",
        "SMITHING_TABLE_USE",
        SccSoundEvents.VANILLA_ANVIL_USE,
        1.0F,
        1.0F);
    public static final SoundCue ANVIL_WINGS_ELYTRA = cue(
        "anvil.wings.elytra",
        "ARMOR_EQUIP_ELYTRA",
        SccSoundEvents.VANILLA_DRAGON_WINGS,
        1.0F,
        1.0F);
    public static final SoundCue ANVIL_OMNI_BEACON = cue(
        "anvil.omni.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.8F,
        1.4F);
    public static final SoundCue ANVIL_RESONANCE_BELL = cue(
        "anvil.resonance.bell",
        "BELL_RESONATE",
        SccSoundEvents.BELL_RESONATE,
        0.7F,
        1.4F);
    public static final SoundCue ANVIL_RESONANCE_AMETHYST = cue(
        "anvil.resonance.amethyst",
        "AMETHYST_BLOCK_RESONATE",
        SccSoundEvents.AMETHYST_RESONATE,
        1.0F,
        1.0F);
    public static final SoundCue ANVIL_MODULE_REMOVE = cue(
        "anvil.module.remove",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.4F,
        1.6F);

    // Module window UI sounds (ModuleSounds.java: forUI(pitch, volume)).
    public static final SoundCue MODULE_SOUNDS_INSTALL_RESONATE = cue(
        "module.sounds.install.resonate",
        "AMETHYST_BLOCK_RESONATE",
        SccSoundEvents.AMETHYST_RESONATE,
        0.9F,
        1.4F);
    public static final SoundCue MODULE_SOUNDS_INSTALL_BEACON = cue(
        "module.sounds.install.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.35F,
        1.8F);
    public static final SoundCue MODULE_SOUNDS_REMOVE_BEACON = cue(
        "module.sounds.remove.beacon",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.45F,
        1.7F);
    public static final SoundCue MODULE_SOUNDS_TOGGLE_ON_BEACON = cue(
        "module.sounds.toggle.on.beacon",
        "BEACON_ACTIVATE",
        SccSoundEvents.BEACON_ACTIVATE,
        0.3F,
        2.0F);
    public static final SoundCue MODULE_SOUNDS_TOGGLE_ON_CHIME = cue(
        "module.sounds.toggle.on.chime",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        0.6F,
        1.6F);
    public static final SoundCue MODULE_SOUNDS_TOGGLE_OFF_BEACON = cue(
        "module.sounds.toggle.off.beacon",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.3F,
        1.5F);
    public static final SoundCue MODULE_SOUNDS_TOGGLE_OFF_CHIME = cue(
        "module.sounds.toggle.off.chime",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        0.6F,
        0.9F);
    public static final SoundCue MODULE_SOUNDS_REFUSED_BASS = cue(
        "module.sounds.refused.bass",
        "NOTE_BLOCK_BASS",
        SccSoundEvents.VANILLA_NOTE_BASS,
        0.5F,
        0.7F);

    // Module action server sounds (ModuleActionPayload / ModuleActionMessage).
    public static final SoundCue MODULE_ACTION_INSTALL_BEACON = cue(
        "module.action.install.beacon",
        "BEACON_POWER_SELECT",
        SccSoundEvents.BEACON_SELECT,
        0.5F,
        1.6F);
    public static final SoundCue MODULE_ACTION_INSTALL_TABLE = cue(
        "module.action.install.table",
        "SMITHING_TABLE_USE",
        SccSoundEvents.VANILLA_ANVIL_USE,
        0.4F,
        1.4F);
    public static final SoundCue MODULE_ACTION_REMOVE_BEACON = cue(
        "module.action.remove.beacon",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.4F,
        1.6F);

    // Charge warning (GearChargeWarning.java).
    public static final SoundCue CHARGE_WARNING_CHIME = cue(
        "charge.warning.chime",
        "NOTE_BLOCK_CHIME",
        SccSoundEvents.NOTE_CHIME,
        0.35F,
        1.4F);

    // Own events / loops.
    public static final SoundCue NETWORK_HUM = cue(
        "network.hum",
        "SccSounds.NETWORK_HUM",
        SccSoundEvents.NETWORK_HUM,
        0.7F,
        1.0F);
    public static final SoundCue WIRELESS_LINK = cue(
        "wireless.link",
        "SccSounds.WIRELESS_LINK",
        SccSoundEvents.WIRELESS_LINK,
        0.7F,
        1.0F);
    public static final SoundCue DRILL_WHIR_START = cue(
        "drill.whir.start",
        "SccSounds.DRILL_WHIR",
        SccSoundEvents.DRILL_WHIR,
        0.01F,
        0.5F);
    public static final SoundCue JOB_DONE = cue(
        "job.done",
        "SccSounds.JOB_DONE",
        SccSoundEvents.JOB_DONE,
        JOB_VOLUME_DEFAULT,
        1.0F);
    public static final SoundCue JOB_STUCK = cue(
        "job.stuck",
        "SccSounds.JOB_STUCK",
        SccSoundEvents.JOB_STUCK,
        JOB_VOLUME_DEFAULT,
        1.0F);

    // Other ported features whose old stand-in was replaced.
    public static final SoundCue MULTIBLOCK_FORMED_ON = cue(
        "multiblock.formed.on",
        "BEACON_ACTIVATE",
        SccSoundEvents.BEACON_ACTIVATE,
        0.8F,
        1.3F);
    public static final SoundCue MULTIBLOCK_FORMED_OFF = cue(
        "multiblock.formed.off",
        "BEACON_DEACTIVATE",
        SccSoundEvents.BEACON_DEACTIVATE,
        0.8F,
        1.3F);
    public static final SoundCue UPGRADE_EFFECT_ANVIL = cue(
        "upgrade.effect.anvil",
        "ANVIL_USE",
        SccSoundEvents.VANILLA_ANVIL_USE,
        0.7F,
        1.4F);
    public static final SoundCue QUARRY_SURVEY_LINK = cue(
        "quarry.survey.link",
        "AMETHYST_BLOCK_CHIME",
        SccSoundEvents.AMETHYST_CHIME,
        0.9F,
        1.4F);

    private SoundCues() {}

    private static SoundCue cue(String id, String original, String target, float volume, float pitch) {
        SoundCue cue = new SoundCue(id, original, target, volume, pitch);
        ALL.put(id, cue);
        return cue;
    }

    public static List<SoundCue> all() {
        return Collections.unmodifiableList(new ArrayList<SoundCue>(ALL.values()));
    }

    public static SoundCue byId(String id) {
        return ALL.get(id);
    }

    // Dynamic pitches of the original calls. The uniform argument is Random.nextFloat() [0,1).

    public static SoundCue sickleHit(int bounces) {
        return new SoundCue(
            "sickle.hit.cluster",
            "AMETHYST_CLUSTER_BREAK",
            SccSoundEvents.AMETHYST_CLUSTER_BREAK,
            1.0F,
            Math.min(2.0F, 1.0F + 0.18F * bounces));
    }

    public static SoundCue starArrowGroundHit(float uniform) {
        return new SoundCue(
            "arrow.ground.hit",
            "AMETHYST_BLOCK_HIT",
            SccSoundEvents.AMETHYST_HIT,
            1.0F,
            1.2F / (uniform * 0.2F + 0.9F));
    }

    public static SoundCue starArrowEntityHit(float uniform) {
        return new SoundCue(
            "arrow.entity.hit",
            "AMETHYST_BLOCK_HIT",
            SccSoundEvents.AMETHYST_HIT,
            1.0F,
            1.2F / (uniform * 0.2F + 0.9F));
    }

    public static SoundCue bowShoot(float uniform, float power) {
        return new SoundCue(
            "bow.shoot",
            "ARROW_SHOOT",
            SccSoundEvents.VANILLA_BOW,
            1.0F,
            1.0F / (uniform * 0.4F + 1.2F) + power * 0.5F);
    }

    public static SoundCue starAnvilTier(int newTier) {
        return new SoundCue(
            "anvil.tier.beacon",
            "BEACON_POWER_SELECT",
            SccSoundEvents.BEACON_SELECT,
            0.8F,
            0.8F + newTier * 0.1F);
    }

    public static SoundCue wingsBoost(int level) {
        return new SoundCue(
            "exo.wings.launch",
            "FIREWORK_ROCKET_LAUNCH",
            SccSoundEvents.VANILLA_FIREWORKS_LAUNCH,
            0.6F,
            0.7F + level * 0.15F);
    }

    public static SoundCue upgradeLevel(float step) {
        return new SoundCue(
            "upgrade.effect.levelup",
            "PLAYER_LEVELUP",
            SccSoundEvents.VANILLA_LEVELUP,
            0.55F,
            0.9F + step * 0.5F);
    }

    public static SoundCue upgradeChime(float step) {
        return new SoundCue(
            "upgrade.effect.chime",
            "AMETHYST_BLOCK_CHIME",
            SccSoundEvents.AMETHYST_CHIME,
            0.5F,
            1.2F + step * 0.6F);
    }
}
