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

    static void montar() {
        Item pedra = Item.getItemFromBlock(Blocks.cobblestone), terra = Item.getItemFromBlock(Blocks.dirt);
        c(10, () -> { X = (int) Math.floor(mc().thePlayer.posX); Z = (int) Math.floor(mc().thePlayer.posZ) + 5; mc().thePlayer.addStat(net.minecraft.stats.AchievementList.openInventory, 1); });
        s(() -> { sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doDaylightCycle", "false"); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            sw().setBlock(X - 3, Y, Z, Blocks.stone); for (int dx = -2; dx <= 2; dx += 2) sw().setBlock(X + dx, Y + 1, Z, Blocks.chest, 2, 3);
            ((IInventory) sw().getTileEntity(X - 2, Y + 1, Z)).setInventorySlotContents(0, new ItemStack(Blocks.cobblestone, 64)); ((IInventory) sw().getTileEntity(X, Y + 1, Z)).setInventorySlotContents(5, new ItemStack(Blocks.dirt, 50));
            for (int i = 0; i < 5; i++) usa(new ItemStack(SccPort.cable, 8), X - 3 + i, Y, Z, 5); });
        s(() -> { int q = 0; for (int i = -2; i <= 2; i++) if (sw().getBlock(X + i, Y, Z) == SccPort.cable) q++; ok("cinco cabos postos com a mao", 5, q); ok("sem conector o cabo nao le bau nenhum", 0, rede(X).storages().size());
            for (int dx = -2; dx <= 2; dx += 2) usa(new ItemStack(SccPort.storageConnector, 4), X + dx, Y, Z, 1); });
        s(() -> { NetworkView v = rede(X - 2); ok("cabos na rede", 5, v.nodeCount()); ok("os tres conectores acham os tres baus", 3, v.storages().size()); ok("conta a pedra e a terra", "64 50", n(v, pedra) + " " + n(v, terra));
            ItemStack so = v.insert(new ItemStack(Items.diamond, 64), false); ok("guardar 64 diamantes pela rede", "null 64", so + " " + real(Items.diamond)); ItemStack sai = v.extract(new ItemStack(Items.diamond), 40, false); ok("tirar 40", "40 24", (sai == null ? 0 : sai.stackSize) + " " + real(Items.diamond)); });
        olha(1, 1, 1, 0, 0); passos.remove(passos.size() - 1); passos.remove(passos.size() - 1);
        c(20, () -> noServidor.add(() -> { sp().capabilities.isFlying = true; sp().sendPlayerAbilities(); sp().playerNetServerHandler.setPlayerLocation(X + 0.5, Y - 0.5, Z - 3.5, 0, 0); }));
        c(5, () -> foto("c1-rede"));
        for (int i = 0; i < 6; i++) { int k = i; c(6, () -> foto("c2-anima-" + k)); }
        c(20, () -> noServidor.add(() -> sp().playerNetServerHandler.setPlayerLocation(X + 1.2, Y - 0.2, Z - 1.6, 20, -8)));
        c(5, () -> foto("c3-perto"));
        s(() -> { sp().inventory.setInventorySlotContents(sp().inventory.currentItem, null); sp().openGui(SccPort.instance, GuiHandler.BASE + 1, sw(), X, Y, Z); });
        c(20, () -> {}); c(5, () -> { diz("tela aberta: " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getSimpleName())); foto("c4-tela-conector"); });
        botaoCon("acesso: so importar", -13, 11, "IMPORT|EXPORT", "flow"); c(5, () -> foto("b1-acesso")); botaoCon("acesso de novo", -13, 11, "IMPORT|EXPORT", "flow"); c(5, () -> foto("b2-acesso")); botaoCon("acesso volta aos dois", -13, 11, "BOTH", "flow");
        botaoCon("lista de bloqueio liga", -13, 29, "true", "black"); botaoCon("lista de bloqueio desliga", -13, 29, "false", "black"); botaoCon("filtro esconde liga", -13, 47, "true", "reads"); botaoCon("filtro esconde desliga", -13, 47, "false", "reads");
        botaoCon("guardar mais", 145, 73, "1", "prio"); botaoCon("guardar mais", 145, 73, "2", "prio"); botaoCon("guardar menos", 129, 73, "1", "prio"); botaoCon("guardar zero", 161, 73, "0", "prio");
        botaoCon("tirar mais", 145, 89, "1", "take"); botaoCon("tirar menos", 129, 89, "0", "take"); c(5, () -> foto("b3-prioridade")); botaoCon("tirar igual", 161, 89, "false", "own");
        for (int i = 0; i < 6; i++) { int k = i; c(4, () -> foto("b4-palco-" + k)); }
        c(5, () -> mc().thePlayer.closeScreen());
        s(() -> { TileEntityCable t = BlockCable.cableAt(sw(), X + 2, Y, Z); t.getPart(1).filter().set(0, "minecraft:dirt"); t.markPartChanged(); NetworkView v = rede(X); long d = real(Items.emerald); v.insert(new ItemStack(Items.emerald, 64), false); IInventory b = (IInventory) sw().getTileEntity(X + 2, Y + 1, Z); boolean errado = false; for (int i = 0; i < 27; i++) if (b.getStackInSlot(i) != null && b.getStackInSlot(i).getItem() == Items.emerald) errado = true; ok("filtro so de terra nao recebe esmeralda", "false 64", errado + " " + (real(Items.emerald) - d)); });
        s(() -> { sw().func_147480_a(X, Y, Z, true); { List<String> logo = new ArrayList<>(); for (Object o : sw().getEntitiesWithinAABB(EntityItem.class, area())) { EntityItem q = (EntityItem) o; q.delayBeforeCanPickup = 400; logo.add(q.getEntityItem().toString()); } diz("no instante da quebra cairam " + logo); } NetworkView a = rede(X - 2), b = rede(X + 2); ok("cortar o cabo do meio separa a rede", "2 1 | 2 1", a.nodeCount() + " " + a.storages().size() + " | " + b.nodeCount() + " " + b.storages().size()); });
        c(10, () -> {}); c(5, () -> foto("c5-cortado"));
        s(() -> { List<String> caiu = new ArrayList<>(); for (Object o : sw().getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(X - 4, Y - 3, Z - 4, X + 5, Y + 4, Z + 5))) { ItemStack i = ((EntityItem) o).getEntityItem(); caiu.add(i.stackSize + " " + Item.itemRegistry.getNameForObject(i.getItem()).toString().replace("scc_unofficial:", "")); } Collections.sort(caiu); ok("quebrar devolve o cabo e o conector", "[1 cable, 1 storage_connector]", caiu);
            usa(new ItemStack(SccPort.cable, 8), X - 1, Y, Z, 5); usa(new ItemStack(SccPort.storageConnector, 4), X, Y, Z, 1); ok("consertar junta tudo de novo", "5 3", rede(X).nodeCount() + " " + rede(X).storages().size()); });
        s(() -> { NetworkView v = rede(X); long t0 = System.nanoTime(); for (int i = 0; i < 2000; i++) { ItemStack a = v.extract(new ItemStack(Blocks.dirt), 32, false); if (a != null) v.insert(a, false); } diz("tirar e devolver 32: " + (System.nanoTime() - t0) / 2000000 + " us"); ok("nada mudou depois de 2000 voltas", "64 50", real(pedra) + " " + real(terra)); });
        // a real survival player aims at the cable and then at the connector
        s(() -> { limpaChao(); sp().theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL); quebraMao(X - 2, 0.5); });
        c(5, () -> {}); s(() -> { TileEntityCable t = BlockCable.cableAt(sw(), X - 2, Y, Z); ok("mirar no cabo quebra so o cabo, o conector fica", "[1 cable] | cabo false, conectores 1", chao() + " | cabo " + (t != null && t.hasCable()) + ", conectores " + (t == null ? 0 : t.partCount())); limpaChao(); usa(new ItemStack(SccPort.cable, 8), X - 2, Y, Z, 2); t = BlockCable.cableAt(sw(), X - 2, Y, Z); ok("por o cabo de volta reaproveita o conector", "true 1", (t != null && t.hasCable()) + " " + (t == null ? 0 : t.partCount())); quebraMao(X - 2, 0.9); });
        c(5, () -> {}); s(() -> { TileEntityCable t = BlockCable.cableAt(sw(), X - 2, Y, Z); ok("mirar no conector quebra so o conector, o cabo fica", "[1 storage_connector] | cabo true, conectores 0", chao() + " | cabo " + (t != null && t.hasCable()) + ", conectores " + (t == null ? -1 : t.partCount())); limpaChao(); usa(new ItemStack(SccPort.storageConnector, 4), X - 1, Y, Z, 3); quebraMao(X - 1, 0.5); });
        c(5, () -> {}); s(() -> { TileEntityCable t = BlockCable.cableAt(sw(), X - 1, Y, Z); ok("conector atras do cabo: mirar no cabo quebra o cabo", "[1 cable] | conectores 1", chao() + " | conectores " + (t == null ? -1 : t.partCount())); limpaChao(); usa(new ItemStack(SccPort.cable, 8), X - 1, Y, Z, 2); usa(new ItemStack(SccPort.storageConnector, 4), X - 2, Y, Z, 1); sp().theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE); });
        // connectors alone, looking at a chest from every side
        s(() -> { int bx = X + 8; sw().setBlock(bx, Y + 1, Z, Blocks.chest, 2, 3); sp().setSneaking(true); for (int l = 0; l < 6; l++) usa(new ItemStack(SccPort.storageConnector, 4), bx, Y + 1, Z, l); sp().setSneaking(false); int q = 0; for (net.minecraftforge.common.util.ForgeDirection d : net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) if (sw().getBlock(bx + d.offsetX, Y + 1 + d.offsetY, Z + d.offsetZ) == SccPort.storageConnector) q++; ok("conectores em volta do bau, abaixado", 6, q); });
        c(20, () -> noServidor.add(() -> sp().playerNetServerHandler.setPlayerLocation(X + 10.5, Y + 1.2, Z - 2.0, 35, 25)));
        c(5, () -> foto("c6-conectores"));
        s(() -> sw().setWorldTime(18000)); c(20, () -> noServidor.add(() -> { sw().setWorldTime(18000); sp().playerNetServerHandler.setPlayerLocation(X + 0.5, Y - 0.5, Z - 3.5, 0, 0); })); c(10, () -> {}); c(5, () -> foto("c7-noite"));
        s(() -> { for (int i = 0; i < 9; i++) sp().inventory.setInventorySlotContents(i, null); sp().inventory.setInventorySlotContents(0, new ItemStack(SccPort.cable, 12)); sp().inventory.setInventorySlotContents(1, new ItemStack(SccPort.storageConnector, 5)); sw().setWorldTime(6000); }); c(20, () -> mc().thePlayer.inventory.currentItem = 0); c(5, () -> foto("c8-na-mao"));
    }
}