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
        try { vigia(); } catch (Throwable t) { }
        Runnable r;
        while ((r = noServidor.poll()) != null) try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO excecao no servidor " + t); t.printStackTrace(); }
    }

    @SubscribeEvent
    public void cliente(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (++vida > 20 * 400) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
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

    static io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal ct() { return (io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal) sw().getTileEntity(X, Y, Z); }
    static final List<int[]> longe = new ArrayList<int[]>();
    static IInventory umBau(int k) { int[] q = longe.get(k); return (IInventory) sw().getTileEntity(q[0], Y, q[1]); }
    static int noBau(net.minecraft.block.Block b) { int n = 0; for (int i = 0; i < longe.size(); i++) { IInventory v = umBau(i); for (int k = 0; k < 27; k++) { ItemStack q = v.getStackInSlot(k); if (q != null && q.getItem() == Item.getItemFromBlock(b)) n += q.stackSize; } } return n; }
    static int variados() { int n = 0; for (int i = 0; i < longe.size(); i++) { IInventory v = umBau(i); for (int k = 0; k < 20; k++) { ItemStack q = v.getStackInSlot(k); if (q != null && q.getItem() == Items.paper) n += q.stackSize; } } return n; }
    static void troca(net.minecraft.block.Block b, int cada) { for (int i = 0; i < longe.size(); i++) { IInventory v = umBau(i); for (int k = 20; k < 27; k++) v.setInventorySlotContents(k, k == 20 && cada > 0 ? new ItemStack(b, cada) : null); v.markDirty(); } }
    static void constroi() {
        for (int z = Z + 2; z <= Z + 22; z++) sw().setBlock(X, Y, z, SccPort.cable, 1, 3);
        for (int f = 0; f < 4; f++) { int cz = Z + 4 + f * 6; for (int a = 1; a <= 32; a++) { sw().setBlock(X + a, Y, cz, SccPort.cable, 1, 3); if (a % 2 == 0) for (int l = -1; l <= 1; l += 2) { sw().setBlock(X + a, Y, cz + l, SccPort.storageConnector, l > 0 ? 3 : 2, 3); bau(X + a, Y, cz + 2 * l); longe.add(new int[] { X + a, cz + 2 * l }); } } }
        int kind = 0; for (int i = 0; i < longe.size(); i++) for (int k = 0; k < 20; k++) { ItemStack q = new ItemStack(Items.paper, 5); q.setStackDisplayName("Ficha " + ++kind); umBau(i).setInventorySlotContents(k, q); }
    }
    static int comigo(net.minecraft.entity.player.EntityPlayer p, net.minecraft.block.Block b) { int n = 0; for (ItemStack q : p.inventory.mainInventory) if (q != null && q.getItem() == Item.getItemFromBlock(b)) n += q.stackSize; return n; }
    static int naGrade(net.minecraft.block.Block b) { int n = 0; for (ItemStack q : ct().gridState().snapshotGrid()) if (q != null && q.getItem() == Item.getItemFromBlock(b)) n += q.stackSize; return n; }
    static int noChao() { int n = 0; for (Object q : sw().loadedEntityList) if (q instanceof net.minecraft.entity.item.EntityItem) n++; return n; }
    static void poe(Object g, int k, ItemStack q) { try { Method m = null; for (Method c : g.getClass().getMethods()) if (c.getName().equals("setStackAndPattern")) m = c; if (m == null) m = g.getClass().getMethod("setStack", int.class, ItemStack.class); m.invoke(g, k, q); } catch (Exception e) { throw new RuntimeException(e); } }
    static long ultimoTique; static long pior, soma; static int tiques; static boolean medindo; static net.minecraft.block.Block alvo; static int quer;
    public static class Relogio { long a; @SubscribeEvent public void t(TickEvent.ServerTickEvent e) { if (e.phase == TickEvent.Phase.START) { a = System.nanoTime(); return; } if (!medindo) return; long d = System.nanoTime() - a; pior = Math.max(pior, d); soma += d; tiques++; if (comigo(sp(), alvo) >= quer || tiques > 400) { medindo = false; diz("servidor: " + comigo(sp(), alvo) + " " + alvo.getLocalizedName() + " em " + tiques + " tiques, trabalho " + soma / 1000000 + " ms, pior tique " + pior / 1000000 + " ms"); } } }
    static void mede(net.minecraft.block.Block b, int q) { alvo = b; quer = q; pior = soma = 0; tiques = 0; medindo = true; }
    static long inicio; static boolean contando;
    static void shift() { io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork.sendAction(X, Y, Z, io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage.ACTION_RESULT, -1, 0, true); }
    static void grade(final ItemStack q, final int... onde) { s(() -> { io.github.miguelsilvaporto.sccport.terminal.CraftingGridState g = ct().gridState(); for (int k = 0; k < 9; k++) g.setStack(k, null); try { g.getClass().getMethod("clearPatterns").invoke(g); } catch (Exception semModelo) { } for (int k : onde) poe(g, k, q.copy()); ct().markGridChanged(); try { sp().openContainer.getClass().getMethod("requestGridSync").invoke(sp().openContainer); } catch (Exception versaoAntiga) { try { sp().openContainer.getClass().getMethod("sendGridSync", boolean.class).invoke(sp().openContainer, true); } catch (Exception e) { diz("grade sem aviso " + e); } } }); c(20, () -> {}); }
    static String ultimo = "";
    static void onde(String n) { int i = 0, t = -1, b = -1, tr = -1; long q = 0; for (TerminalEntry e : vista()) { ItemStack k = e.getKey().toStack(1); if (k.getItem() == Item.getItemFromBlock(Blocks.planks) && k.getItemDamage() == 0) { t = i; q = e.getCount(); } if (k.getItem() == Item.getItemFromBlock(Blocks.chest)) b = i; if (k.getItem() == Item.getItemFromBlock(Blocks.log)) tr = i; i++; } String v = n + ": linhas " + i + ", tronco na linha " + tr + ", tabua na linha " + t + " com " + q + ", bau na linha " + b; if (!v.equals(ultimo)) diz((inicio == 0 ? 0 : System.nanoTime() - inicio) / 1000000 + " ms " + v); ultimo = v; }
    static void montar() {
        FMLCommonHandler.instance().bus().register(new Relogio());
        s(() -> { EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 3; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); sw().getGameRules().setOrCreateGameRule("doDaylightCycle", "false"); MinecraftServer.getServer().func_147139_a(net.minecraft.world.EnumDifficulty.PEACEFUL); for (Object q : new ArrayList<Object>(sw().loadedEntityList)) if (q instanceof net.minecraft.entity.EntityLiving) ((net.minecraft.entity.Entity) q).setDead(); p.setGameType(WorldSettings.GameType.SURVIVAL);
            sw().setBlock(X, Y, Z, io.github.miguelsilvaporto.sccport.terminal.TerminalMod.craftingTerminal, 2, 3); sw().setBlock(X, Y, Z + 1, SccPort.cable, 1, 3);  sw().setBlock(X, Y + 1, Z + 1, SccPort.calculatorController);
            constroi(); troca(Blocks.log, 10); energia(); diz("baus ligados " + longe.size() + ", troncos " + noBau(Blocks.log) + ", tipos diferentes 2560"); p.playerNetServerHandler.setPlayerLocation(X - 0.5, Y, Z - 1.8, 0F, 15F); p.inventoryContainer.detectAndSendChanges(); }); c(60, () -> { mc().gameSettings.renderDistanceChunks = 8; mc().thePlayer.capabilities.isFlying = false; }); c(20, () -> foto("sh-0")); s(() -> { sp().playerNetServerHandler.setPlayerLocation(X + 16.5, Y + 14, Z - 6, 0F, 45F); sw().setBlock(X + 16, Y + 13, Z - 6, Blocks.glass); }); c(80, () -> foto("sh-alto")); s(() -> { sw().setBlockToAir(X + 16, Y + 13, Z - 6); sp().fallDistance = 0; sp().playerNetServerHandler.setPlayerLocation(X - 0.5, Y, Z - 1.8, 0F, 15F); energia(); }); c(100, () -> {});
        c(20, () -> noServidor.add(() -> io.github.miguelsilvaporto.sccport.terminal.TerminalMod.craftingTerminal.onBlockActivated(sw(), X, Y, Z, sp(), 2, 0, 0, 0))); c(80, () -> { ok("terminal de fabricacao abre", "GuiCraftingTerminal", mc().currentScreen == null ? "nada" : mc().currentScreen.getClass().getSimpleName()); });
        for (int k = 0; k < 20; k++) c(10, () -> onde("so troncos"));
        c(5, () -> foto("li-1")); s(() -> { troca(Blocks.planks, 14); energia(); }); c(1, () -> { inicio = System.nanoTime(); diz("o robo TROCOU os itens dos baus: tirou 1280 troncos, pos 1792 tabuas"); });
        for (int k = 0; k < 30; k++) c(5, () -> onde("tabuas chegando")); c(5, () -> foto("li-2"));
        s(() -> { troca(Blocks.log, 10); energia(); }); c(60, () -> {});
        grade(new ItemStack(Blocks.log, 1), 4); c(10, () -> foto("sh-1"));
        s(() -> { diz("no bau " + noBau(Blocks.log) + " troncos. Um clique com Shift em Tabuas"); }); c(1, () -> { inicio = System.nanoTime(); contando = true; mede(Blocks.planks, 2304); shift(); }); for (int k = 0; k < 40; k++) c(1, () -> { if (contando && comigo(mc().thePlayer, Blocks.planks) >= 36 * 64) { contando = false; diz("2304 tabuas na minha tela " + (System.nanoTime() - inicio) / 1000000 + " milesimos depois do clique"); } });
        for (int k = 0; k < 160; k++) c(1, () -> { if (contando && comigo(mc().thePlayer, Blocks.planks) >= 36 * 64) { contando = false; diz("2304 tabuas na minha tela " + (System.nanoTime() - inicio) / 1000000 + " milesimos depois do clique"); } }); c(5, () -> { diz("na minha bolsa: " + comigo(mc().thePlayer, Blocks.planks) + " tabuas"); ok("a bolsa inteira encheu de tabuas", 36 * 64, comigo(mc().thePlayer, Blocks.planks)); foto("sh-2"); });
        s(() -> { ok("servidor e janela iguais", comigo(sp(), Blocks.planks), 36 * 64); ok("troncos gastos exatamente", 1281, noBau(Blocks.log) + naGrade(Blocks.log) + (comigo(sp(), Blocks.planks) + noBau(Blocks.planks)) / 4); ok("nada caiu no chao", 0, noChao()); });
        s(() -> { for (int i = 0; i < 36; i++) sp().inventory.mainInventory[i] = null; troca(Blocks.planks, 14); energia(); sp().inventoryContainer.detectAndSendChanges(); }); c(30, () -> diz("o robo TROCOU os itens: agora 1792 tabuas em 128 baus; vai fazer Baus, 8 tabuas cada"));
        grade(new ItemStack(Blocks.planks, 1), 0, 1, 2, 3, 5, 6, 7, 8); c(10, () -> { mede(Blocks.chest, 224); shift(); });
        for (int k = 0; k < 6; k++) c(20, () -> {}); c(60, () -> { diz("na minha bolsa: " + comigo(mc().thePlayer, Blocks.chest) + " baus"); foto("sh-3"); }); s(() -> { int b = comigo(sp(), Blocks.chest); diz("baus " + b + ", tabuas que sobraram " + (noBau(Blocks.planks) + naGrade(Blocks.planks))); ok("todas as tabuas viraram baus ou estao guardadas", 1800, b * 8 + noBau(Blocks.planks) + naGrade(Blocks.planks) + comigo(sp(), Blocks.planks)); ok("fez pelo menos 210 baus", true, b >= 210); ok("nada caiu no chao", 0, noChao()); });
        s(() -> { for (int i = 0; i < 36; i++) sp().inventory.mainInventory[i] = i < 35 ? new ItemStack(Blocks.dirt, 64) : new ItemStack(Blocks.planks, 62); troca(Blocks.log, 3); energia(); sp().inventoryContainer.detectAndSendChanges(); }); c(30, () -> diz("bolsa quase cheia: so cabem mais 2 tabuas, cada tronco da 4"));
        grade(new ItemStack(Blocks.log, 1), 4); c(10, () -> shift()); c(40, () -> foto("sh-4"));
        s(() -> { int t = comigo(sp(), Blocks.planks) - 62 + noBau(Blocks.planks), l = noBau(Blocks.log) + naGrade(Blocks.log); int chao = 0; for (Object q : sw().loadedEntityList) if (q instanceof net.minecraft.entity.item.EntityItem && ((net.minecraft.entity.item.EntityItem) q).getEntityItem().getItem() == Item.getItemFromBlock(Blocks.planks)) chao += ((net.minecraft.entity.item.EntityItem) q).getEntityItem().stackSize; diz("tabuas novas " + t + ", no chao " + chao + ", troncos " + l); ok("com a bolsa cheia nada some", 385, l + (t + chao) / 4); ok("as 12800 fichas dos baus continuam la", 12800, variados()); ok("terra intacta", 35 * 64, comigo(sp(), Blocks.dirt)); });
        c(20, () -> {});
    }
    static void lista(String n, boolean vidro, boolean painel) { c(5, () -> { boolean v = false, p = false; StringBuilder b = new StringBuilder(); for (TerminalEntry e : vista()) { Item i = e.getKey().toStack(1).getItem(); if (i == Item.getItemFromBlock(Blocks.glass)) v = true; if (i == Item.getItemFromBlock(Blocks.glass_pane)) p = true; b.append(e.getKey().toStack(1).getDisplayName()).append(' ').append(e.getCount()).append(", "); } diz("lista " + n + ": " + b); ok("vidro na lista, " + n, vidro, v); ok("painel na lista, " + n, painel, p); foto("li-" + n.replace(' ', '-')); }); }
    static void poe() { sw().setBlock(X - 1, Y, Z + 1, SccPort.processingCalculator, io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator.metadata(4, false), 3); energia(); }
    static long[] guarda(io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob j) { long[] t = new long[2]; for (Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e : j.stock().list().entrySet()) conta1(t, e); return t; }
    static void conta1(long[] t, Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e) { Item i = e.getKey().toStack(1).getItem(); if (i == Item.getItemFromBlock(Blocks.sand)) t[0] += e.getValue(); if (i == Item.getItemFromBlock(Blocks.glass)) t[1] += e.getValue(); }
    static void tudo(String n) { long[] q = totais(), g = new long[2]; for (io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob j : io.github.miguelsilvaporto.sccport.processing.ProcessingOrders.jobs(sw())) { long[] a = guarda(j); g[0] += a[0]; g[1] += a[1]; } diz(n + ": fora areia " + q[0] + " vidro " + q[1] + ", no pedido areia " + g[0] + " vidro " + g[1] + ", trabalhos " + io.github.miguelsilvaporto.sccport.processing.ProcessingOrders.jobs(sw()).size()); ok("nada se perde, " + n, 20L, q[0] + q[1] + g[0] + g[1]); }
    static io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator pc() { return (io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator) sw().getTileEntity(X - 1, Y, Z + 1); }
    static String visto = "";
    static void vigia() { for (io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob j : io.github.miguelsilvaporto.sccport.processing.ProcessingOrders.jobs(sw())) { String q = j.state() + " passo " + j.stepIndex() + " [" + j.message() + "] motor " + j.engine().status() + " [" + j.engine().message() + "] problema " + j.engine().problemItem() + " feitas " + j.engine().runsDone() + "/" + j.engine().runsPlanned() + " entregue " + j.delivered(); if (!q.equals(visto)) { visto = q; diz("vigia " + sw().getTotalWorldTime() + " " + q); } } }
    static IInventory bu() { return (IInventory) sw().getTileEntity(X + 2, Y, Z + 1); }
    static IInventory forno() { return (IInventory) sw().getTileEntity(X - 2, Y, Z + 1); }
    static void energia() { for (int i = 0; i < 20; i++) ((io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X, Y + 1, Z + 1)).receiveEnergy(4000, false); }
    static void soma(long[] t, ItemStack k) { if (k == null) return; if (k.getItem() == Item.getItemFromBlock(Blocks.sand)) t[0] += k.stackSize; if (k.getItem() == Item.getItemFromBlock(Blocks.glass)) t[1] += k.stackSize; }
    static long[] totais() { long[] t = new long[2]; for (int k = 0; k < 27; k++) soma(t, bu().getStackInSlot(k)); for (int k = 0; k < 3; k++) soma(t, forno().getStackInSlot(k)); for (ItemStack k : sp().inventory.mainInventory) soma(t, k); for (Object o : sw().loadedEntityList) if (o instanceof net.minecraft.entity.item.EntityItem && !((net.minecraft.entity.item.EntityItem) o).isDead) soma(t, ((net.minecraft.entity.item.EntityItem) o).getEntityItem()); return t; }
    static String conta() { long[] t = new long[2]; for (int k = 0; k < 27; k++) soma(t, bu().getStackInSlot(k)); return "vidro " + t[1] + " areia " + t[0]; }

    static long n(net.minecraft.block.Block b) { long t = 0; for (Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e : rede().list().entrySet()) if (e.getKey().toStack(1).getItem() == Item.getItemFromBlock(b)) t += e.getValue(); return t; }
    static String resto() { return "troncos " + n(Blocks.log) + " baus " + n(Blocks.chest) + " tabuas " + n(Blocks.planks) + " pedra " + n(Blocks.cobblestone); }
    static String solto() { int a = 0, b = 0; for (ItemStack q : sp().inventory.mainInventory) if (q != null) a++; for (Object q : sw().loadedEntityList) if (q instanceof net.minecraft.entity.item.EntityItem) b++; return a + " " + b; }
    static OrderDialog dialogo() { try { Field f = GuiTerminal.class.getDeclaredField("orderDialog"); f.setAccessible(true); return (OrderDialog) f.get(mc().currentScreen); } catch (Exception e) { throw new RuntimeException(e); } }
    static OrderDialogModel m() { return dialogo().getModel(); }
    static void abre(Object o, long n) { try { Method q = GuiTerminal.class.getDeclaredMethod("openOrderDialog", io.github.miguelsilvaporto.sccport.storage.ItemKey.class, long.class); q.setAccessible(true); q.invoke(mc().currentScreen, io.github.miguelsilvaporto.sccport.storage.ItemKey.of(o instanceof Item ? new ItemStack((Item) o) : new ItemStack((net.minecraft.block.Block) o)), n); } catch (Exception e) { throw new RuntimeException(e); } }
    static void aperta(String id) { for (OrderDialogModel.Button b : m().getButtons()) if (b.getId().equals(id)) { try { mouse(b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2, 0); } catch (Exception e) { throw new RuntimeException(e); } return; } throw new RuntimeException("sem botao " + id); }

}
