package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorReportRequestHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorReportRequestMessage;
import sun.misc.Unsafe;

/** The Calculator Monitor report packet must only work for the open monitor window nearby. */
class MonitorReportSecurityTest {

    private static final Unsafe UNSAFE;

    static {
        TerminalTestSupport.ensureTileMappings();
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class FakeWorld extends World {

        int blockLookups;
        int tileLookups;
        long time;
        BlockMonitor block;
        TileEntityMonitor monitor;

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.block = new BlockMonitor(MonitorKind.CALCULATOR);
                world.monitor = new TileEntityMonitor(MonitorKind.CALCULATOR);
                world.monitor.calculatorState()
                    .setReport("scc_unofficial:transfer_calculator|basic|idle|5|0|0||1,2,3");
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private boolean target(int x, int y, int z) {
            return x == 0 && y == 64 && z == 0;
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            blockLookups++;
            return target(x, y, z);
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return target(x, y, z) ? block : Blocks.air;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return 2;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            tileLookups++;
            return target(x, y, z) ? monitor : null;
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    private static final class RecordingPlayer extends EntityPlayerMP
        implements io.github.miguelsilvaporto.sccport.notice.ActionBarReceiver {

        List<String> messages;
        List<String> actionBars;

        @SuppressWarnings("unused")
        private RecordingPlayer() {
            super(null, null, null, null);
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (messages == null) {
                messages = new ArrayList<String>();
            }
            messages.add(
                component instanceof ChatComponentTranslation ? ((ChatComponentTranslation) component).getKey()
                    : component == null ? "" : component.getUnformattedText());
        }

        @Override
        public void showActionBar(IChatComponent component) {
            if (actionBars == null) {
                actionBars = new ArrayList<String>();
            }
            actionBars.add(
                component instanceof ChatComponentTranslation ? ((ChatComponentTranslation) component).getKey()
                    : component == null ? "" : component.getUnformattedText());
        }

        static RecordingPlayer create(FakeWorld world, double x, double y, double z) {
            try {
                RecordingPlayer player = (RecordingPlayer) UNSAFE.allocateInstance(RecordingPlayer.class);
                player.worldObj = world;
                player.posX = x;
                player.posY = y;
                player.posZ = z;
                player.messages = new ArrayList<String>();
                player.actionBars = new ArrayList<String>();
                return player;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static MessageContext context(EntityPlayerMP player) throws Exception {
        NetHandlerPlayServer net = (NetHandlerPlayServer) UNSAFE.allocateInstance(NetHandlerPlayServer.class);
        net.playerEntity = player;
        Constructor<MessageContext> ctor = MessageContext.class
            .getDeclaredConstructor(net.minecraft.network.INetHandler.class, Side.class);
        ctor.setAccessible(true);
        return ctor.newInstance(net, Side.SERVER);
    }

    @Test
    void closedOrFarWindowRequestsNeverTouchTheMonitor() throws Exception {
        FakeWorld world = FakeWorld.create();
        RecordingPlayer closed = RecordingPlayer.create(world, 100.0D, 64.0D, 100.0D);
        MonitorReportRequestHandler handler = new MonitorReportRequestHandler();
        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, -1), context(closed));
        assertTrue(closed.messages.isEmpty());
        assertEquals(0, world.blockLookups, "a closed window must not even query the world");
        assertEquals(0, world.tileLookups);

        FakeWorld farWorld = FakeWorld.create();
        RecordingPlayer far = RecordingPlayer.create(farWorld, 100.0D, 64.0D, 100.0D);
        far.openContainer = new ContainerCalculatorMonitor(far, farWorld, 0, 64, 0, -1);
        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, -1), context(far));
        assertTrue(far.messages.isEmpty());
        assertEquals(0, farWorld.tileLookups, "a far window must be rejected before the monitor tile is read");

        FakeWorld wrongSideWorld = FakeWorld.create();
        RecordingPlayer wrongSide = RecordingPlayer.create(wrongSideWorld, 2.0D, 64.0D, 0.0D);
        wrongSide.openContainer = new ContainerCalculatorMonitor(wrongSide, wrongSideWorld, 0, 64, 0, -1);
        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, 0), context(wrongSide));
        assertTrue(wrongSide.messages.isEmpty());
        assertEquals(0, wrongSideWorld.tileLookups, "a mismatched side must not read the monitor");
    }

    @Test
    void openWindowReportsOncePerCooldown() throws Exception {
        FakeWorld world = FakeWorld.create();
        RecordingPlayer player = RecordingPlayer.create(world, 2.0D, 64.0D, 0.0D);
        player.openContainer = new ContainerCalculatorMonitor(player, world, 0, 64, 0, -1);
        MonitorReportRequestHandler handler = new MonitorReportRequestHandler();
        MessageContext ctx = context(player);

        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, -1), ctx);
        assertEquals(2, player.actionBars.size(), "summary plus one report entry");
        assertEquals("scc.msg.monitor.calculator_report", player.actionBars.get(0));
        assertEquals("scc.msg.monitor.calculator_entry", player.actionBars.get(1));
        assertTrue(player.messages.isEmpty());
        assertTrue(world.tileLookups > 0);

        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, -1), ctx);
        assertEquals(2, player.actionBars.size(), "rapid repeats are rate limited");

        world.time = 20L;
        handler.onMessage(new MonitorReportRequestMessage(0, 64, 0, -1), ctx);
        assertEquals(4, player.actionBars.size(), "a later request works again");
    }
}
