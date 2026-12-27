package io.github.miguelsilvaporto.sccport.prova;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.parts.*;
import io.github.miguelsilvaporto.sccport.order.*;
import io.github.miguelsilvaporto.sccport.order.client.*;
import io.github.miguelsilvaporto.sccport.terminal.*;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;

/** Reviewer's proof with a real client. Never committed. */
@Mod(modid = "scc_prova_cliente", name = "SCC prova cliente", version = "1", acceptableRemoteVersions = "*")
public class ProvaCliente {

    static final Queue<Runnable> noServidor = new ConcurrentLinkedQueue<>();
    static final List<Object[]> passos = new ArrayList<>();
    static int falhas, espera = 0, passo = 0, vida = 0;
    static boolean lancado; static int presoNoMenu, tentativas = 1;
    static int X, Y = 5, Z;
    static final List<int[]> baus = new ArrayList<>();
    static volatile TreeMap<String, Long> antes;

    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object esperado, Object veio) {
        boolean c = String.valueOf(esperado).equals(String.valueOf(veio));
        if (!c) falhas++;
        diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + esperado + ", veio " + veio);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) { if (e.getSide().isClient()) { FMLCommonHandler.instance().bus().register(this); montar(); } }

    static Minecraft mc() { return Minecraft.getMinecraft(); }
    static EntityPlayerMP sp() { return (EntityPlayerMP) MinecraftServer.getServer().getConfigurationManager().playerEntityList.get(0); }
    static WorldServer sw() { return MinecraftServer.getServer().worldServerForDimension(0); }

    static int noMenu;

    @SubscribeEvent
    public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Runnable r;
        while ((r = noServidor.poll()) != null) try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO excecao no servidor " + t); t.printStackTrace(); }
    }

    @SubscribeEvent
    public void cliente(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (++vida > 20 * 300) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
        if (!lancado) {
            if (!(mc().currentScreen instanceof GuiMainMenu)) { if (vida % 100 == 0) diz("INFO esperando o menu, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName())); if (vida > 600 && mc().theWorld == null) mc().displayGuiScreen(new GuiMainMenu()); return; }
            if (++noMenu < 60) return;
            lancado = true;
            mc().gameSettings.pauseOnLostFocus = false; mc().gameSettings.language = "pt_BR"; mc().getLanguageManager().setCurrentLanguage(new net.minecraft.client.resources.Language("pt_BR", "BR", "Portugues", false)); mc().refreshResources();
            mc().launchIntegratedServer("prova" + System.currentTimeMillis(), "prova", new WorldSettings(5L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            espera = 60;
            return;
        }
        if (mc().theWorld == null || mc().thePlayer == null) { if (++presoNoMenu % 100 == 0) diz("INFO sem mundo ha " + presoNoMenu / 20 + " s, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName()) + ", tentativa " + tentativas); if (presoNoMenu >= 400 && passo == 0 && tentativas < 3) { diz("INFO preso no menu, tento de novo"); tentativas++; noMenu = 0; mc().loadWorld(null); presoNoMenu = 0; lancado = false; mc().displayGuiScreen(new GuiMainMenu()); } return; } mc().guiAchievement.func_146257_b();
        if (!noServidor.isEmpty()) return;
        if (espera-- > 0) return;
        if (passo >= passos.size()) { diz("FIM falhas=" + falhas); FMLCommonHandler.instance().exitJava(0, true); return; }
        Object[] p = passos.get(passo++);
        espera = (Integer) p[0];
        try { ((Runnable) p[1]).run(); } catch (Throwable t) { falhas++; diz("ERRADO excecao no passo " + passo + " " + t); t.printStackTrace(); }
    }

    static int filmar; static String filme; static long filmeInicio; static final List<Object[]> quadros = new ArrayList<>();
    static void filma(String n, int q) { quadros.clear(); filme = n; filmar = q; filmeInicio = 0; }
    @SubscribeEvent
    public void desenho(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || filmar <= 0 || !(mc().currentScreen instanceof GuiTerminal)) return;
        long agora = System.currentTimeMillis(); if (filmeInicio == 0) filmeInicio = agora;
        if (!quadros.isEmpty() && agora - filmeInicio - (Long) quadros.get(quadros.size() - 1)[0] < 25) return;
        int w = mc().displayWidth, h = mc().displayHeight; java.nio.IntBuffer b = org.lwjgl.BufferUtils.createIntBuffer(w * h);
        org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, w, h, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV, b);
        int[] a = new int[w * h]; b.get(a); quadros.add(new Object[] { agora - filmeInicio, a, w, h }); filmar--;
    }
    static void salvaFilme() {
        int n = 0; for (Object[] q : quadros) try { int w = (Integer) q[2], h = (Integer) q[3]; int[] a = (int[]) q[1]; java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(w, h, 1);
            for (int y = 0; y < h; y++) i.setRGB(0, y, w, 1, a, (h - 1 - y) * w, w);
            javax.imageio.ImageIO.write(i, "png", new java.io.File(mc().mcDataDir, String.format("screenshots/f-%s-%02d-%05d.png", filme, n++, (Long) q[0]))); } catch (Exception x) { throw new RuntimeException(x); }
        diz("filme " + filme + " quadros " + n + " ate " + (quadros.isEmpty() ? -1 : quadros.get(quadros.size() - 1)[0]) + " ms"); quadros.clear();
    }
    static void c(int depois, Runnable r) { passos.add(new Object[] { depois, r }); }
    static void s(Runnable r) { passos.add(new Object[] { 8, (Runnable) () -> noServidor.add(r) }); }

    static void soma(Map<String, Long> m, ItemStack st) {
        if (st == null) return;
        String k = Item.itemRegistry.getNameForObject(st.getItem()) + "/" + st.getItemDamage() + "/" + st.getTagCompound();
        m.put(k, (m.containsKey(k) ? m.get(k) : 0L) + st.stackSize);
    }
    static TreeMap<String, Long> tudo() {
        TreeMap<String, Long> m = new TreeMap<>();
        for (int[] b : baus) { Object t = sw().getTileEntity(b[0], b[1], b[2]); if (t instanceof IInventory) for (int i = 0; i < ((IInventory) t).getSizeInventory(); i++) soma(m, ((IInventory) t).getStackInSlot(i)); }
        for (ItemStack i : sp().inventory.mainInventory) soma(m, i);
        soma(m, sp().inventory.getItemStack());
        return m;
    }
    static void conserva(String n) { ok(n + ": nada sumiu nem duplicou", antes.hashCode() + " " + antes.size(), tudo().hashCode() + " " + tudo().size()); }

    static Object campo(String n) throws Exception { Field f = GuiTerminal.class.getDeclaredField(n); f.setAccessible(true); return f.get(mc().currentScreen); }
    static int num(Class<?> k, String n) throws Exception { Field f = k.getDeclaredField(n); f.setAccessible(true); return f.getInt(mc().currentScreen); }
    @SuppressWarnings("unchecked")
    static List<TerminalEntry> vista() { try { return ((TerminalViewModel) campo("viewModel")).getView(); } catch (Exception e) { throw new RuntimeException(e); } }
    static int achar(Item it) { List<TerminalEntry> v = vista(); for (int i = 0; i < v.size(); i++) if (v.get(i).getKey().getItem() == it) return i; return -1; }
    static void mouse(int x, int y, int b) {
        try {
            Method m = GuiTerminal.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class); m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
            m = GuiTerminal.class.getDeclaredMethod("mouseMovedOrUp", int.class, int.class, int.class); m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static void clicaItem(Item it, int b) {
        try { int i = achar(it) - ((Integer) campo("scrollRow")) * 9; if (i < 0 || i >= 54) throw new RuntimeException("item fora da tela " + i);
            mouse(num(GuiContainer.class, "guiLeft") + 8 + (i % 9) * 18 + 8, num(GuiContainer.class, "guiTop") + 33 + (i / 9) * 18 + 8, b); } catch (RuntimeException e) { throw e; } catch (Exception e) { throw new RuntimeException(e); }
    }
    static void tecla(char ch, int k) { try { Method m = GuiTerminal.class.getDeclaredMethod("keyTyped", char.class, int.class); m.setAccessible(true); m.invoke(mc().currentScreen, ch, k); } catch (Exception e) { throw new RuntimeException(e); } }
    static List<String> ordem;
    static List<String> nomes() { List<String> r = new ArrayList<>(); for (TerminalEntry e : vista()) r.add(String.valueOf(e.getKey())); return r; }
    static void botao(int x, int y, int b) { try { mouse(num(GuiContainer.class, "guiLeft") + x, num(GuiContainer.class, "guiTop") + y, b); } catch (Exception e) { throw new RuntimeException(e); } }
    static void foto(String n) { diz("foto " + ScreenShotHelper.saveScreenshot(mc().mcDataDir, n + ".png", mc().displayWidth, mc().displayHeight, mc().getFramebuffer()).getUnformattedText()); }
    static void manda(int x, int area, int b, boolean shift, int slot, ItemStack alvo) { SccPort.network.sendToServer(new TerminalClickMessage(x, Y, Z, area, b, shift, slot, alvo)); }
    static String cursor(ItemStack i) { return i == null ? "vazio" : i.stackSize + " " + Item.itemRegistry.getNameForObject(i.getItem()); }
    static io.github.miguelsilvaporto.sccport.storage.NetworkView rede() { return io.github.miguelsilvaporto.sccport.storage.NetworkCache.view(sw(), X, Y, Z); }
    static void usa(ItemStack st, int x, int y, int z, int lado) { sp().inventory.setInventorySlotContents(sp().inventory.currentItem, st); if (st != null) sp().theItemInWorldManager.activateBlockOrUseItem(sp(), sw(), st, x, y, z, lado, 0.5F, lado == 1 ? 1F : 0.5F, 0.5F); }
    static void bau(int x, int y, int z) { sw().setBlock(x, y, z, Blocks.chest, 2, 3); baus.add(new int[] { x, y, z }); }

    /** A tank with 16 buckets, as other mods have it. */
    public static class Tanque extends net.minecraftforge.fluids.TileFluidHandler { public Tanque() { tank = new net.minecraftforge.fluids.FluidTank(16000); } int mb() { return tank.getFluidAmount(); } }
    public static class BlocoTanque extends net.minecraft.block.BlockContainer { public BlocoTanque() { super(net.minecraft.block.material.Material.iron); setBlockName("tanque_prova"); } public net.minecraft.tileentity.TileEntity createNewTileEntity(World w, int m) { return new Tanque(); } }
    static BlocoTanque bloco;
    @Mod.EventHandler public void pre(cpw.mods.fml.common.event.FMLPreInitializationEvent e) { bloco = new BlocoTanque(); cpw.mods.fml.common.registry.GameRegistry.registerBlock(bloco, "tanque_prova"); cpw.mods.fml.common.registry.GameRegistry.registerTileEntity(Tanque.class, "tanque_prova"); }

    static Tanque tq(int x, int y, int z) { return (Tanque) sw().getTileEntity(x, y, z); }
    static List<?> celulas() { try { Method m = GuiTerminal.class.getDeclaredMethod("cells"); m.setAccessible(true); return (List<?>) m.invoke(mc().currentScreen); } catch (Exception e) { throw new RuntimeException(e); } }
    static String fluidos() { StringBuilder b = new StringBuilder(); for (Object o : celulas()) { TerminalCell c = (TerminalCell) o; if (c.fluid() != null) b.append(c.fluid().getKey().getName()).append(' ').append(c.fluid().getAmount()).append("; "); } return b.toString().trim(); }
    static void clicaFluido(String n, int b) { List<?> l = celulas(); for (int i = 0; i < l.size(); i++) { TerminalCell c = (TerminalCell) l.get(i); if (c.fluid() != null && c.fluid().getKey().getName().equals(n)) { try { mouse(num(GuiContainer.class, "guiLeft") + 8 + (i % 9) * 18 + 8, num(GuiContainer.class, "guiTop") + 33 + (i / 9) * 18 + 8, b); } catch (Exception e) { throw new RuntimeException(e); } return; } } throw new RuntimeException("sem " + n); }
    static void clicaVazio(int b) { try { mouse(num(GuiContainer.class, "guiLeft") + 8 + 4 * 18 + 8, num(GuiContainer.class, "guiTop") + 33 + 4 * 18 + 8, b); } catch (Exception e) { throw new RuntimeException(e); } }
    static long baldes(Item it) { long n = 0; IInventory a = (IInventory) sw().getTileEntity(X + 1, Y, Z + 1); for (int i = 0; i < 27; i++) if (a.getStackInSlot(i) != null && a.getStackInSlot(i).getItem() == it) n += a.getStackInSlot(i).stackSize; return n; }
    static String estado() { return "agua " + tq(X - 1, Y, Z + 1).mb() + " lava " + tq(X, Y + 1, Z + 1).mb() + " vazios " + baldes(Items.bucket) + " mao " + cursor(sp().inventory.getItemStack()); }

    static void montar() {
        s(() -> { EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 4; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            for (int a = -8; a <= 1; a++) sw().setBlock(X + a, Y, Z, SccPort.cable, 1, 3); sw().setBlock(X + 2, Y, Z, SccPort.storageConnector, 5, 3); bau(X + 3, Y, Z); sw().setBlock(X, Y, Z - 1, SccPort.storageTerminal, 2, 3); sw().setBlock(X + 1, Y + 1, Z, SccPort.calculatorController);
            bu().setInventorySlotContents(0, new ItemStack(Blocks.cobblestone, 64)); bu().setInventorySlotContents(1, new ItemStack(Blocks.cobblestone, 40)); bu().setInventorySlotContents(2, new ItemStack(Blocks.log, 30)); energia(); p.playerNetServerHandler.setPlayerLocation(X - 3.5, Y, Z - 4.5, 0F, 10F); }); c(40, () -> {});
        // interface
        s(() -> { sw().setBlock(X - 1, Y + 1, Z, PartsMod.blockInterface); it().setFilterEntry(0, "minecraft:cobblestone"); it().engine().setTemplateItem(0, new ItemStack(Blocks.cobblestone)); it().setAmount(0, 16); energia(); }); c(80, () -> {});
        s(() -> { ok("interface: separou 16 da rede", "16 88", n(it(), Blocks.cobblestone) + " " + n(bu(), Blocks.cobblestone)); ItemStack k = it().decrStackSize(0, 5); diz("tirei " + k); }); c(80, () -> {});
        s(() -> { ok("interface: repos o que tiraram", "16 83", n(it(), Blocks.cobblestone) + " " + n(bu(), Blocks.cobblestone)); int antes = nf(it()); sw().setBlock(X - 1, Y + 2, Z, Blocks.hopper, 0, 3); ((IInventory) sw().getTileEntity(X - 1, Y + 2, Z)).setInventorySlotContents(0, new ItemStack(Items.gold_ingot, 6)); }); c(100, () -> {});
        s(() -> ok("interface: funil por cima manda para a rede", "6 0", nI(bu(), Items.gold_ingot) + " " + nI((IInventory) sw().getTileEntity(X - 1, Y + 2, Z), Items.gold_ingot)));
        c(20, () -> noServidor.add(() -> clica(X - 1, Y + 1, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("pc1-interface"); mc().thePlayer.closeScreen(); });
        s(() -> { long antes = n(bu(), Blocks.cobblestone) + n(it(), Blocks.cobblestone); sw().func_147480_a(X - 1, Y + 1, Z, true); long chao = chao(Item.getItemFromBlock(Blocks.cobblestone)); ok("interface: quebrar solta o que guardava", antes, n(bu(), Blocks.cobblestone) + chao); sw().setBlockToAir(X - 1, Y + 2, Z); varre(); });
        // pedidor
        s(() -> { sw().setBlock(X - 3, Y + 1, Z, PartsMod.blockRequester); TileEntityRequester r = (TileEntityRequester) sw().getTileEntity(X - 3, Y + 1, Z); r.setOwner(sp().getUniqueID()); r.setItem(0, io.github.miguelsilvaporto.sccport.storage.ItemKey.of(new ItemStack(Blocks.planks))); r.setAmount(0, 10); r.toggle(0); energia(); }); for (int k = 0; k < 5; k++) { c(100, () -> {}); s(() -> energia()); }
        s(() -> { long t = n(bu(), Blocks.planks), l = n(bu(), Blocks.log); diz("pedidor: tabuas " + t + " troncos " + l); ok("pedidor: manteve 10 tabuas", true, t >= 10 && t <= 16); ok("pedidor: nada sumiu", 120L, t + 4 * l); });
        c(20, () -> noServidor.add(() -> clica(X - 3, Y + 1, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("pc2-pedidor"); mc().thePlayer.closeScreen(); });
        // emissor
        s(() -> { sw().setBlock(X - 5, Y + 1, Z, PartsMod.blockRedstoneEmitter); TileEntityRedstoneEmitter e = (TileEntityRedstoneEmitter) sw().getTileEntity(X - 5, Y + 1, Z); e.setItem(io.github.miguelsilvaporto.sccport.storage.ItemKey.of(new ItemStack(Items.diamond))); e.setAmount(3); }); c(60, () -> {});
        s(() -> { TileEntityRedstoneEmitter e = (TileEntityRedstoneEmitter) sw().getTileEntity(X - 5, Y + 1, Z); boolean a = e.lit(); bu().setInventorySlotContents(10, new ItemStack(Items.diamond, 5)); diz("emissor com 0 diamantes: " + a); aceso = a; }); c(80, () -> {});
        s(() -> { boolean b = ((TileEntityRedstoneEmitter) sw().getTileEntity(X - 5, Y + 1, Z)).lit(); ok("emissor muda quando chegam 5 diamantes", true, b != aceso); }); c(20, () -> noServidor.add(() -> clica(X - 5, Y + 1, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("pc3-emissor"); mc().thePlayer.closeScreen(); });
        // coletor
        s(() -> { varre(); sw().setBlock(X - 7, Y + 1, Z, PartsMod.blockItemCollector); net.minecraft.entity.item.EntityItem q = new net.minecraft.entity.item.EntityItem(sw(), X - 6.5, Y + 2.2, Z + 1.5, new ItemStack(Items.emerald, 9)); q.delayBeforeCanPickup = 0; sw().spawnEntityInWorld(q); energia(); }); c(120, () -> {});
        s(() -> ok("coletor: guardou o que estava no chao", 9L, nI(bu(), Items.emerald))); c(20, () -> noServidor.add(() -> clica(X - 7, Y + 1, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("pc4-coletor"); mc().thePlayer.closeScreen(); });
        // construtor
        s(() -> { sw().setBlockToAir(X - 7, Y + 1, Z); varre(); pedra0 = n(bu(), Blocks.cobblestone); sw().setBlock(X - 8, Y, Z + 1, SccPort.cable, 1, 3); sw().setBlock(X - 8, Y, Z + 2, PartsMod.blockConstructor); TileEntityConstructor t = (TileEntityConstructor) sw().getTileEntity(X - 8, Y, Z + 2); t.setFilterEntry(0, "minecraft:cobblestone"); energia(); }); c(100, () -> {}); c(100, () -> {});
        s(() -> { TileEntityConstructor t = (TileEntityConstructor) sw().getTileEntity(X - 8, Y, Z + 2); int v = vizinhos(X - 8, Y, Z + 2, Blocks.cobblestone); diz("construtor: pos " + t.placed() + ", em volta " + v + ", na rede " + n(bu(), Blocks.cobblestone) + " de " + pedra0); ok("construtor: colocou bloco e gastou da rede", "true " + pedra0, (v > 0) + " " + (n(bu(), Blocks.cobblestone) + v)); foto2 = true; }); c(5, () -> foto("pc5-construtor"));
        // destruidor
        s(() -> { sw().setBlockToAir(X - 8, Y, Z + 2); for (int[] q : LADOS) if (sw().getBlock(X - 8 + q[0], Y + q[1], Z + 2 + q[2]) == Blocks.cobblestone) sw().setBlockToAir(X - 8 + q[0], Y + q[1], Z + 2 + q[2]); varre(); terra0 = n(bu(), Blocks.dirt); sw().setBlock(X - 8, Y, Z + 2, PartsMod.blockDestructor); for (int[] q : LADOS) if (sw().isAirBlock(X - 8 + q[0], Y + q[1], Z + 2 + q[2])) sw().setBlock(X - 8 + q[0], Y + q[1], Z + 2 + q[2], Blocks.dirt); terra1 = vizinhos(X - 8, Y, Z + 2, Blocks.dirt); energia(); }); c(100, () -> {}); c(100, () -> {});
        s(() -> { TileEntityDestructor t = (TileEntityDestructor) sw().getTileEntity(X - 8, Y, Z + 2); int v = vizinhos(X - 8, Y, Z + 2, Blocks.dirt); diz("destruidor: quebrou " + t.broken() + " estado " + t.status() + ", em volta " + terra1 + " -> " + v + ", na rede " + n(bu(), Blocks.dirt)); ok("destruidor: quebrou e guardou", "true " + terra1, (v < terra1) + " " + (v + n(bu(), Blocks.dirt) - terra0)); });
        // ferramentas
        s(() -> { sp().inventory.mainInventory[sp().inventory.currentItem] = new ItemStack(PartsMod.itemNetworkTool); sp().theItemInWorldManager.activateBlockOrUseItem(sp(), sw(), sp().getCurrentEquippedItem(), X - 2, Y, Z, 2, 0.5F, 0.5F, 0F); }); c(30, () -> {}); c(5, () -> { diz("janela da ferramenta " + tela()); foto("pc6-ferramenta"); if (mc().currentScreen != null) mc().thePlayer.closeScreen(); });
        s(() -> { varre(); sp().inventory.mainInventory[sp().inventory.currentItem] = new ItemStack(PartsMod.itemWrench); sp().setSneaking(true); ItemStack k = sp().getCurrentEquippedItem(); if (!k.getItem().onItemUseFirst(k, sp(), sw(), X - 3, Y + 1, Z, 2, 0.5F, 0.5F, 0F)) k.getItem().onItemUse(k, sp(), sw(), X - 3, Y + 1, Z, 2, 0.5F, 0.5F, 0F); sp().setSneaking(false); boolean saiu = sw().isAirBlock(X - 3, Y + 1, Z); long no = chao(Item.getItemFromBlock(PartsMod.blockRequester)); for (ItemStack q : sp().inventory.mainInventory) if (q != null && q.getItem() == Item.getItemFromBlock(PartsMod.blockRequester)) no += q.stackSize; ok("chave: agachado tira o bloco e devolve", "true 1", saiu + " " + no); });
    }
    static boolean aceso, foto2; static long pedra0, terra0; static int terra1; static final int[][] LADOS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
    static int vizinhos(int a, int b, int e, net.minecraft.block.Block w) { int t = 0; for (int[] q : LADOS) if (sw().getBlock(a + q[0], b + q[1], e + q[2]) == w) t++; return t; }
    static TileEntityInterface it() { return (TileEntityInterface) sw().getTileEntity(X - 1, Y + 1, Z); }
    static IInventory bu() { return (IInventory) sw().getTileEntity(X + 3, Y, Z); }
    static void clica(int a, int b, int e) { sw().getBlock(a, b, e).onBlockActivated(sw(), a, b, e, sp(), 2, 0.5F, 0.5F, 0.5F); }
    static String tela() { return mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getSimpleName(); }
    static void energia() { for (int i = 0; i < 20; i++) ((io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X + 1, Y + 1, Z)).receiveEnergy(4000, false); }
    static long nI(IInventory v, Item i) { long t = 0; for (int k = 0; k < v.getSizeInventory(); k++) if (v.getStackInSlot(k) != null && v.getStackInSlot(k).getItem() == i) t += v.getStackInSlot(k).stackSize; return t; }
    static long n(IInventory v, net.minecraft.block.Block b) { return nI(v, Item.getItemFromBlock(b)); }
    static int nf(IInventory v) { return v.getSizeInventory(); }
    static long chao(Item i) { long t = 0; for (Object o : sw().loadedEntityList) if (o instanceof net.minecraft.entity.item.EntityItem && !((net.minecraft.entity.item.EntityItem) o).isDead && ((net.minecraft.entity.item.EntityItem) o).getEntityItem().getItem() == i) t += ((net.minecraft.entity.item.EntityItem) o).getEntityItem().stackSize; return t; }
    static void varre() { for (Object o : new ArrayList<Object>(sw().loadedEntityList)) if (o instanceof net.minecraft.entity.item.EntityItem) ((net.minecraft.entity.Entity) o).setDead(); }

    static long n(net.minecraft.block.Block b) { long t = 0; for (Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e : rede().list().entrySet()) if (e.getKey().toStack(1).getItem() == Item.getItemFromBlock(b)) t += e.getValue(); return t; }
    static String resto() { return "troncos " + n(Blocks.log) + " baus " + n(Blocks.chest) + " tabuas " + n(Blocks.planks) + " pedra " + n(Blocks.cobblestone); }
    static String solto() { int a = 0, b = 0; for (ItemStack q : sp().inventory.mainInventory) if (q != null) a++; for (Object q : sw().loadedEntityList) if (q instanceof net.minecraft.entity.item.EntityItem) b++; return a + " " + b; }
    static OrderDialog dialogo() { try { Field f = GuiTerminal.class.getDeclaredField("orderDialog"); f.setAccessible(true); return (OrderDialog) f.get(mc().currentScreen); } catch (Exception e) { throw new RuntimeException(e); } }
    static OrderDialogModel m() { return dialogo().getModel(); }
    static void abre(Object o, long n) { try { Method q = GuiTerminal.class.getDeclaredMethod("openOrderDialog", io.github.miguelsilvaporto.sccport.storage.ItemKey.class, long.class); q.setAccessible(true); q.invoke(mc().currentScreen, io.github.miguelsilvaporto.sccport.storage.ItemKey.of(o instanceof Item ? new ItemStack((Item) o) : new ItemStack((net.minecraft.block.Block) o)), n); } catch (Exception e) { throw new RuntimeException(e); } }
    static void aperta(String id) { for (OrderDialogModel.Button b : m().getButtons()) if (b.getId().equals(id)) { try { mouse(b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2, 0); } catch (Exception e) { throw new RuntimeException(e); } return; } throw new RuntimeException("sem botao " + id); }

}
