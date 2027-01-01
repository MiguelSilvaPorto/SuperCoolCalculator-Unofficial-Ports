/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side of the cost calculator: queue and rate limit, empty-stock planning on the order
 * worker threads (never on the server thread), bounded answers, choice reset and recipe analysis
 * controls. Works without any storage network or open terminal.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgress;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgressMessage;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.CraftableCodec;
import io.github.miguelsilvaporto.sccport.order.CraftableIndex;
import io.github.miguelsilvaporto.sccport.order.OrderChoiceRules;
import io.github.miguelsilvaporto.sccport.order.OrderChoices;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderRateLimit;
import io.github.miguelsilvaporto.sccport.order.OrderValidation;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.processing.Ae2InscriberTarget;
import io.github.miguelsilvaporto.sccport.processing.FurnaceMachineTarget;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Server thread entry points and background planning of the cost calculator. */
public final class CalculatorServer {

    private static final OrderRateLimit REQUEST_LIMIT = new OrderRateLimit(
        CalculatorLimits.REQUESTS_PER_WINDOW,
        CalculatorLimits.WINDOW_TICKS);
    private static final OrderRateLimit ACTION_LIMIT = new OrderRateLimit(
        CalculatorLimits.ACTIONS_PER_WINDOW,
        CalculatorLimits.WINDOW_TICKS);
    private static final ConcurrentLinkedQueue<Runnable> REQUESTS = new ConcurrentLinkedQueue<Runnable>();
    private static final Object LOCK = new Object();
    private static volatile OrderWorker worker;
    private static volatile long epoch;

    private static final class AnswerTask {

        final CalculatorAnswerData data;
        final io.github.miguelsilvaporto.sccport.craft.RecipeChoices choices;
        final List<OrderChoiceRules.Dropped> dropped;
        final boolean save;

        AnswerTask(CalculatorAnswerData data, io.github.miguelsilvaporto.sccport.craft.RecipeChoices choices,
            List<OrderChoiceRules.Dropped> dropped, boolean save) {
            this.data = data;
            this.choices = choices;
            this.dropped = dropped;
            this.save = save;
        }
    }

    private static final class CraftablePayload {

        final Object cache;
        final int version;
        final List<byte[]> chunks;

        CraftablePayload(Object cache, int version, List<byte[]> chunks) {
            this.cache = cache;
            this.version = version;
            this.chunks = chunks;
        }
    }

    private static volatile CraftablePayload craftablePayload;

    private CalculatorServer() {}

    private static OrderWorker worker() {
        OrderWorker current = worker;
        if (current == null) {
            synchronized (LOCK) {
                current = worker;
                if (current == null) {
                    current = new OrderWorker("scc-calculator", 1);
                    worker = current;
                }
            }
        }
        return current;
    }

    /** Resets queue, limits and worker at a world start. */
    public static void serverStarted() {
        reset(true);
    }

    /** Stops the worker and drops queued work when the server stops. */
    public static void serverStopping() {
        reset(true);
    }

    private static void reset(boolean closeWorker) {
        synchronized (LOCK) {
            epoch++;
            REQUESTS.clear();
            REQUEST_LIMIT.clear();
            ACTION_LIMIT.clear();
            craftablePayload = null;
            OrderWorker old = worker;
            worker = null;
            if (closeWorker && old != null) {
                old.close();
            }
        }
    }

