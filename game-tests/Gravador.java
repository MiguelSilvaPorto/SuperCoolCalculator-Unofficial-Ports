package io.github.miguelsilvaporto.sccport.prova;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.IntBuffer;
import java.util.concurrent.*;

import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import net.minecraft.client.Minecraft;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Films what a robot does: five pictures a second with the last lines of the proof below. */
@Mod(modid = "scc_prova_filme", name = "prova filme", version = "1", acceptableRemoteVersions = "*")
public class Gravador {
    static final int W = 854, H = 480, PE = 40; static volatile String antes = "", agora = ""; static long ultimo; static DataOutputStream saida; static IntBuffer b;
    static final ThreadPoolExecutor fio = new ThreadPoolExecutor(1, 1, 1, TimeUnit.MINUTES, new ArrayBlockingQueue<Runnable>(12), new ThreadFactory() { public Thread newThread(Runnable r) { Thread t = new Thread(r, "gravador"); t.setDaemon(true); return t; } }, new ThreadPoolExecutor.DiscardPolicy());
    @Mod.EventHandler public void init(FMLInitializationEvent e) {
        if (!e.getSide().isClient()) return;
        try { File f = new File(Minecraft.getMinecraft().mcDataDir, "robo.quadros"); saida = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f))); } catch (Exception x) { return; }
        final PrintStream o = System.out; System.setOut(new PrintStream(o, true) { @Override public void println(String s) { if (s != null && s.startsWith("[PROVA] ") && !s.contains(" foto ") && !s.contains("rede") && !s.contains(" vigia ")) { antes = agora; agora = s.substring(8); } super.println(s); } });
        FMLCommonHandler.instance().bus().register(this);
    }
    /** Whoever sits at the computer does not play in the robot's game: real mouse and keyboard events are thrown away. */
    static int ignorados;
    @SubscribeEvent public void entrada(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START || !org.lwjgl.input.Mouse.isCreated() || !org.lwjgl.input.Keyboard.isCreated()) return;
        while (org.lwjgl.input.Mouse.next()) if (org.lwjgl.input.Mouse.getEventButton() >= 0 && ++ignorados % 20 == 1) System.out.println("[PROVA] INFO clique de verdade ignorado");
        while (org.lwjgl.input.Keyboard.next()) if (++ignorados % 20 == 1) System.out.println("[PROVA] INFO tecla de verdade ignorada");
    }
    @SubscribeEvent public void quadro(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getMinecraft().theWorld == null) return;
        long t = System.currentTimeMillis(); if (t - ultimo < 200) return; ultimo = t;
        final int w = Minecraft.getMinecraft().displayWidth, h = Minecraft.getMinecraft().displayHeight; if (b == null || b.capacity() < w * h) b = BufferUtils.createIntBuffer(w * h); b.clear();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1); GL11.glReadPixels(0, 0, w, h, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, b); final int[] a = new int[w * h]; b.get(a); final String l1 = antes, l2 = agora;
        fio.execute(new Runnable() { public void run() { try { grava(a, w, h, l1, l2); } catch (Throwable x) { } } });
    }
    static void grava(int[] a, int w, int h, String l1, String l2) throws IOException {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); for (int y = 0; y < h; y++) i.setRGB(0, y, w, 1, a, (h - 1 - y) * w, w);
        BufferedImage q = new BufferedImage(W, H + PE, BufferedImage.TYPE_INT_RGB); Graphics2D g = q.createGraphics(); g.drawImage(i, 0, 0, W, H, null); g.setColor(new Color(20, 20, 26)); g.fillRect(0, H, W, PE); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setFont(new Font("Segoe UI", Font.PLAIN, 14)); texto(g, l1, H + 16, 0.6F); texto(g, l2, H + 34, 1F); g.dispose();
        ByteArrayOutputStream m = new ByteArrayOutputStream(); ImageWriter r = ImageIO.getImageWritersByFormatName("jpeg").next(); ImageWriteParam p = r.getDefaultWriteParam(); p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); p.setCompressionQuality(0.8F); MemoryCacheImageOutputStream s = new MemoryCacheImageOutputStream(m); r.setOutput(s); r.write(null, new IIOImage(q, null, null), p); s.flush(); r.dispose();
        synchronized (saida) { saida.writeInt(m.size()); m.writeTo(saida); saida.flush(); }
    }
    static void texto(Graphics2D g, String t, int y, float f) { Color c = t.startsWith("CERTO") ? new Color(120, 230, 130) : t.startsWith("ERRADO") ? new Color(255, 110, 110) : new Color(220, 220, 230); g.setColor(new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f))); g.drawString(t.length() > 120 ? t.substring(0, 120) + "..." : t, 8, y); }
}
