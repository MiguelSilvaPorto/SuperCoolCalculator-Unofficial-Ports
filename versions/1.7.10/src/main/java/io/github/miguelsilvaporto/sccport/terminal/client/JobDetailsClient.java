/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side request helper and response routing of the job list.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;

/** Sends validated job list packets and routes answers to the open terminal or job board. */
@SideOnly(Side.CLIENT)
public final class JobDetailsClient {

    interface Sink {

        void send(JobDetailRequestMessage message);
    }

    private static Sink sink;

    static void setSinkForTests(Sink value) {
        sink = value;
    }

    private JobDetailsClient() {}

    public static void requestOverview(int x, int y, int z) {
        request(JobDetailRequestMessage.VIA_TERMINAL, x, y, z, 0L, null, JobDetailRequestMessage.OP_ASK, 0);
    }

    public static void requestDetail(int x, int y, int z, long job, JobSource source, byte op, int hash) {
        request(JobDetailRequestMessage.VIA_TERMINAL, x, y, z, job, source, op, hash);
    }

    public static void requestToast(int x, int y, int z, long job, JobSource source, int hash) {
        request(JobDetailRequestMessage.VIA_TOAST, x, y, z, job, source, JobDetailRequestMessage.OP_ASK, hash);
    }

    public static void stopAll(int x, int y, int z) {
        request(JobDetailRequestMessage.VIA_TERMINAL, x, y, z, 0L, null, JobDetailRequestMessage.OP_STOP_ALL, 0);
    }

    public static void explain(int x, int y, int z) {
        request(JobDetailRequestMessage.VIA_TERMINAL, x, y, z, 0L, null, JobDetailRequestMessage.OP_EXPLAIN, 0);
    }

    public static void request(byte via, int x, int y, int z, long job, JobSource source, byte op, int hash) {
        JobDetailRequestMessage message = new JobDetailRequestMessage(x, y, z, via, job, source, op, hash);
        if (!message.isValid()) {
            return;
        }
        if (sink != null) {
            sink.send(message);
            return;
        }
        OrderNetwork.sendToServer(message, ClientNetwork.player());
    }

    /** Called on the client thread by the network handler after decompression. */
    public static void receive(JobDetailResponseMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        final String overview;
        final String detail;
        try {
            overview = message.decodeOverview();
            detail = message.decodeDetail();
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring corrupt job list answer", e);
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        if (message.getVia() == JobDetailRequestMessage.VIA_TOAST) {
            if (mc.currentScreen instanceof JobBoardScreen) {
                ((JobBoardScreen) mc.currentScreen).panel()
                    .accept(message, overview, detail);
            }
            return;
        }
        if (mc.currentScreen instanceof GuiTerminal) {
            GuiTerminal gui = (GuiTerminal) mc.currentScreen;
            if (gui.matchesTerminal(message.getX(), message.getY(), message.getZ())) {
                gui.handleJobAnswer(message, overview, detail);
            }
        }
    }
}
