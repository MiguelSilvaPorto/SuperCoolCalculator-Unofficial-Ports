/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure editing model of the recipe flow window, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/CustomFlowDraft.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Mutable working copy of {@link RecipeFlow} used by the flow window and its tests. */
public final class CustomFlowDraft {

    public static final String[] TEMPLATES = { "fusion", "pedestals", "center_last", "redstone", "two_waves", "reset" };

    public final int[] target = new int[RecipeFlow.MAX_INPUTS];
    public final int[] slot = new int[RecipeFlow.MAX_INPUTS];
    public final int[] wave = new int[RecipeFlow.MAX_INPUTS];
    public final int[] fluidTarget = new int[RecipeFlow.MAX_FLUIDS];
    public int waveDelay;
    public boolean waitEmpty;
    public int maxWait;
    public int resultFrom;
    public int redstoneOut;
    public int redstoneIn;
    public int energy;
    public int batch;
    public int priority;
    public int cycle;
    public String name = "";
    public ItemKey icon;

    public CustomFlowDraft() {
        reset();
    }

    public void reset() {
        Arrays.fill(target, RecipeFlow.TARGET_MACHINE);
        Arrays.fill(slot, -1);
        Arrays.fill(wave, 0);
        Arrays.fill(fluidTarget, 0);
        waveDelay = 0;
        waitEmpty = false;
        maxWait = 0;
        resultFrom = 0;
        redstoneOut = 0;
        redstoneIn = 0;
        energy = 0;
        batch = 0;
        priority = 0;
        cycle = 0;
        name = "";
        icon = null;
    }

    public CustomFlowDraft copy() {
        CustomFlowDraft copy = new CustomFlowDraft();
        copy.set(this);
        return copy;
    }

    public void set(CustomFlowDraft other) {
        if (other == null) {
            reset();
            return;
        }
        System.arraycopy(other.target, 0, target, 0, target.length);
        System.arraycopy(other.slot, 0, slot, 0, slot.length);
        System.arraycopy(other.wave, 0, wave, 0, wave.length);
        System.arraycopy(other.fluidTarget, 0, fluidTarget, 0, fluidTarget.length);
        waveDelay = other.waveDelay;
        waitEmpty = other.waitEmpty;
        maxWait = other.maxWait;
        resultFrom = other.resultFrom;
        redstoneOut = other.redstoneOut;
        redstoneIn = other.redstoneIn;
        energy = other.energy;
        batch = other.batch;
        priority = other.priority;
        cycle = other.cycle;
        name = other.name;
        icon = other.icon;
    }

    public void resetRoutes() {
        Arrays.fill(target, RecipeFlow.TARGET_MACHINE);
        Arrays.fill(slot, -1);
        Arrays.fill(wave, 0);
        Arrays.fill(fluidTarget, 0);
    }

    public void clearInput(int index) {
        if (index < 0 || index >= RecipeFlow.MAX_INPUTS) {
            return;
        }
        target[index] = RecipeFlow.TARGET_MACHINE;
        slot[index] = -1;
        wave[index] = 0;
    }

    public RecipeFlow.Route route(int index) {
        if (index < 0 || index >= RecipeFlow.MAX_INPUTS) {
            return RecipeFlow.Route.DEFAULT;
        }
        return new RecipeFlow.Route(target[index], slot[index], wave[index]);
    }

    public void setRoute(int index, RecipeFlow.Route route) {
        if (index < 0 || index >= RecipeFlow.MAX_INPUTS || route == null) {
            return;
        }
        target[index] = route.target();
        slot[index] = route.slot();
        wave[index] = route.wave();
    }

    public void load(RecipeFlow flow) {
        reset();
        if (flow == null) {
            return;
        }
        for (int i = 0; i < RecipeFlow.MAX_INPUTS; i++) {
            setRoute(i, flow.route(i));
        }
        for (int i = 0; i < RecipeFlow.MAX_FLUIDS; i++) {
            fluidTarget[i] = flow.fluidTarget(i);
        }
        waveDelay = flow.waveDelay();
        waitEmpty = flow.waitEmpty();
        maxWait = flow.maxWait();
        resultFrom = flow.resultFrom();
        redstoneOut = flow.redstoneOut();
        redstoneIn = flow.redstoneIn();
        energy = flow.energy();
        batch = flow.batch();
        priority = flow.priority();
        cycle = flow.cycle();
        name = flow.name();
        icon = flow.icon();
    }

