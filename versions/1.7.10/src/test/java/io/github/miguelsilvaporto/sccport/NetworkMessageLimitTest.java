/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client messages carrying an item or a list must stay inside the 1.7.10 custom payload limit.
 */
package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderPlanRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRecentRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderTreeRequestMessage;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeMessage;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTransferMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.transfer.TransferActionMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import sun.misc.Unsafe;

class NetworkMessageLimitTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] data = new byte[length];
        new Random(424242L).nextBytes(data);
        return data;
    }

    private static ItemStack oversizedTarget() {
        Item item = TerminalTestSupport.registeredItem(64);
        ItemStack stack = new ItemStack(item, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByteArray("Blob", randomBytes(40000));
        stack.stackTagCompound = tag;
        return stack;
    }

    private static NBTTagCompound oversizedTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByteArray("Blob", randomBytes(40000));
        return tag;
    }

    private static ByteBuf encoded(MessageBinary helper) {
        ByteBuf buf = Unpooled.buffer();
        helper.write(buf);
        return buf;
    }

    private interface MessageBinary {

        void write(ByteBuf buf);
    }

    @Test
    void wireLimitsAreAtMost32765Bytes() {
        assertTrue(OrderLimits.MAX_REQUEST_BYTES <= 32765, "OrderLimits=" + OrderLimits.MAX_REQUEST_BYTES);
        assertTrue(
            TerminalFluidClickMessage.MAX_WIRE_BYTES <= 32765,
            "TerminalFluid=" + TerminalFluidClickMessage.MAX_WIRE_BYTES);
        assertTrue(CustomRecipeMessage.MAX_BYTES <= 32765, "CustomRecipe=" + CustomRecipeMessage.MAX_BYTES);
    }

    @Test
    void oversizedItemAndListMessagesAreRejectedOnDecode() {
        final ItemStack target = oversizedTarget();
        final NBTTagCompound tag = oversizedTag();

        TerminalClickMessage click = new TerminalClickMessage(
            1,
            2,
            3,
            TerminalClick.AREA_STORAGE,
            0,
            false,
            -1,
            target);
        ByteBuf clickBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                click.toBytes(buf);
            }
        });
        assertTrue(clickBuf.readableBytes() > 32765, "test payload must exceed the wire limit");
        TerminalClickMessage decodedClick = new TerminalClickMessage();
        decodedClick.fromBytes(clickBuf);
        assertFalse(decodedClick.isValid());

        final ItemStack[] targets = new ItemStack[CraftingGridState.SLOTS];
        targets[0] = target;
        final CraftingTransferMessage transfer = new CraftingTransferMessage(1, 2, 3, targets);
        ByteBuf transferBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                transfer.toBytes(buf);
            }
        });
        assertTrue(transferBuf.readableBytes() > 32765);
        CraftingTransferMessage decodedTransfer = new CraftingTransferMessage();
        decodedTransfer.fromBytes(transferBuf);
        assertFalse(decodedTransfer.isValid());

        final TransferActionMessage action = new TransferActionMessage(
            1,
            2,
            3,
            TransferActionMessage.SET_FILTER,
            0,
            0,
            0,
            target);
        ByteBuf actionBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                action.toBytes(buf);
            }
        });
        assertTrue(actionBuf.readableBytes() > 32765);
        TransferActionMessage decodedAction = new TransferActionMessage();
        decodedAction.fromBytes(actionBuf);
        assertFalse(decodedAction.isValid());

        final TerminalFluidClickMessage fluid = new TerminalFluidClickMessage(
            1,
            2,
            3,
            TerminalFluidClickMessage.MODE_ROW,
            0,
            false,
            false,
            "water",
            tag,
            0);
        ByteBuf fluidBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                fluid.toBytes(buf);
            }
        });
        assertTrue(fluidBuf.readableBytes() > 32765);
        TerminalFluidClickMessage decodedFluid = new TerminalFluidClickMessage();
        decodedFluid.fromBytes(fluidBuf);
        assertFalse(decodedFluid.isValid(), "fluid size " + fluidBuf.writerIndex());

        final CustomRecipeMessage recipe = new CustomRecipeMessage(1, 2, 3, 0, tag);
        ByteBuf recipeBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                recipe.toBytes(buf);
            }
        });
        assertTrue(recipeBuf.readableBytes() > 32765);
        CustomRecipeMessage decodedRecipe = new CustomRecipeMessage();
        decodedRecipe.fromBytes(recipeBuf);
        assertFalse(decodedRecipe.isValid());

        final OrderRequestMessage order = new OrderRequestMessage(1, 2, 3, target, 64);
        ByteBuf orderBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                order.toBytes(buf);
            }
        });
        assertTrue(orderBuf.readableBytes() > 32765);
        OrderRequestMessage decodedOrder = new OrderRequestMessage();
        decodedOrder.fromBytes(orderBuf);
        assertFalse(decodedOrder.isValid());

        final OrderPlanRequestMessage plan = new OrderPlanRequestMessage(1, 2, 3, 7, target, 64);
        ByteBuf planBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                plan.toBytes(buf);
            }
        });
        assertTrue(planBuf.readableBytes() > 32765);
        OrderPlanRequestMessage decodedPlan = new OrderPlanRequestMessage();
        decodedPlan.fromBytes(planBuf);
        assertFalse(decodedPlan.isValid());

        final OrderRecentRequestMessage recent = OrderRecentRequestMessage.forget(1, 2, 3, target);
        ByteBuf recentBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                recent.toBytes(buf);
            }
        });
        assertTrue(recentBuf.readableBytes() > 32765);
        OrderRecentRequestMessage decodedRecent = new OrderRecentRequestMessage();
        decodedRecent.fromBytes(recentBuf);
        assertFalse(decodedRecent.isValid());

        final OrderTreeRequestMessage tree = OrderTreeRequestMessage.tree(1, 2, 3, 7, target, 64);
        ByteBuf treeBuf = encoded(new MessageBinary() {

            @Override
            public void write(ByteBuf buf) {
                tree.toBytes(buf);
            }
        });
        assertTrue(treeBuf.readableBytes() > 32765);
        OrderTreeRequestMessage decodedTree = new OrderTreeRequestMessage();
        decodedTree.fromBytes(treeBuf);
        assertFalse(decodedTree.isValid());
    }

    @Test
    void fluidMessageRejectsBetween32766And32768Bytes() {
        ByteBuf found = null;
        for (int length = 32680; length < 32760 && found == null; length++) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setByteArray("Blob", randomBytes(length));
            TerminalFluidClickMessage fluid = new TerminalFluidClickMessage(
                1,
                2,
                3,
                TerminalFluidClickMessage.MODE_ROW,
                0,
                false,
                false,
                "water",
                tag,
                0);
            ByteBuf buf = Unpooled.buffer();
            fluid.toBytes(buf);
            int size = buf.readableBytes();
            if (size > 32765 && size <= 32768) {
                found = buf;
            } else {
                buf.release();
            }
        }
        assertNotNull(found, "could not build a fluid payload in the 32766..32768 byte gap");
        TerminalFluidClickMessage decoded = new TerminalFluidClickMessage();
        decoded.fromBytes(found);
        assertFalse(decoded.isValid(), "size around the old 32768 cap must be rejected, was " + found.writerIndex());
    }

    @Test
    void oversizedMessageIsRefusedWithPlayerText() {
        ItemStack target = oversizedTarget();
        TerminalClickMessage click = new TerminalClickMessage(
            1,
            2,
            3,
            TerminalClick.AREA_STORAGE,
            0,
            false,
            -1,
            target);
        assertTrue(NetworkMessageGuard.encodedSize(click) > NetworkMessageGuard.MAX_BYTES);
        assertFalse(NetworkMessageGuard.fits(click));
        RecordingPlayer player = RecordingPlayer.create();
        assertFalse(NetworkMessageGuard.sendToServer(null, click, player));
        assertEquals(1, player.messages.size());
        assertEquals(NetworkMessageGuard.TOO_LARGE_KEY, player.messages.get(0));
    }

    private static final class RecordingPlayer extends EntityPlayer {

        List<String> messages;

        @SuppressWarnings("unused")
        private RecordingPlayer() {
            super(null, null);
        }

        @Override
        public boolean isEntityAlive() {
            return true;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (messages == null) {
                messages = new ArrayList<String>();
            }
            if (component instanceof ChatComponentTranslation) {
                messages.add(((ChatComponentTranslation) component).getKey());
            } else {
                messages.add(component == null ? "" : component.getUnformattedText());
            }
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }

        static RecordingPlayer create() {
            try {
                RecordingPlayer player = (RecordingPlayer) UNSAFE.allocateInstance(RecordingPlayer.class);
                player.messages = new ArrayList<String>();
                return player;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
