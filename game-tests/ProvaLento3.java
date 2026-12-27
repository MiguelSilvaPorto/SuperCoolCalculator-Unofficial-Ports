package io.github.miguelsilvaporto.sccport.prova;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.*;
import net.minecraft.world.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.*;
import io.github.miguelsilvaporto.sccport.block.*;
import io.github.miguelsilvaporto.sccport.storage.*;

/** Reviewer's proof with a real client. Never committed. */
@Mod(modid = "scc_prova_cabos", name = "SCC prova cabos", version = "1", acceptableRemoteVersions = "*")
public class ProvaCabos {

    static final Queue<Runnable> noServidor = new ConcurrentLinkedQueue<>();
    static final List<Object[]> passos = new ArrayList<>();
    static int falhas, espera, passo, vida, X, Z;
    static final int Y = 5;
    static boolean lancado; static int presoNoMenu, tentativas = 1;

    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object esperado, Object veio) { boolean c = String.valueOf(esperado).equals(String.valueOf(veio)); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + esperado + ", veio " + veio); }

    @Mod.EventHandler public void init(FMLInitializationEvent e) { if (e.getSide().isClient()) { FMLCommonHandler.instance().bus().register(this); montar(); } }
    static Minecraft mc() { return Minecraft.getMinecraft(); }
    static EntityPlayerMP sp() { return (EntityPlayerMP) MinecraftServer.getServer().getConfigurationManager().playerEntityList.get(0); }
    static WorldServer sw() { return MinecraftServer.getServer().worldServerForDimension(0); }

    static int noMenu;

    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) { if (e.phase != TickEvent.Phase.END) return; Runnable r; while ((r = noServidor.poll()) != null) try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO excecao no servidor " + t); t.printStackTrace(); } }

    @SubscribeEvent
    public void cliente(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (++vida > 20 * 200) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
        if (!lancado) {
            if (!(mc().currentScreen instanceof GuiMainMenu)) { if (vida % 100 == 0) diz("INFO esperando o menu, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName())); if (vida > 600 && mc().theWorld == null) mc().displayGuiScreen(new GuiMainMenu()); return; } lancado = true; mc().gameSettings.pauseOnLostFocus = false;
            mc().getLanguageManager().setCurrentLanguage(new net.minecraft.client.resources.Language("pt_BR", "BR", "Portugues", false)); mc().gameSettings.language = "pt_BR"; mc().refreshResources();
            mc().launchIntegratedServer("cabos" + System.currentTimeMillis(), "cabos", new WorldSettings(5L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT)); espera = 60; return;
        }
        if (mc().theWorld == null || mc().thePlayer == null) { if (++presoNoMenu % 100 == 0) diz("INFO sem mundo ha " + presoNoMenu / 20 + " s, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName()) + ", tentativa " + tentativas); if (presoNoMenu >= 400 && passo == 0 && tentativas < 3) { diz("INFO preso no menu, tento de novo"); tentativas++; noMenu = 0; mc().loadWorld(null); presoNoMenu = 0; lancado = false; mc().displayGuiScreen(new GuiMainMenu()); } return; } mc().guiAchievement.func_146257_b(); if (espera-- > 0) return;
        if (passo >= passos.size()) { diz("FIM falhas=" + falhas); FMLCommonHandler.instance().exitJava(0, true); return; }
        Object[] p = passos.get(passo++); espera = (Integer) p[0];
        try { ((Runnable) p[1]).run(); } catch (Throwable t) { falhas++; diz("ERRADO excecao no passo " + passo + " " + t); t.printStackTrace(); }
    }

    static void c(int depois, Runnable r) { passos.add(new Object[] { depois, r }); }
    static void s(Runnable r) { passos.add(new Object[] { 8, (Runnable) () -> noServidor.add(r) }); }
    static int campoI(Class<?> k, Object o, String n) throws Exception { java.lang.reflect.Field f = k.getDeclaredField(n); f.setAccessible(true); return f.getInt(o); }
    static int[] ondeCon;
    static void botaoCon(String nome, int dx, int dy, String esperado, String qual) {
        c(8, () -> { try { Object g = mc().currentScreen; Class<?> k = g.getClass(), b = net.minecraft.client.gui.inventory.GuiContainer.class;
            ondeCon = new int[] { campoI(k, g, "blockX"), campoI(k, g, "blockY"), campoI(k, g, "blockZ"), campoI(k, g, "encodedSide") };
            java.lang.reflect.Method m = null; for (Class<?> q = k; m == null; q = q.getSuperclass()) try { m = q.getDeclaredMethod("mouseClicked", int.class, int.class, int.class); } catch (NoSuchMethodException e) { }
            m.setAccessible(true); m.invoke(g, campoI(b, g, "guiLeft") + dx, campoI(b, g, "guiTop") + dy, 0); } catch (Exception e) { throw new RuntimeException(e); } });
        s(() -> { io.github.miguelsilvaporto.sccport.storage.ConnectorState t = io.github.miguelsilvaporto.sccport.block.ConnectorLookup.find(sw(), ondeCon[0], ondeCon[1], ondeCon[2], ondeCon[3]).state();
            String v = String.valueOf(qual.equals("flow") ? (Object) t.flow() : qual.equals("black") ? (Object) t.filter().blacklist() : qual.equals("reads") ? (Object) t.filterReads() : qual.equals("prio") ? (Object) t.priority() : qual.equals("take") ? (Object) t.extractPriority() : (Object) t.hasOwnExtractPriority());
            ok("botao " + nome + " (" + v + ")", true, v.matches(esperado)); });
    }
    static void foto(String n) { ScreenShotHelper.saveScreenshot(mc().mcDataDir, n + ".png", mc().displayWidth, mc().displayHeight, mc().getFramebuffer()); diz("foto " + n); }
    static void olha(double x, double y, double z, float yaw, float pitch) { s(() -> { sp().capabilities.isFlying = true; sp().sendPlayerAbilities(); sp().playerNetServerHandler.setPlayerLocation(x, y, z, yaw, pitch); }); c(15, () -> { mc().thePlayer.capabilities.isFlying = true; }); }
    static void usa(ItemStack st, int x, int y, int z, int lado) { sp().inventory.setInventorySlotContents(sp().inventory.currentItem, st); sp().theItemInWorldManager.activateBlockOrUseItem(sp(), sw(), st, x, y, z, lado, 0.5F, lado == 1 ? 1F : 0.5F, 0.5F); }
    static NetworkView rede(int x) { return NetworkCache.view(sw(), x, Y, Z); }
    static long n(NetworkView v, Item i) { return v.count(ItemKey.of(new ItemStack(i))); }
    static long real(Item it) { long q = 0; for (int dx = -2; dx <= 2; dx += 2) { IInventory b = (IInventory) sw().getTileEntity(X + dx, Y + 1, Z); for (int i = 0; i < b.getSizeInventory(); i++) if (b.getStackInSlot(i) != null && b.getStackInSlot(i).getItem() == it) q += b.getStackInSlot(i).stackSize; } return q; }

    static AxisAlignedBB area() { return AxisAlignedBB.getBoundingBox(X - 6, Y - 4, Z - 6, X + 7, Y + 5, Z + 6); }
    static void limpaChao() { for (Object o : sw().getEntitiesWithinAABB(EntityItem.class, area())) ((EntityItem) o).setDead(); }
    static List<String> chao() { List<String> r = new ArrayList<>(); for (Object o : sw().getEntitiesWithinAABB(EntityItem.class, area())) { ItemStack i = ((EntityItem) o).getEntityItem(); r.add(i.stackSize + " " + Item.itemRegistry.getNameForObject(i.getItem()).toString().replace("scc_unofficial:", "")); } Collections.sort(r); return r; }
    static void quebraMao(int x, double altura) { double ex = x + 0.5, ez = Z - 1.5, ey = Y - 1 + sp().getEyeHeight(); double dy = Y + altura - ey, dz = Z + (altura > 0.8 ? 0.1 : 0.4) - ez; sp().setPositionAndRotation(ex, Y - 1, ez, 0F, (float) -Math.toDegrees(Math.atan2(dy, dz))); sp().theItemInWorldManager.tryHarvestBlock(x, Y, Z); for (Object o : sw().getEntitiesWithinAABB(EntityItem.class, area())) ((EntityItem) o).delayBeforeCanPickup = 400; }

    static int G, PX, PZ; static long clique = -1, tBloco, tTela; static int[] tela0; static String tipo; static final Map<String, List<long[]>> medidas = new TreeMap<>();
    static int[] centro() { int w = mc().displayWidth, h = mc().displayHeight, n = 140; java.nio.IntBuffer b = org.lwjgl.BufferUtils.createIntBuffer(n * n); org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1); org.lwjgl.opengl.GL11.glReadPixels(w / 2 - n / 2, h / 2 - n / 2, n, n, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV, b); int[] a = new int[n * n]; b.get(a); return a; }
    static boolean temNoCliente() { if (tipo.contains("no conector")) return mc().theWorld.getBlock(PX, G, PZ + 2) == SccPort.cable; if (tipo.contains("no cabo")) { TileEntityCable t = BlockCable.cableAt(mc().theWorld, PX, G, PZ + 2); return t != null && t.partCount() > 0; } return !mc().theWorld.isAirBlock(PX, G, PZ + 2); }
    static int[] pronta; static boolean clicar;
    @SubscribeEvent public void quadro(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || mc().theWorld == null) return;
        if (clicar) { clicar = false; tela0 = centro(); tBloco = tTela = -1; clique = System.nanoTime(); if (temNoCliente() && tipo.contains(" no c")) { falhas++; diz("ERRADO ja estava la antes do clique: " + tipo); } foto("k-" + tipo.charAt(0) + "-antes"); ItemStack st = mc().thePlayer.inventory.getCurrentItem(); clique = System.nanoTime(); int ly = tipo.contains(" no c") ? G : G - 1;
            mc().playerController.onPlayerRightClick(mc().thePlayer, mc().theWorld, st, PX, ly, PZ + 2, 1, net.minecraft.util.Vec3.createVectorHelper(PX + 0.5, ly + 1, PZ + 2.5)); return; }
        if (clique < 0) return;
        long d = (System.nanoTime() - clique) / 1000; if (tBloco < 0 && temNoCliente()) tBloco = d;
        int[] a = centro(); int dif = 0; for (int i = 0; i < a.length; i++) if (((a[i] ^ tela0[i]) & 0xF0F0F0) != 0) dif++; if (tTela < 0 && dif > 40) tTela = d;
        if (tBloco >= 0 && tTela >= 0 || d > 600000) { if (!medidas.containsKey(tipo)) medidas.put(tipo, new ArrayList<>()); medidas.get(tipo).add(new long[] { tBloco, tTela }); clique = -1; foto("k-" + tipo.charAt(0) + "-depois"); if (mc().currentScreen != null) { falhas++; diz("ERRADO abriu uma janela: " + tipo); mc().thePlayer.closeScreen(); } }
    }
    static void mede(String nome, ItemStack st, boolean cabo) {
        for (int v = 0; v < 7; v++) {
            s(() -> { sw().setBlockToAir(PX, G, PZ + 2); if (cabo) sw().setBlock(PX, G, PZ + 2, SccPort.cable, BlockCable.META_CABLE, 3); if (nome.contains("no conector")) sw().setBlock(PX, G, PZ + 2, SccPort.storageConnector, 2, 3); sp().inventory.setInventorySlotContents(0, st.copy()); sp().inventoryContainer.detectAndSendChanges(); });
            c(12, () -> { mc().thePlayer.inventory.currentItem = 0; tipo = nome; }); c(16, () -> { clicar = true; });
        }
        c(1, () -> { List<long[]> l = medidas.get(nome); if (l == null || l.size() < 5) { ok("mediu " + nome, 9, l == null ? 0 : l.size()); return; } long[] b = l.stream().mapToLong(x -> x[0]).sorted().toArray(), t = l.stream().mapToLong(x -> x[1]).sorted().toArray();
            diz(String.format("TEMPO %-28s medidas %d | no mundo do jogador: mediana %.0f ms, pior %.0f | na tela: mediana %.0f ms, pior %.0f", nome, l.size(), b[b.length / 2] / 1e3, b[b.length - 1] / 1e3, t[t.length / 2] / 1e3, t[t.length - 1] / 1e3)); });
    }
    static void montar() {
        c(10, () -> { mc().thePlayer.addStat(net.minecraft.stats.AchievementList.openInventory, 1); PX = (int) Math.floor(mc().thePlayer.posX); PZ = (int) Math.floor(mc().thePlayer.posZ); });
        s(() -> { sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doDaylightCycle", "false"); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); G = sw().getTopSolidOrLiquidBlock(PX, PZ + 2);
            for (Object o : new ArrayList<Object>(sw().loadedEntityList)) if (o instanceof net.minecraft.entity.EntityLiving) ((net.minecraft.entity.Entity) o).setDead(); sp().playerNetServerHandler.setPlayerLocation(PX + 0.5, G, PZ + 0.5, 0F, 45F); });
        c(60, () -> {}); c(5, () -> foto("t0-antes"));
        mede("1 pedra (Minecraft)", new ItemStack(Blocks.stone, 8), false); mede("2 cabo", new ItemStack(SccPort.cable, 8), false); mede("3 conector sozinho", new ItemStack(SccPort.storageConnector, 8), false); mede("4 conector no cabo", new ItemStack(SccPort.storageConnector, 8), true); mede("5 cabo no conector", new ItemStack(SccPort.cable, 8), false);
        c(5, () -> foto("t1-depois"));
    }
}