    /** Builds the stored flow for the inputs and fluids that actually exist in the recipe. */
    public RecipeFlow build(List<Integer> usedInputs, List<Integer> usedFluids) {
        List<RecipeFlow.Route> routes = new ArrayList<RecipeFlow.Route>();
        if (usedInputs != null) {
            for (Integer index : usedInputs) {
                routes.add(index == null ? RecipeFlow.Route.DEFAULT : route(index.intValue()));
            }
        }
        List<Integer> targets = new ArrayList<Integer>();
        if (usedFluids != null) {
            for (Integer index : usedFluids) {
                targets.add(Integer.valueOf(index == null ? 0 : fluidTarget[index.intValue()]));
            }
        }
        return new RecipeFlow(
            routes,
            targets,
            waveDelay,
            waitEmpty,
            maxWait,
            resultFrom,
            redstoneOut,
            redstoneIn,
            energy,
            batch,
            priority,
            cycle,
            name,
            icon);
    }

    /** True when a setting or a used route differs from the defaults; controls the Flow button glow. */
    public boolean anySet(boolean[] usedInputs) {
        if (usedInputs != null) {
            for (int i = 0; i < RecipeFlow.MAX_INPUTS && i < usedInputs.length; i++) {
                if (usedInputs[i] && !route(i).isDefault()) {
                    return true;
                }
            }
        }
        for (int value : fluidTarget) {
            if (value != 0) {
                return true;
            }
        }
        return waveDelay != 0 || waitEmpty
            || maxWait != 0
            || resultFrom != 0
            || redstoneOut != 0
            || redstoneIn != 0
            || energy != 0
            || batch != 0
            || priority != 0
            || cycle != 0
            || !name.isEmpty()
            || icon != null;
    }

    /**
     * Applies one of the six original templates to the used input fields. A template never
     * touches fields without an ingredient; reset keeps name and icon.
     */
    public void apply(String template, boolean[] usedInputs) {
        if (template == null) {
            return;
        }
        int first = -1;
        int last = -1;
        int length = usedInputs == null ? 0 : Math.min(usedInputs.length, RecipeFlow.MAX_INPUTS);
        for (int i = 0; i < length; i++) {
            if (usedInputs[i]) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
        }
        if ("fusion".equals(template)) {
            resetRoutes();
            for (int i = 0; i < length; i++) {
                if (usedInputs[i] && i != first) {
                    target[i] = RecipeFlow.TARGET_SPREAD;
                }
            }
            redstoneOut = RecipeFlow.RS_OUT_PULSE;
            batch = 1;
        } else if ("pedestals".equals(template)) {
            resetRoutes();
            for (int i = 0; i < length; i++) {
                if (usedInputs[i] && i != first) {
                    target[i] = RecipeFlow.TARGET_SPREAD;
                }
            }
            batch = 1;
        } else if ("center_last".equals(template)) {
            resetRoutes();
            for (int i = 0; i < length; i++) {
                if (usedInputs[i] && i != first) {
                    target[i] = RecipeFlow.TARGET_SPREAD;
                }
            }
            if (first >= 0) {
                wave[first] = 1;
            }
            waveDelay = 10;
            batch = 1;
        } else if ("redstone".equals(template)) {
            resetRoutes();
            redstoneOut = RecipeFlow.RS_OUT_HOLD;
            batch = 1;
        } else if ("two_waves".equals(template)) {
            resetRoutes();
            if (last >= 0 && last != first) {
                wave[last] = 1;
            }
            waveDelay = 20;
            batch = 1;
        } else {
            String keepName = name;
            ItemKey keepIcon = icon;
            reset();
            name = keepName;
            icon = keepIcon;
        }
    }
}
