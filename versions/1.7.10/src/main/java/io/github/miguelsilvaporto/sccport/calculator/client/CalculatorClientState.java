/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side calculator requests, answer validation hand-off and latest recipe scan state.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorActionMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorAnswerData;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorAnswerMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorChoiceMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorCodec;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorLimits;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorNetwork;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorRequestMessage;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgress;
import io.github.miguelsilvaporto.sccport.order.OrderWire;

/** Client side calculator requests and answer check. */
@SideOnly(Side.CLIENT)
public final class CalculatorClientState {

    public interface Listener {

        void onAnswer(CalculatorAnswerData data);
    }

    private static volatile Listener listener;
    private static volatile RecipeProgress progress = new RecipeProgress(RecipeProgress.NONE, 0, 0, 0);
    private static int nonceCounter;

    private CalculatorClientState() {}

    public static void setListener(Listener next) {
        listener = next;
    }

    public static void clearListener(Listener expected) {
        if (expected != null && listener == expected) {
            listener = null;
        }
    }

    public static RecipeProgress progress() {
        return progress;
    }

    public static void acceptProgress(RecipeProgress next) {
        if (next != null) {
            progress = next;
        }
    }

    private static int nextNonce() {
        synchronized (CalculatorClientState.class) {
            nonceCounter++;
            if (nonceCounter <= 0) {
                nonceCounter = 1;
            }
            return nonceCounter;
        }
    }

    /** Sends one calculator request and returns its nonce (0 when the player is missing). */
    public static int request(ItemStack target, long amount) {
        int nonce = nextNonce();
        CalculatorNetwork.sendToServer(CalculatorRequestMessage.forItem(nonce, target, amount), ClientNetwork.player());
        return nonce;
    }

    public static void action(byte operation) {
        CalculatorNetwork.sendToServer(CalculatorActionMessage.of(operation), ClientNetwork.player());
    }

    /** Sends a server-checked recipe cycle or base toggle for one item. */
    public static void choice(byte operation, ItemStack item) {
        if (item == null) {
            return;
        }
        CalculatorNetwork.sendToServer(
            operation == CalculatorChoiceMessage.OP_TOGGLE_BASE ? CalculatorChoiceMessage.toggleBase(item)
                : CalculatorChoiceMessage.cycleRecipe(item),
            ClientNetwork.player());
    }

    /** Decodes and checks one answer before handing it to the open screen. */
    public static void onAnswer(CalculatorAnswerMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        CalculatorAnswerData data;
        try {
            data = CalculatorCodec.decode(message.getData(), OrderWire.REGISTRY);
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid calculator answer", e);
            return;
        }
        if (data.getTarget() == null || !CalculatorLimits.validAmount(data.getAmount())
            || data.getNodeCount() > CalculatorLimits.MAX_TREE_NODES
            || data.getBaseResources()
                .size() > CalculatorLimits.MAX_BASE_ENTRIES
            || data.getBaseFluids()
                .size() > CalculatorLimits.MAX_FLUID_ENTRIES
            || data.getLeftovers()
                .size() > CalculatorLimits.MAX_LEFTOVERS
            || data.getSteps()
                .size() > CalculatorLimits.MAX_STEPS) {
            return;
        }
        Listener current = listener;
        if (current != null) {
            current.onAnswer(data);
        }
    }

    public static void clear() {
        listener = null;
        progress = new RecipeProgress(RecipeProgress.NONE, 0, 0, 0);
    }
}
