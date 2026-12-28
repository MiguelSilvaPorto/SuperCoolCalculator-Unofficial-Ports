package io.github.miguelsilvaporto.sccport.prova;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.*;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;

/** Single player hands packets over without writing them. This writes and reads each one as a real connection does. */
@Mod(modid = "scc_prova_rede", name = "prova rede", version = "1", acceptableRemoteVersions = "*")
public class RedeReal {
    static final Set<String> ditos = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>()); static final Map<String, Integer> vistos = new ConcurrentHashMap<String, Integer>();
    static void diz(String t) { if (ditos.add(t)) System.out.println("[PROVA] " + t); }
    @Mod.EventHandler public void init(FMLInitializationEvent e) { FMLCommonHandler.instance().bus().register(this); diz("rede: vigia ligado"); }
    @SubscribeEvent public void a(FMLNetworkEvent.ServerConnectionFromClientEvent e) { poe(e.manager, "servidor"); }
    @SubscribeEvent public void b(FMLNetworkEvent.ClientConnectedToServerEvent e) { poe(e.manager, "cliente"); }
    static void poe(NetworkManager m, final String lado) {
        m.channel().pipeline().addFirst("prova_rede", new ChannelOutboundHandlerAdapter() {
            @Override public void write(ChannelHandlerContext c, Object msg, ChannelPromise p) throws Exception { confere(lado, msg); super.write(c, msg, p); }
        });
        diz("rede: vigia no " + lado);
    }
    static void confere(String lado, Object msg) {
        String canal = "";
        try {
            if (msg instanceof S3FPacketCustomPayload) canal = ((S3FPacketCustomPayload) msg).func_149169_c(); else if (msg instanceof C17PacketCustomPayload) canal = ((C17PacketCustomPayload) msg).func_149559_c();
            else if (!(msg instanceof S35PacketUpdateTileEntity || msg instanceof S2FPacketSetSlot || msg instanceof S30PacketWindowItems)) return;
            PacketBuffer b = new PacketBuffer(Unpooled.buffer()); ((Packet) msg).writePacketData(b); int t = b.readableBytes(); Packet n = (Packet) msg.getClass().newInstance(); n.readPacketData(b);
            if (b.readableBytes() > 0) diz("ERRADO rede " + lado + " " + msg.getClass().getSimpleName() + " " + canal + ": sobraram bytes");
            if (t > 2097151) diz("ERRADO rede " + lado + " " + canal + ": pacote de " + t + " bytes");
            if (canal.startsWith("scc") && vistos.put(lado + " " + canal, t) == null) diz("CERTO rede " + lado + " " + canal);
        } catch (Throwable x) { diz("ERRADO rede " + lado + " " + msg.getClass().getSimpleName() + " " + canal + ": " + x); }
    }
}
