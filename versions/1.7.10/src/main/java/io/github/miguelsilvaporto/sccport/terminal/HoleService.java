/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side of the throw-into-the-black-hole dialog, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/HoleDumpPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage;

/** Validates and runs the black hole requests; nothing is ever destroyed without confirmation. */
public final class HoleService {

    private static final int MAX_ROUNDS = 4096;
    private static final int MAX_PER_ROUND = 1048576;

    /** Items handed to the black hole and the FE it gave back. */
    public static final class Dump {

        public final long thrown;
        public final long fe;

        Dump(long thrown, long fe) {
            this.thrown = thrown;
            this.fe = fe;
        }
    }

    private HoleService() {}

    /** Extracts the requested amount from the network's free stock and feeds the hole. */
    public static Dump dumpFrom(ItemStore store, ItemKey key, long amount, HoleTarget hole) {
        if (store == null || key == null || hole == null || key.getItem() == null || amount <= 0L) {
            return new Dump(0L, 0L);
        }
        long left = amount;
        long thrown = 0L;
        long fe = 0L;
        for (int round = 0; left > 0L && round < MAX_ROUNDS; round++) {
            int ask = (int) Math.min(left, MAX_PER_ROUND);
            ItemStack taken = store.extract(key, ask, false);
            if (taken == null || taken.getItem() == null || taken.stackSize <= 0) {
                break;
            }
            int count = taken.stackSize;
            long gained = hole.devour(key.getItem(), count);
            thrown += count;
            if (gained > 0L) {
                fe = saturatedAdd(fe, gained);
            }
            left -= count;
        }
        return new Dump(thrown, fe);
    }

    /** Splits the requested amount off the cursor stack and feeds the hole. */
    public static Dump dumpCarried(InventoryPlayer inventory, long amount, HoleTarget hole) {
        if (inventory == null || hole == null || amount <= 0L) {
            return new Dump(0L, 0L);
        }
        ItemStack cursor = inventory.getItemStack();
        if (cursor == null || cursor.getItem() == null || cursor.stackSize <= 0) {
            return new Dump(0L, 0L);
        }
        int take = HoleRules.carriedTake(cursor, amount);
        if (take <= 0) {
            return new Dump(0L, 0L);
        }
        Item item = cursor.getItem();
        cursor.stackSize -= take;
        if (cursor.stackSize <= 0) {
            inventory.setItemStack(null);
        } else {
            inventory.setItemStack(cursor);
        }
        long gained = hole.devour(item, take);
        return new Dump(take, Math.max(0L, gained));
    }

    private static long saturatedAdd(long first, long second) {
        long result = first + second;
        return result < 0L ? Long.MAX_VALUE : result;
    }

    /** Serves one ask or dump request after the terminal request itself was validated. */
    public static void serve(EntityPlayerMP player, ContainerTerminal container, TerminalToolMessage message) {
        if (player == null || container == null || message == null) {
            return;
        }
        World world = container.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        NetworkView view = NetworkCache.view(world, container.getX(), container.getY(), container.getZ());
        boolean carried = message.getSource() == TerminalTool.HOLE_CARRIED;
        SccSecurity.Right right = carried ? SccSecurity.Right.PUT : SccSecurity.Right.TAKE;
        boolean allowed = SccSecurity.may(player, view, right);
        HoleTarget hole = HoleTargets.find(world, view);

        String keyText = carried ? "" : message.getKey();
        ItemKey key = null;
        if (!carried && !keyText.isEmpty()) {
            key = TerminalItemCodec.decodeKey(keyText);
        }
        long thrown = 0L;
        long fe = 0L;
        boolean dump = message.getOp() == TerminalTool.OP_HOLE_DUMP;
        Item dumpedItem = carried ? carriedItem(player) : key == null ? null : key.getItem();

        if (dump && allowed && hole != null && view != null) {
            if (carried) {
                Dump result = dumpCarried(player.inventory, message.getAmount(), hole);
                thrown = result.thrown;
                fe = result.fe;
            } else if (key != null) {
                Dump result = dumpFrom(view, key, message.getAmount(), hole);
                thrown = result.thrown;
                fe = result.fe;
                if (thrown > 0L) {
                    container.networkTouched();
                }
            }
            if (thrown > 0L) {
                String name = dumpedItem == null ? "" : new ItemStack(dumpedItem).getDisplayName();
                player.addChatMessage(
                    new ChatComponentTranslation(
                        "scc.msg.hole.thrown",
                        TerminalInventoryStore.grouped(thrown),
                        name,
                        TerminalInventoryStore.grouped(fe)));
            }
        }

        long free = 0L;
        long reserved = 0L;
        int perItem = 0;
        Item item = null;
        if (carried) {
            ItemStack cursor = player.inventory == null ? null : player.inventory.getItemStack();
            if (cursor != null && cursor.getItem() != null) {
                free = Math.max(0L, cursor.stackSize);
                item = cursor.getItem();
            }
        } else if (key != null) {
            item = key.getItem();
            if (view != null) {
                free = Math.max(0L, view.count(key));
            }
        }
        if (item != null && hole != null) {
            long value = hole.valueOf(item);
            perItem = value <= 0L ? 0 : (int) Math.min(Integer.MAX_VALUE, value);
        }
        String where = hole == null ? "" : hole.where();
        SccPort.network.sendTo(
            new HoleInfoMessage(
                keyText,
                carried,
                hole != null,
                allowed,
                free,
                reserved,
                perItem,
                thrown,
                fe,
                where,
                false),
            player);
    }

    private static Item carriedItem(EntityPlayerMP player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        ItemStack cursor = player.inventory.getItemStack();
        return cursor == null ? null : cursor.getItem();
    }
}
