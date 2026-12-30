/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound event names of the original 1.7.3 and the 1.7.10 sound mappings adapted from
 * Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), network/SccSounds.java and the
 * SoundEvents uses in the tool, armour and network classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.SccPort;

/** Every sound event the port names, and the 1.7.10 replacement of each modern SoundEvents use. */
public final class SccSoundEvents {

    public static final String NAMESPACE = SccPort.MODID;
    public static final String FX_NAMESPACE = "scc_fx";

    // Own sound events of the original mod (files copied from 1.7.3).
    public static final String TERMINAL_OPEN = event("terminal_open");
    public static final String TERMINAL_CLOSE = event("terminal_close");
    public static final String UI_CLICK = event("ui_click");
    public static final String ITEM_STORED = event("item_stored");
    public static final String ITEM_TAKEN = event("item_taken");
    public static final String ORDER_PLACED = event("order_placed");
    public static final String FORGE_LASER = event("forge_laser");
    public static final String FORGE_CHARGE = event("forge_charge");
    public static final String FORGE_COMPLETE = event("forge_complete");
    public static final String FORGE_SUPERNOVA = event("forge_supernova");
    public static final String FORGE_COLLAPSE = event("forge_collapse");
    public static final String NETWORK_HUM = event("network_hum");
    public static final String JOB_DONE = event("job_done");
    public static final String JOB_STUCK = event("job_stuck");
    public static final String WIRELESS_LINK = event("wireless_link");
    public static final String DRILL_WHIR = event("drill_whir");
    public static final String GRAVITY_LIFT = event("gravity_lift");
    public static final String WORMHOLE_JUMP = event("wormhole_jump");

    // Sky Harvester events of the original (assets/scc_sky).
    public static final String SKY_HARVESTER_BEAM = "scc_sky:harvester_beam";
    public static final String SKY_HARVESTER_PULSE = "scc_sky:harvester_pulse";
    public static final String SKY_HARVESTER_COLLECT = "scc_sky:harvester_collect";
    public static final String SKY_LENS_INSERT = "scc_sky:lens_insert";

    // Calculated replacement sounds of this port (assets/scc_fx, built by make_sounds.py).
    public static final String AMETHYST_CHIME = fx("amethyst_chime");
    public static final String AMETHYST_RESONATE = fx("amethyst_resonate");
    public static final String AMETHYST_HIT = fx("amethyst_hit");
    public static final String AMETHYST_CLUSTER_BREAK = fx("amethyst_cluster_break");
    public static final String NOTE_CHIME = fx("note_chime");
    public static final String BELL_RESONATE = fx("bell_resonate");
    public static final String BEACON_SELECT = fx("beacon_select");
    public static final String BEACON_ACTIVATE = fx("beacon_activate");
    public static final String BEACON_DEACTIVATE = fx("beacon_deactivate");
    public static final String SMASH_GROUND = fx("smash_ground");
    public static final String ANCHOR_DEPLETE = fx("anchor_deplete");

    // Closest 1.7.10 vanilla sound events used where 1.7.10 has no direct equivalent.
    public static final String VANILLA_ORB = "random.orb";
    public static final String VANILLA_LEVELUP = "random.levelup";
    public static final String VANILLA_HIT = "random.successful_hit";
    public static final String VANILLA_BREAK = "random.break";
    public static final String VANILLA_FIZZ = "random.fizz";
    public static final String VANILLA_BOW = "random.bow";
    public static final String VANILLA_BOWHIT = "random.bowhit";
    public static final String VANILLA_ANVIL_USE = "random.anvil_use";
    public static final String VANILLA_ENDERMAN_PORTAL = "mob.endermen.portal";
    public static final String VANILLA_DRAGON_WINGS = "mob.enderdragon.wings";
    public static final String VANILLA_IRONGOLEM_HIT = "mob.irongolem.hit";
    public static final String VANILLA_HORSE_ARMOR = "mob.horse.armor";
    public static final String VANILLA_PORTAL_TRIGGER = "portal.trigger";
    public static final String VANILLA_NOTE_BASS = "note.bass";
    public static final String VANILLA_FIREWORKS_TWINKLE = "fireworks.twinkle";
    public static final String VANILLA_FIREWORKS_LAUNCH = "fireworks.launch";

    /** Original 1.21.1 SoundEvents name -> sound event played by this 1.7.10 port. */
    public static final Map<String, String> MAPPING;
    /** Every event key in the port's own sounds.json files (scc_unofficial, scc_sky, scc_fx). */
    public static final List<String> ALL_PLAYED_EVENTS;

