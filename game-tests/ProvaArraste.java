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
import net.minecraft.inventory.Slot;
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
import io.github.miguelsilvaporto.sccport.block.*;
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
        if (++vida > 20 * 330) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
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
        s(() -> { EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 4; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000);
            for (int a = -4; a <= 1; a++) sw().setBlock(X + a, Y, Z, SccPort.cable, 1, 3); sw().setBlock(X + 2, Y, Z, SccPort.storageConnector, 5, 3); bau(X + 3, Y, Z); sw().setBlock(X, Y + 1, Z, TerminalMod.craftingTerminal, 2, 3); sw().setBlock(X - 5, Y, Z, SccPort.calculatorController);
            net.minecraft.block.Block[] k = { Blocks.log, Blocks.cobblestone, Blocks.dirt, Blocks.planks, Blocks.wool, Blocks.sand }; for (int a = 0; a < 6; a++) b().setInventorySlotContents(a, new ItemStack(k[a], 20)); p.playerNetServerHandler.setPlayerLocation(X - 0.5, Y, Z - 3.2, 0F, 10F); energia(); });
        c(20, () -> {}); s(() -> { energia(); sw().getBlock(X, Y + 1, Z).onBlockActivated(sw(), X, Y + 1, Z, sp(), 2, 0.5F, 0.5F, 0.5F); }); c(60, () -> foto("ar1-antes"));
        c(5, () -> { GuiContainer g = (GuiContainer) mc().currentScreen; int l = campo(g, "guiLeft"), t = campo(g, "guiTop"), gx = l + TerminalLayout.GRID_X + 9, gy = t + (Integer) chama(g, "listY") + 9; arrasta(g, gx, gy, gx + 5 * 18, gy); });
        c(40, () -> {}); s(() -> { ok("arrastar da rede: os 6 tipos vieram com um gesto", "6 120", tipos(sp().inventory.mainInventory)); ok("arrastar da rede: bau vazio", 0, cheios()); }); c(5, () -> foto("ar2-puxou"));
        c(5, () -> { GuiContainer g = (GuiContainer) mc().currentScreen; int l = campo(g, "guiLeft"), t = campo(g, "guiTop"); int[][] linhas = new int[4][]; for (Object o : g.inventorySlots.inventorySlots) { Slot q = (Slot) o; if (q.inventory instanceof net.minecraft.entity.player.InventoryPlayer || q.getSlotIndex() < 36) { int n = q.getSlotIndex(); if (n < 36 && n % 9 == 0) linhas[n / 9] = new int[] { l + q.xDisplayPosition + 8, t + q.yDisplayPosition + 8 }; } } for (int[] q : linhas) if (q != null) arrasta(g, q[0], q[1], q[0] + 8 * 18, q[1]); });
        c(40, () -> {}); s(() -> { ok("arrastar do inventario: ficou vazio", "0 0", tipos(sp().inventory.mainInventory)); ok("arrastar do inventario: tudo na rede", 6, cheios()); }); c(5, () -> foto("ar3-devolveu"));
        c(5, () -> { mc().thePlayer.inventory.setItemStack(new ItemStack(Blocks.log, 16)); nossa = luz(mc().currentScreen, "ar4-mouse-terminal"); mc().thePlayer.inventory.setItemStack(null); mc().thePlayer.closeScreen(); });
        c(20, () -> mc().displayGuiScreen(new net.minecraft.client.gui.inventory.GuiContainerCreative(mc().thePlayer))); c(10, () -> { mc().thePlayer.inventory.setItemStack(new ItemStack(Blocks.log, 16)); double n = luz(mc().currentScreen, "ar5-mouse-normal"); mc().thePlayer.inventory.setItemStack(null); diz("claridade do item no mouse: terminal " + nossa + ", inventario normal " + n); ok("item no mouse tem a claridade normal", true, n > 5 && Math.abs(nossa / n - 1) < 0.08); mc().thePlayer.closeScreen(); });
    }
    static double nossa;
    static int cheios() { int n = 0; for (int i = 0; i < b().getSizeInventory(); i++) if (b().getStackInSlot(i) != null) n++; return n; }
    static String tipos(ItemStack[] v) { Set<Item> k = new HashSet<Item>(); int n = 0; for (ItemStack q : v) if (q != null) { k.add(q.getItem()); n += q.stackSize; } return k.size() + " " + n; }
    static int campo(Object o, String n) { for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) try { Field f = k.getDeclaredField(n); f.setAccessible(true); return f.getInt(o); } catch (NoSuchFieldException e) { } catch (Exception e) { throw new RuntimeException(e); } throw new RuntimeException(n); }
    static Object chama(Object o, String n, Object... a) { for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) for (Method m : k.getDeclaredMethods()) if (m.getName().equals(n) && m.getParameterTypes().length == a.length) try { m.setAccessible(true); return m.invoke(o, a); } catch (Exception e) { throw new RuntimeException(e); } throw new RuntimeException(n); }
    static void shift(boolean v) { try { Field f = org.lwjgl.input.Keyboard.class.getDeclaredField("keyDownBuffer"); f.setAccessible(true); ((java.nio.ByteBuffer) f.get(null)).put(org.lwjgl.input.Keyboard.KEY_LSHIFT, (byte) (v ? 1 : 0)); } catch (Exception e) { throw new RuntimeException(e); } }
    static void arrasta(GuiContainer g, int x, int y, int x2, int y2) { shift(true); try { if (!net.minecraft.client.gui.GuiScreen.isShiftKeyDown()) diz("ERRADO shift nao segurou"); chama(g, "mouseClicked", x, y, 0); chama(g, "mouseClickMove", x2, y2, 0, 50L); chama(g, "mouseMovedOrUp", x2, y2, 0); } finally { shift(false); } }
    static double luz(net.minecraft.client.gui.GuiScreen g, String n) { int x = 40, y = 40; mc().getFramebuffer().bindFramebuffer(true); mc().entityRenderer.setupOverlayRendering(); g.drawScreen(x, y, 1F); double f = mc().displayWidth / (double) g.width; int q = (int) (6 * f); java.nio.ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(q * q * 4); org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1); org.lwjgl.opengl.GL11.glReadPixels((int) ((x - 3) * f), (int) (mc().displayHeight - (y + 3) * f), q, q, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, b); double t = 0; for (int i = 0; i < q * q; i++) t += (b.get(i * 4) & 255) + (b.get(i * 4 + 1) & 255) + (b.get(i * 4 + 2) & 255); foto(n); mc().getFramebuffer().unbindFramebuffer(); return t / (q * q * 3); }

    static long inicio, acabou;
    static ContainerCraftingTerminal ct() { return (ContainerCraftingTerminal) sp().openContainer; }
    static void fora(List<ItemStack> l) { for (ItemStack k : l) diz("sobrou fora " + k); }
    static String nome(ItemStack k) { return k == null ? "nada" : String.valueOf(Item.itemRegistry.getNameForObject(k.getItem())).replace("minecraft:", ""); }
    static String tela() { return mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getSimpleName(); }
    static void mao(ItemStack k) { sp().inventory.mainInventory[sp().inventory.currentItem] = k; sp().inventoryContainer.detectAndSendChanges(); }
    static void clica(int x, float h) { sw().getBlock(x, Y, Z).onBlockActivated(sw(), x, Y, Z, sp(), 2, 0.5F, h, 0.02F); }
    static void energia() { Object o = sw().getTileEntity(X - 5, Y, Z); if (o instanceof io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) for (int i = 0; i < 20; i++) ((io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) o).receiveEnergy(4000, false); }
    static long conta(Item i) { long n = 0; for (Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e : io.github.miguelsilvaporto.sccport.storage.NetworkCache.view(sw(), X, Y, Z).list().entrySet()) if (e.getKey().getItem() == i) n += e.getValue(); return n; }
    static long total(Item i) { long n = q(b(), i); for (ItemStack k : sp().inventory.mainInventory) if (k != null && k.getItem() == i) n += k.stackSize; ItemStack k = sp().inventory.getItemStack(); if (k != null && k.getItem() == i) n += k.stackSize; if (sp().openContainer instanceof ContainerCraftingTerminal) for (int a = 0; a < 9; a++) { k = ct().gridState().stack(a); if (k != null && k.getItem() == i) n += k.stackSize; } return n; }

    static IInventory a() { return (IInventory) sw().getTileEntity(X + 1, Y, Z + 1); }
    static IInventory b() { return (IInventory) sw().getTileEntity(X + 3, Y, Z); }
    static TileEntityTransferCalculator tc() { return (TileEntityTransferCalculator) sw().getTileEntity(X - 1, Y, Z + 1); }
    static io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController te() { return (io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X, Y + 1, Z + 1); }
    static long n(IInventory i) { long t = 0; for (int k = 0; k < i.getSizeInventory(); k++) if (i.getStackInSlot(k) != null) t += i.getStackInSlot(k).stackSize; return t; }
    static long q(IInventory i, Item w) { long t = 0; for (int k = 0; k < i.getSizeInventory(); k++) if (i.getStackInSlot(k) != null && i.getStackInSlot(k).getItem() == w) t += i.getStackInSlot(k).stackSize; return t; }

}