    /** Queues a request from the packet thread; the server tick runs it. */
    public static void enqueueRequest(final EntityPlayerMP player, final CalculatorRequestMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handleRequest(player, message);
                }
            });
        }
    }

    /** Queues an item choice from the packet thread; the server tick runs it. */
    public static void enqueueChoice(final EntityPlayerMP player, final CalculatorChoiceMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handleChoice(player, message);
                }
            });
        }
    }

    /** Queues an action from the packet thread; the server tick runs it. */
    public static void enqueueAction(final EntityPlayerMP player, final CalculatorActionMessage message) {
        if (player != null && message != null) {
            REQUESTS.add(new Runnable() {

                @Override
                public void run() {
                    handleAction(player, message);
                }
            });
        }
    }

    /** Drains queued requests and worker completions; must run on the server thread. */
    public static void tickServer() {
        Runnable task;
        while ((task = REQUESTS.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Calculator request failed", e);
            }
        }
        OrderWorker current = worker;
        if (current != null) {
            try {
                current.drain();
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Calculator completion failed", e);
            }
        }
    }

    private static boolean isOnline(EntityPlayerMP player) {
        return player != null && player.playerNetServerHandler != null;
    }

    static void handleRequest(final EntityPlayerMP player, final CalculatorRequestMessage message) {
        if (!isOnline(player) || message == null || !message.isValid()) {
            return;
        }
        ItemStack targetStack = OrderValidation.validTarget(message.getTargetStack());
        if (targetStack == null) {
            return;
        }
        final ItemKey targetKey = ItemKey.of(targetStack);
        final long amount = message.getAmount();
        if (targetKey == null || !CalculatorLimits.validAmount(amount)) {
            return;
        }
        final int nonce = message.getNonce();
        long now = player.worldObj == null ? 0L : player.worldObj.getTotalWorldTime();
        if (!REQUEST_LIMIT.allow(player, now)) {
            sendAnswer(player, CalculatorAnswerData.busy(nonce, targetKey, amount));
            return;
        }
        final RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            sendAnswer(
                player,
                CalculatorAnswerData
                    .notReady(nonce, targetKey, amount, stateKey == null ? OrderKeys.STATE_NOT_STARTED : stateKey));
            return;
        }
        final ItemStack planTarget = targetStack.copy();
        planTarget.stackSize = 1;
        final io.github.miguelsilvaporto.sccport.craft.RecipeChoices rawChoices = OrderChoices.choicesFor(player);
        final long expectedEpoch = epoch;
        worker().submit(new OrderWorker.Job<AnswerTask>() {

            @Override
            public AnswerTask run() {
                RecipeSource source = calculatorSource(preparer);
                OrderChoiceRules.Pruned pruned = OrderChoiceRules.prune(rawChoices, source);
                CalculatorAnswerData data = CalculatorPlanner.plan(nonce, planTarget, amount, source, pruned.kept);
                return new AnswerTask(data, pruned.kept, pruned.dropped, !pruned.dropped.isEmpty());
            }
        }, new OrderWorker.Done<AnswerTask>() {

            @Override
            public void done(AnswerTask result, Throwable error) {
                if (epoch != expectedEpoch || !isOnline(player)) {
                    return;
                }
                if (error != null || result == null) {
                    if (error != null) {
                        SccPort.LOG.warn("Calculator planning failed", error);
                    }
                    sendAnswer(player, CalculatorAnswerData.failed(nonce, targetKey, amount, OrderKeys.REASON_FAILED));
                    return;
                }
                if (result.save) {
                    OrderChoices.saveAndNotify(player, result.choices, result.dropped);
                }
                sendAnswer(player, result.data);
            }
        });
    }

    private static RecipeSource calculatorSource(RecipePreparer preparer) {
        Set<String> types = new LinkedHashSet<String>(MachineRecipeCatalog.knownListNames());
        types.add(FurnaceMachineTarget.TYPE);
        types.add(Ae2InscriberTarget.MACHINE_TYPE);
        return MachineRecipeSource.lazy(preparer, types, Collections.<TaughtRecipe>emptyList());
    }

    static void handleChoice(final EntityPlayerMP player, final CalculatorChoiceMessage message) {
        if (!isOnline(player) || message == null || !message.isValid()) {
            return;
        }
        ItemStack target = message.getTargetStack();
        if (target == null || target.getItem() == null) {
            return;
        }
        ItemKey key = ItemKey.of(target);
        if (key == null) {
            return;
        }
        long now = player.worldObj == null ? 0L : player.worldObj.getTotalWorldTime();
        if (!ACTION_LIMIT.allow(player, now)) {
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        String stateKey = OrderKeys.stateKey(preparer);
        if (stateKey != null || preparer == null) {
            return;
        }
        RecipeSource source = calculatorSource(preparer);
        RecipeChoices current = OrderChoices.choicesFor(player);
        RecipeChoices updated;
        if (message.getOperation() == CalculatorChoiceMessage.OP_TOGGLE_BASE) {
            updated = CalculatorChoices.toggleBase(current, key);
        } else if (message.getOperation() == CalculatorChoiceMessage.OP_CYCLE_RECIPE) {
            updated = CalculatorChoices.cycleRecipe(source, current, key);
        } else {
            return;
        }
        if (updated == current || !io.github.miguelsilvaporto.sccport.order.OrderChoicesData.fitsLimit(updated)) {
            return;
        }
        OrderChoices.saveAndNotify(player, updated, Collections.<OrderChoiceRules.Dropped>emptyList());
    }

    static void handleAction(final EntityPlayerMP player, final CalculatorActionMessage message) {
        if (!isOnline(player) || message == null || !message.isValid()) {
            return;
        }
        long now = player.worldObj == null ? 0L : player.worldObj.getTotalWorldTime();
        if (!ACTION_LIMIT.allow(player, now)) {
            return;
        }
        switch (message.getOperation()) {
            case CalculatorActionMessage.OP_RESET_CHOICES:
                OrderChoices.clear(player);
                break;
            case CalculatorActionMessage.OP_ANALYSIS_START:
                RecipePreparer.restart(false);
                sendProgress(player);
                break;
            case CalculatorActionMessage.OP_ANALYSIS_CLEAR:
                RecipePreparer.restart(true);
                sendProgress(player);
                break;
            case CalculatorActionMessage.OP_ANALYSIS_CANCEL:
                RecipePreparer.cancelCurrent();
                sendProgress(player);
                break;
            case CalculatorActionMessage.OP_ANALYSIS_REFRESH:
                sendProgress(player);
                break;
            case CalculatorActionMessage.OP_CRAFTABLE:
                sendCraftable(player);
                break;
            default:
                break;
        }
    }

    private static void sendProgress(EntityPlayerMP player) {
        if (!isOnline(player)) {
            return;
        }
        RecipePreparer preparer = RecipePreparer.current();
        RecipeProgress progress = preparer == null ? new RecipeProgress(RecipeProgress.NONE, 0, 0, 0)
            : preparer.progress();
        if (SccPort.network != null) {
            try {
                SccPort.network.sendTo(new RecipeProgressMessage(progress), player);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Could not send recipe progress", e);
            }
        }
    }

    private static void sendCraftable(final EntityPlayerMP player) {
        final RecipePreparer preparer = RecipePreparer.current();
        final RecipeCache cache = preparer == null ? null : preparer.getCache();
        if (cache == null) {
            return;
        }
        CraftablePayload payload = craftablePayload;
        if (payload != null && payload.cache == cache) {
            sendCraftablePayload(player, payload);
            return;
        }
        final long expectedEpoch = epoch;
        worker().submit(new OrderWorker.Job<CraftablePayload>() {

            @Override
            public CraftablePayload run() {
                CraftableIndex index = CraftableIndex.from(preparer.getCraftableKeys(), OrderWire.REGISTRY);
                byte[] compressed = CraftableCodec.encode(index, OrderWire.REGISTRY);
                int version = CraftableCodec.versionOf(compressed);
                List<byte[]> chunks = split(compressed, OrderCraftableMessage.MAX_CHUNK_BYTES);
                return new CraftablePayload(cache, version, chunks);
            }
        }, new OrderWorker.Done<CraftablePayload>() {

            @Override
            public void done(CraftablePayload result, Throwable error) {
                if (error != null || result == null || epoch != expectedEpoch) {
                    if (error != null) {
                        SccPort.LOG.warn("Could not build the craftable item set", error);
                    }
                    return;
                }
                craftablePayload = result;
                sendCraftablePayload(player, result);
            }
        });
    }

    private static void sendCraftablePayload(EntityPlayerMP player, CraftablePayload payload) {
        if (!isOnline(player) || payload == null || payload.chunks.isEmpty()) {
            return;
        }
        int count = payload.chunks.size();
        for (int i = 0; i < count; i++) {
            CalculatorNetwork
                .sendTo(new OrderCraftableMessage(payload.version, i, count, payload.chunks.get(i)), player);
        }
    }

    private static List<byte[]> split(byte[] data, int maxChunk) {
        List<byte[]> chunks = new ArrayList<byte[]>();
        if (data == null || data.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }
        int offset = 0;
        while (offset < data.length && chunks.size() < OrderCraftableMessage.MAX_CHUNKS) {
            int length = Math.min(maxChunk, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }

    private static void sendAnswer(EntityPlayerMP player, CalculatorAnswerData data) {
        if (!isOnline(player) || data == null || data.getTarget() == null) {
            return;
        }
        byte[] encoded;
        try {
            encoded = CalculatorCodec.encodeBounded(data, OrderWire.REGISTRY, CalculatorLimits.MAX_ANSWER_BYTES);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not encode calculator answer", e);
            CalculatorAnswerData fallback = CalculatorAnswerData
                .failed(data.getNonce(), data.getTarget(), data.getAmount(), OrderKeys.REASON_FAILED);
            try {
                encoded = CalculatorCodec.encode(fallback, OrderWire.REGISTRY);
            } catch (RuntimeException second) {
                return;
            }
        }
        CalculatorNetwork.sendTo(new CalculatorAnswerMessage(encoded), player);
    }
}