    static {
        Map<String, String> map = new LinkedHashMap<String, String>();
        map.put("AMETHYST_BLOCK_CHIME", AMETHYST_CHIME);
        map.put("AMETHYST_BLOCK_RESONATE", AMETHYST_RESONATE);
        map.put("AMETHYST_BLOCK_HIT", AMETHYST_HIT);
        map.put("AMETHYST_CLUSTER_BREAK", AMETHYST_CLUSTER_BREAK);
        map.put("AMETHYST_BLOCK_BREAK", AMETHYST_CLUSTER_BREAK);
        map.put("RESPAWN_ANCHOR_CHARGE", ANCHOR_DEPLETE);
        map.put("PORTAL_TRIGGER", VANILLA_PORTAL_TRIGGER);
        map.put("ENDER_PEARL_THROW", VANILLA_BOW);
        map.put("ENDER_DRAGON_FLAP", VANILLA_DRAGON_WINGS);
        map.put("BEACON_POWER_SELECT", BEACON_SELECT);
        map.put("BEACON_ACTIVATE", BEACON_ACTIVATE);
        map.put("BEACON_DEACTIVATE", BEACON_DEACTIVATE);
        map.put("BELL_RESONATE", BELL_RESONATE);
        map.put("NOTE_BLOCK_CHIME", NOTE_CHIME);
        map.put("NOTE_BLOCK_BASS", VANILLA_NOTE_BASS);
        map.put("MACE_SMASH_GROUND_HEAVY", SMASH_GROUND);
        map.put("RESPAWN_ANCHOR_DEPLETE", ANCHOR_DEPLETE);
        map.put("TRIDENT_HIT", VANILLA_HIT);
        map.put("ARMOR_EQUIP_NETHERITE", VANILLA_HORSE_ARMOR);
        map.put("SHIELD_BLOCK", VANILLA_IRONGOLEM_HIT);
        map.put("PLAYER_ATTACK_SWEEP", VANILLA_HIT);
        map.put("PLAYER_ATTACK_CRIT", VANILLA_HIT);
        map.put("SMITHING_TABLE_USE", VANILLA_ANVIL_USE);
        map.put("ARMOR_EQUIP_ELYTRA", VANILLA_DRAGON_WINGS);
        map.put("FIREWORK_ROCKET_TWINKLE", VANILLA_FIREWORKS_TWINKLE);
        map.put("FIREWORK_ROCKET_LAUNCH", VANILLA_FIREWORKS_LAUNCH);
        map.put("ENDERMAN_TELEPORT", VANILLA_ENDERMAN_PORTAL);
        map.put("FIRE_EXTINGUISH", VANILLA_FIZZ);
        map.put("ARROW_SHOOT", VANILLA_BOW);
        map.put("ARROW_HIT", VANILLA_BOWHIT);
        map.put("UI_BUTTON_CLICK", UI_CLICK);
        MAPPING = Collections.unmodifiableMap(map);
        ALL_PLAYED_EVENTS = Collections.unmodifiableList(
            Arrays.asList(
                TERMINAL_OPEN,
                TERMINAL_CLOSE,
                UI_CLICK,
                ITEM_STORED,
                ITEM_TAKEN,
                ORDER_PLACED,
                FORGE_LASER,
                FORGE_CHARGE,
                FORGE_COMPLETE,
                FORGE_SUPERNOVA,
                FORGE_COLLAPSE,
                NETWORK_HUM,
                JOB_DONE,
                JOB_STUCK,
                WIRELESS_LINK,
                DRILL_WHIR,
                GRAVITY_LIFT,
                WORMHOLE_JUMP,
                SKY_HARVESTER_BEAM,
                SKY_HARVESTER_PULSE,
                SKY_HARVESTER_COLLECT,
                SKY_LENS_INSERT,
                AMETHYST_CHIME,
                AMETHYST_RESONATE,
                AMETHYST_HIT,
                AMETHYST_CLUSTER_BREAK,
                NOTE_CHIME,
                BELL_RESONATE,
                BEACON_SELECT,
                BEACON_ACTIVATE,
                BEACON_DEACTIVATE,
                SMASH_GROUND,
                ANCHOR_DEPLETE));
    }

    private SccSoundEvents() {}

    private static String event(String key) {
        return NAMESPACE + ":" + key;
    }

    private static String fx(String key) {
        return FX_NAMESPACE + ":" + key;
    }
}
