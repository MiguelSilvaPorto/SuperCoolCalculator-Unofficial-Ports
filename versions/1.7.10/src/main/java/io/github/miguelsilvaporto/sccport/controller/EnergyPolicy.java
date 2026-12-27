package io.github.miguelsilvaporto.sccport.controller;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Player choices around machine power, following the user's report #193 (rules 8-12 in
 * {@code notas-maquinas.md}): a machine with its own buffer is never taken for a battery by
 * default, and nothing is drained unless the player says so.
 *
 * <p>
 * Two independent choices exist per block and per block type:
 * <ul>
 * <li>whether it may be used as a <b>battery</b> (source for the network): AUTO follows the
 * block's {@link EnergyEndpoint.Kind}; YES makes the player's choice override a machine that
 * is really a battery bank; NO keeps even a battery out of the loop ("the batteries that feed
 * the network must stay out of the loop" is handled by leaving them out of the pool);</li>
 * <li>whether it is <b>fed</b> (consumer): ALWAYS, NEVER or DECIDE (left alone unless the
 * machine itself is wired as a consumer). A linked block is always fed.</li>
 * </ul>
 */
public final class EnergyPolicy {

    public enum FeedMode {
        DECIDE,
        ALWAYS,
        NEVER
    }

    public enum BatteryChoice {
        AUTO,
        YES,
        NO
    }

    /** 1.7.10 has no block tags: players and pack makers sort a block or a whole mod here. */
    public enum ClassRule {
        AUTO,
        MACHINE,
        BATTERY,
        NEVER
    }

    private final Map<String, BatteryChoice> blockBattery = new LinkedHashMap<String, BatteryChoice>();
    private final Map<String, BatteryChoice> typeBattery = new LinkedHashMap<String, BatteryChoice>();
    private final Map<String, FeedMode> blockFeed = new LinkedHashMap<String, FeedMode>();
    private final Map<String, FeedMode> typeFeed = new LinkedHashMap<String, FeedMode>();
    private final Map<String, ClassRule> blockClass = new LinkedHashMap<String, ClassRule>();
    private final Map<String, ClassRule> typeClass = new LinkedHashMap<String, ClassRule>();
    private final Map<String, ClassRule> modClass = new LinkedHashMap<String, ClassRule>();
    private final Set<String> linked = new LinkedHashSet<String>();
    private long revision;

    public long revision() {
        return revision;
    }

    private void changed() {
        revision++;
    }

    public void setBatteryForBlock(String blockKey, BatteryChoice choice) {
        if (blockKey == null) {
            return;
        }
        if (choice == null || choice == BatteryChoice.AUTO) {
            blockBattery.remove(blockKey);
        } else {
            blockBattery.put(blockKey, choice);
        }
        changed();
    }

    public void setBatteryForType(String typeKey, BatteryChoice choice) {
        if (typeKey == null) {
            return;
        }
        if (choice == null || choice == BatteryChoice.AUTO) {
            typeBattery.remove(typeKey);
        } else {
            typeBattery.put(typeKey, choice);
        }
        changed();
    }

    public void setFeedForBlock(String blockKey, FeedMode mode) {
        if (blockKey == null) {
            return;
        }
        if (mode == null || mode == FeedMode.DECIDE) {
            blockFeed.remove(blockKey);
        } else {
            blockFeed.put(blockKey, mode);
        }
        changed();
    }

    public void setFeedForType(String typeKey, FeedMode mode) {
        if (typeKey == null) {
            return;
        }
        if (mode == null || mode == FeedMode.DECIDE) {
            typeFeed.remove(typeKey);
        } else {
            typeFeed.put(typeKey, mode);
        }
        changed();
    }

    public void setClassRuleForBlock(String blockKey, ClassRule rule) {
        putRule(blockClass, blockKey, rule);
    }

    public void setClassRuleForType(String typeKey, ClassRule rule) {
        putRule(typeClass, typeKey, rule);
    }

    public void setClassRuleForMod(String modKey, ClassRule rule) {
        putRule(modClass, modKey, rule);
    }

    private void putRule(Map<String, ClassRule> map, String key, ClassRule rule) {
        if (key == null) {
            return;
        }
        if (rule == null || rule == ClassRule.AUTO) {
            map.remove(key);
        } else {
            map.put(key, rule);
        }
        changed();
    }

    /** Block rule first, then the block type, then the mod rule, then AUTO. */
    public ClassRule classRule(String blockKey, String typeKey, String modKey) {
        if (blockKey != null && blockClass.containsKey(blockKey)) {
            return blockClass.get(blockKey);
        }
        if (typeKey != null && typeClass.containsKey(typeKey)) {
            return typeClass.get(typeKey);
        }
        if (modKey != null && modClass.containsKey(modKey)) {
            return modClass.get(modKey);
        }
        return ClassRule.AUTO;
    }

    public Map<String, ClassRule> blockClassRules() {
        return new LinkedHashMap<String, ClassRule>(blockClass);
    }

    public Map<String, ClassRule> modClassRules() {
        return new LinkedHashMap<String, ClassRule>(modClass);
    }

    public void clearClassRules() {
        blockClass.clear();
        typeClass.clear();
        modClass.clear();
        changed();
    }

    public void setLinked(String blockKey, boolean value) {
        if (blockKey == null) {
            return;
        }
        if (value) {
            linked.add(blockKey);
        } else {
            linked.remove(blockKey);
        }
        changed();
    }

    public BatteryChoice batteryChoice(String blockKey, String typeKey) {
        if (blockKey != null && blockBattery.containsKey(blockKey)) {
            return blockBattery.get(blockKey);
        }
        if (typeKey != null && typeBattery.containsKey(typeKey)) {
            return typeBattery.get(typeKey);
        }
        return BatteryChoice.AUTO;
    }

    public FeedMode feedMode(String blockKey, String typeKey) {
        if (blockKey != null && linked.contains(blockKey)) {
            return FeedMode.ALWAYS;
        }
        if (blockKey != null && blockFeed.containsKey(blockKey)) {
            return blockFeed.get(blockKey);
        }
        if (typeKey != null && typeFeed.containsKey(typeKey)) {
            return typeFeed.get(typeKey);
        }
        return FeedMode.DECIDE;
    }

    /**
     * Whether this endpoint may be drained as a battery. With AUTO only a battery-kind endpoint
     * qualifies; a machine with its own buffer is never used as a battery. The player can
     * override per block or per type.
     */
    public boolean isBattery(EnergyEndpoint endpoint, String blockKey, String typeKey) {
        if (endpoint == null) {
            return false;
        }
        BatteryChoice choice = batteryChoice(blockKey, typeKey);
        if (choice == BatteryChoice.YES) {
            return true;
        }
        if (choice == BatteryChoice.NO) {
            return false;
        }
        return endpoint.kind() == EnergyEndpoint.Kind.BATTERY;
    }

    /** Whether a machine may be fed from the network. Links and ALWAYS win; NEVER wins over AUTO. */
    public boolean shouldFeed(EnergyEndpoint endpoint, String blockKey, String typeKey) {
        if (endpoint == null) {
            return false;
        }
        if (endpoint.kind() == EnergyEndpoint.Kind.BATTERY) {
            return false;
        }
        FeedMode mode = feedMode(blockKey, typeKey);
        return mode == FeedMode.ALWAYS;
    }

    /** Human-readable reason for the list/tooltip, in English; the GUI maps it to lang keys. */
    public String reasonFor(EnergyEndpoint endpoint, String blockKey, String typeKey) {
        if (endpoint == null) {
            return "unknown";
        }
        BatteryChoice battery = batteryChoice(blockKey, typeKey);
        if (battery == BatteryChoice.YES) {
            return "player chose battery";
        }
        if (battery == BatteryChoice.NO) {
            return "player chose not battery";
        }
        if (blockKey != null && linked.contains(blockKey)) {
            return "linked - always fed";
        }
        FeedMode feed = feedMode(blockKey, typeKey);
        if (feed == FeedMode.ALWAYS) {
            return "player chose always feed";
        }
        if (feed == FeedMode.NEVER) {
            return "player chose never feed";
        }
        if (endpoint.kind() == EnergyEndpoint.Kind.MACHINE) {
            return "machine with its own buffer - not a battery";
        }
        return "battery storage";
    }
}
