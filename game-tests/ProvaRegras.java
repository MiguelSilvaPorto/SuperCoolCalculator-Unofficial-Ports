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
            Method m = null; for (Class<?> k = mc().currentScreen.getClass(); m == null; k = k.getSuperclass()) try { m = k.getDeclaredMethod("mouseClicked", int.class, int.class, int.class); } catch (NoSuchMethodException e) { } m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
            m = null; for (Class<?> k = mc().currentScreen.getClass(); m == null; k = k.getSuperclass()) try { m = k.getDeclaredMethod("mouseMovedOrUp", int.class, int.class, int.class); } catch (NoSuchMethodException e) { } m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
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
        s(() -> { EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 3; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000); net.minecraft.server.MinecraftServer.getServer().func_147139_a(net.minecraft.world.EnumDifficulty.PEACEFUL);
            sw().setBlock(X, Y, Z, SccPort.storageTerminal, 2, 3); sw().setBlock(X, Y, Z + 1, SccPort.cable, 1, 3); sw().setBlock(X + 1, Y, Z + 1, SccPort.storageConnector, 5, 3); bau(X + 2, Y, Z + 1); sw().setBlock(X, Y + 1, Z + 1, SccPort.calculatorController);
            sw().setBlock(X - 2, Y, Z + 1, Blocks.furnace, 2, 3); sw().setBlock(X - 1, Y, Z + 1, SccPort.processingCalculator, io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator.metadata(4, false), 3);
            bu().setInventorySlotContents(0, new ItemStack(Blocks.sand, 20)); forno().setInventorySlotContents(1, new ItemStack(Items.coal, 8)); energia();
            p.playerNetServerHandler.setPlayerLocation(X - 0.5, Y, Z - 1.8, 0F, 15F); }); c(30, () -> {});
        s(() -> { diz("maquina na frente: " + pc().targetMachineType()); ok("a calculadora ve a fornalha", true, pc().machineInFront() != null); }); c(5, () -> foto("ma1-blocos"));
        s(() -> { bu().setInventorySlotContents(0, new ItemStack(Blocks.sand, 10)); energia(); });
        c(40, () -> abreControlador()); c(30, () -> clicaAba(3)); c(30, () -> foto("rg-0"));
        c(10, () -> { diz("regra 1: quando chegar Areia, fazer Vidro. Ja ha 10 areias guardadas"); regra("minecraft:sand", new ItemStack(Blocks.glass), 0, 0); }); espera(12);
        s(() -> { diz("com a regra nova: areia " + tem(Blocks.sand) + " vidro " + tem(Blocks.glass)); ok("a areia que ja estava nao e gasta", "10 0", tem(Blocks.sand) + " " + tem(Blocks.glass)); }); c(5, () -> foto("rg-1"));
        s(() -> { diz("chegam 4 areias"); poeNoBau(new ItemStack(Blocks.sand, 4)); }); espera(75);
        s(() -> { diz("depois: areia " + tem(Blocks.sand) + " vidro " + tem(Blocks.glass)); ok("as 4 areias viraram vidro", "10 4", tem(Blocks.sand) + " " + tem(Blocks.glass)); }); c(5, () -> foto("rg-2"));
        c(10, () -> { diz("regra 2: Pedregulho acima de 5 vira Pedra"); regra("minecraft:cobblestone", new ItemStack(Blocks.stone), 1, 5); }); espera(5);
        s(() -> { diz("chegam 8 pedregulhos"); poeNoBau(new ItemStack(Blocks.cobblestone, 8)); }); espera(70);
        s(() -> { diz("depois: pedregulho " + tem(Blocks.cobblestone) + " pedra " + tem(Blocks.stone)); ok("so o que passa de 5 vira pedra", "5 3", tem(Blocks.cobblestone) + " " + tem(Blocks.stone)); ok("areia e vidro ficaram iguais", "10 4", tem(Blocks.sand) + " " + tem(Blocks.glass)); }); c(5, () -> foto("rg-3"));
        s(() -> { diz("grava o controlador e le de novo"); net.minecraft.nbt.NBTTagCompound n = new net.minecraft.nbt.NBTTagCompound(); net.minecraft.tileentity.TileEntity t = sw().getTileEntity(X, Y + 1, Z + 1); t.writeToNBT(n); t.readFromNBT(n); }); espera(10);
        s(() -> { ok("depois de carregar nada roda sozinho", "10 4 5 3", tem(Blocks.sand) + " " + tem(Blocks.glass) + " " + tem(Blocks.cobblestone) + " " + tem(Blocks.stone)); poeNoBau(new ItemStack(Blocks.sand, 1)); diz("chega mais 1 areia"); }); espera(25);
        s(() -> { ok("a regra continua valendo depois de carregar", "10 5", tem(Blocks.sand) + " " + tem(Blocks.glass)); }); c(5, () -> foto("rg-4"));
        c(20, () -> mc().displayGuiScreen(null));
    }
    static void espera(int segundos) { for (int k = 0; k < segundos; k++) { c(20, () -> { if (g() == null) abreControlador(); }); if (k % 5 == 0) s(() -> { energia(); }); } }
    static void abreControlador() { mc().playerController.onPlayerRightClick(mc().thePlayer, mc().theWorld, null, X, Y + 1, Z + 1, 2, net.minecraft.util.Vec3.createVectorHelper(X + 0.5, Y + 1.5, Z + 1)); }
    static void regra(String entrada, ItemStack saida, int modo, long limite) { io.github.miguelsilvaporto.sccport.controller.ControllerNetwork.sendAction(X, Y + 1, Z + 1, "rule:+" + io.github.miguelsilvaporto.sccport.controller.StandingOrders.inputEntry(entrada) + "\t" + io.github.miguelsilvaporto.sccport.controller.StandingOrders.outputEntry(saida) + "\t" + modo + "\t" + limite + "\t2"); }
    static int tem(net.minecraft.block.Block b) { int n = 0; for (int k = 0; k < 27; k++) { ItemStack q = bu().getStackInSlot(k); if (q != null && q.getItem() == Item.getItemFromBlock(b)) n += q.stackSize; } return n; }
    static void poeNoBau(ItemStack q) { for (int k = 26; k >= 0; k--) if (bu().getStackInSlot(k) == null) { bu().setInventorySlotContents(k, q); bu().markDirty(); return; } }
    static net.minecraft.client.gui.GuiScreen g() { return mc().currentScreen; }
    static int campoInt(String n) { try { Field f = g().getClass().getDeclaredField(n); f.setAccessible(true); return f.getInt(g()); } catch (Exception e) { throw new RuntimeException(e); } }
    static void lado(int i) { try { Method a = g().getClass().getDeclaredMethod("railX"), b = g().getClass().getDeclaredMethod("railButtonY", int.class); a.setAccessible(true); b.setAccessible(true); mouse((Integer) a.invoke(g()) + 9, (Integer) b.invoke(g(), i) + 7, 0); } catch (Exception e) { throw new RuntimeException(e); } }
    static void esc() { try { Method m = g().getClass().getDeclaredMethod("keyTyped", char.class, int.class); m.setAccessible(true); m.invoke(g(), (char) 27, 1); } catch (Exception e) { throw new RuntimeException(e); } }
    static int abaAgora() { return campoInt("tab"); }
    static void clicaAba(int i) { int w = (campoInt("W") - 16 - 4) / 5; try { mouse(campoInt("left") + 8 + i * (w + 1) + w / 2, campoInt("top") + 82, 0); } catch (Exception e) { throw new RuntimeException(e); } }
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
