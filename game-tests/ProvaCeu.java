package io.github.miguelsilvaporto.sccport.prova;

import java.util.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.*;
import net.minecraftforge.client.ClientCommandHandler;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Reviewer's proof of the sky with a real client. Never committed. */
@Mod(modid = "scc_prova_ceu", name = "SCC prova ceu", version = "1", acceptableRemoteVersions = "*")
public class ProvaCeu {

    static final List<Object[]> passos = new ArrayList<>();
    static int espera, passo, vida, erroGl; static boolean lancado; static long q0, n0;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) { if (e.getSide().isClient()) { FMLCommonHandler.instance().bus().register(this); montar(); } }

    static Minecraft mc() { return Minecraft.getMinecraft(); }
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void c(int depois, Runnable r) { passos.add(new Object[] { depois, r }); }
    static void cmd(String t) { ClientCommandHandler.instance.executeCommand(mc().thePlayer, t); }
    static void hora(long h) { for (WorldServer w : MinecraftServer.getServer().worldServers) w.setWorldTime(h); mc().theWorld.setWorldTime(h); }
    static void foto(String n) { ScreenShotHelper.saveScreenshot(mc().mcDataDir, n + ".png", mc().displayWidth, mc().displayHeight, mc().getFramebuffer()); diz("foto " + n); }
    static void olha(float yaw, float pitch) { mc().thePlayer.rotationYaw = mc().thePlayer.prevRotationYaw = yaw; mc().thePlayer.rotationPitch = mc().thePlayer.prevRotationPitch = pitch; }

    @SubscribeEvent
    public void quadro(TickEvent.RenderTickEvent e) { if (e.phase == TickEvent.Phase.END && mc().theWorld != null) { int g = GL11.glGetError(); if (g != 0 && erroGl++ < 3) diz("ERRADO erro de OpenGL " + g + " no passo " + passo); n0++; } }

    @SubscribeEvent
    public void cliente(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (++vida > 20 * 150) { diz("FIM por tempo no passo " + passo); FMLCommonHandler.instance().exitJava(3, true); }
        if (!lancado) {
            if (!(mc().currentScreen instanceof GuiMainMenu)) return;
            lancado = true; mc().gameSettings.pauseOnLostFocus = false; mc().gameSettings.hideGUI = true; mc().gameSettings.limitFramerate = 260; mc().gameSettings.enableVsync = false;
            mc().launchIntegratedServer("ceu" + System.currentTimeMillis(), "ceu", new WorldSettings(5L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            espera = 60; return;
        }
        if (mc().theWorld == null || mc().thePlayer == null || espera-- > 0) return;
        if (passo >= passos.size()) { diz("erros de OpenGL: " + erroGl); diz("FIM"); FMLCommonHandler.instance().exitJava(0, true); return; }
        Object[] p = passos.get(passo++); espera = (Integer) p[0];
        try { ((Runnable) p[1]).run(); } catch (Throwable t) { diz("ERRADO passo " + passo + " " + t); t.printStackTrace(); }
    }

    static void montar() {
        c(10, () -> { MinecraftServer.getServer().worldServers[0].getGameRules().setOrCreateGameRule("doDaylightCycle", "false"); mc().theWorld.getGameRules().setOrCreateGameRule("doDaylightCycle", "false"); diz("ceu instalado: " + mc().theWorld.provider.getSkyRenderer()); });
        c(15, () -> { hora(18000); mc().gameSettings.fovSetting = 100; olha(180, -45); });
        c(5, () -> foto("1-noite-norte"));
        for (String o : new String[] { "red_dwarf", "yellow_star", "blue_giant", "neutron_star", "singularity" }) {
            c(12, () -> { mc().gameSettings.fovSetting = 30; cmd("/sccsky look " + o); });
            c(3, () -> foto("2-" + o));
        }
        c(12, () -> { hora(6000); mc().gameSettings.fovSetting = 100; olha(180, -60); });
        c(3, () -> foto("3-meio-dia"));
        c(12, () -> { hora(12800); olha(90, -20); });
        c(3, () -> foto("4-por-do-sol-com-sol"));
        c(12, () -> { hora(14000); olha(-90, -25); });
        c(3, () -> foto("5-lua"));
        c(40, () -> { hora(18000); olha(180, -45); q0 = System.nanoTime(); n0 = 0; });
        c(2, () -> diz(String.format("com o ceu: %.0f quadros por segundo", n0 * 1e9 / (System.nanoTime() - q0))));
        c(3, () -> mc().theWorld.provider.setSkyRenderer(null));
        c(40, () -> { q0 = System.nanoTime(); n0 = 0; });
        c(2, () -> diz(String.format("sem o ceu: %.0f quadros por segundo (renderer agora %s)", n0 * 1e9 / (System.nanoTime() - q0), mc().theWorld.provider.getSkyRenderer())));
        c(3, () -> cmd("/sccsky info"));
    }
}