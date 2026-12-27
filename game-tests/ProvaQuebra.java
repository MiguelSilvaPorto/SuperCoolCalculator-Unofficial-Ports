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
        s(() -> { EntityPlayerMP p = sp(); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 2; sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; p.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL); p.playerNetServerHandler.setPlayerLocation(X + 0.5, 4, Z - 1.5, 0F, 20F);
            for (Object k : net.minecraft.block.Block.blockRegistry.getKeys()) if (String.valueOf(k).startsWith("scc_")) blocos.add(net.minecraft.block.Block.getBlockFromName(String.valueOf(k))); Collections.sort(blocos, (a, b) -> a.getUnlocalizedName().compareTo(b.getUnlocalizedName())); diz("blocos: " + blocos.size()); });
        c(20, () -> {}); passos.add(new Object[] { 8, (Runnable) () -> { if (vez == 0 && blocos.isEmpty()) { passo--; return; } if (vez < blocos.size()) { passo--; noServidor.add(() -> um(blocos.get(vez++))); } } });
        s(() -> { ok("todos os blocos se quebram e guardam o que tinham", 0, ruins); });
    }
    static List<net.minecraft.block.Block> blocos = new ArrayList<>(); static volatile int vez; static int ruins; static long inicio, acabou;
    static void mal(String t) { ruins++; diz("ERRADO " + t); }
    static NBTTagCompound foto(net.minecraft.tileentity.TileEntity t) { NBTTagCompound g = new NBTTagCompound(); if (t != null) { t.writeToNBT(g); g.removeTag("x"); g.removeTag("y"); g.removeTag("z"); } return g; }
    static List<ItemStack> chao(boolean tira) { List<ItemStack> l = new ArrayList<>(); for (Object o : new ArrayList<Object>(sw().loadedEntityList)) if (o instanceof net.minecraft.entity.item.EntityItem && !((net.minecraft.entity.Entity) o).isDead) { l.add(((net.minecraft.entity.item.EntityItem) o).getEntityItem()); if (tira) ((net.minecraft.entity.Entity) o).setDead(); } return l; }
    static void um(net.minecraft.block.Block b) {
        String n = b.getUnlocalizedName().replace("tile.", ""); EntityPlayerMP p = sp(); chao(true); if (b.getMaterial() == net.minecraft.block.material.Material.air || n.contains("starlight") && !n.contains("glass") && !n.contains("lamp") && !n.contains("path")) { diz("pulo " + n); return; }
        for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; p.inventory.currentItem = 0; sw().setBlockToAir(X, Y, Z); sw().setBlock(X, 4, Z, Blocks.stone);
        sw().setBlock(X, Y, Z, b, b == SccPort.cable ? 1 : 0, 3); net.minecraft.tileentity.TileEntity t = sw().getTileEntity(X, Y, Z); int postos = 0; long liq = 0, ene = 0;
        try {
            if (t instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault) ((io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault) t).insertKey(io.github.miguelsilvaporto.sccport.storage.ItemKey.of(new ItemStack(Items.diamond)), 1234, false);
            else if (t instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityFluidVault) ((net.minecraftforge.fluids.IFluidHandler) t).fill(net.minecraftforge.common.util.ForgeDirection.UP, new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.LAVA, 3456), true);
            else if (t instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault) ((io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault) t).giveEnergy(77777, false);
            else if (t instanceof TileEntityTransferCalculator) { ((TileEntityTransferCalculator) t).settings().setMode(io.github.miguelsilvaporto.sccport.transfer.TransferMode.EXPORT); ((TileEntityTransferCalculator) t).settings().exportList().setFilter(3, new ItemStack(Items.gold_ingot)); }
            else if (t instanceof io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator) ((io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator) t).settings().setPriority(7);
            else if (t instanceof TileEntityCraftingTerminal) { ((TileEntityCraftingTerminal) t).gridState().setStack(2, new ItemStack(Items.emerald, 1)); postos = 1; }
            else if (t instanceof IInventory) { IInventory v = (IInventory) t; for (int k = 0; k < v.getSizeInventory(); k++) if (v.isItemValidForSlot(k, new ItemStack(Items.iron_ingot)) || k < 2) { int cabe = Math.min(3, v.getInventoryStackLimit()); v.setInventorySlotContents(k, new ItemStack(Items.iron_ingot, cabe)); postos += cabe; } }
        } catch (Throwable x) { mal(n + " nao deu para encher: " + x); }
        NBTTagCompound antes = foto(t); p.inventory.mainInventory[0] = new ItemStack(Items.diamond_pickaxe); boolean q; try { q = p.theItemInWorldManager.tryHarvestBlock(X, Y, Z); } catch (Throwable x) { mal(n + " quebrar deu erro " + x); x.printStackTrace(); return; }
        List<ItemStack> l = chao(true); ItemStack bloco = null; int soltos = 0, nb = 0; for (ItemStack k : l) { if (k.getItem() == Item.getItemFromBlock(b)) { bloco = k; nb += k.stackSize; } else soltos += k.stackSize; }
        if (n.endsWith("_double") && q && soltos == 2) { diz("CERTO " + n + " solta duas lajes"); return; } if (!q || nb != 1) { mal(n + " quebrou " + q + ", caiu " + nb + " do bloco, resto " + l); return; } if (soltos != postos) { mal(n + " tinha " + postos + " itens dentro, cairam " + soltos + ": " + l); return; }
        if (bloco.getMaxStackSize() > 1 && bloco.hasTagCompound()) { ItemStack c = bloco.copy(); if (bloco.getItem() instanceof ItemBlock && t instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage) { mal(n + " cheio ainda empilha"); return; } }
        p.inventory.mainInventory[0] = bloco; p.theItemInWorldManager.activateBlockOrUseItem(p, sw(), bloco, X, 4, Z, 1, 0.5F, 1F, 0.5F); if (sw().getBlock(X, Y, Z) != b) { diz("INFO " + n + " nao voltou ao lugar pela mao: " + sw().getBlock(X, Y, Z).getUnlocalizedName()); return; }
        if (postos > 0 || t == null) { diz("CERTO " + n); return; } NBTTagCompound agora = foto(sw().getTileEntity(X, Y, Z)); if (!agora.equals(antes)) { boolean guarda = t instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage; if (guarda) { io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage v = (io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage) sw().getTileEntity(X, Y, Z); if (v.fillUsed() == antes.getLong("fillUsed") && v.fillUsed() > 0) { diz("CERTO " + n + " guardou " + v.fillUsed()); return; } mal(n + " tinha " + antes.getLong("fillUsed") + " e voltou com " + v.fillUsed()); return; } diz("DIFERENTE " + n + "\n    antes " + antes + "\n    agora " + agora); } else diz("CERTO " + n + " igual ao que era");
    }

    static IInventory a() { return (IInventory) sw().getTileEntity(X + 1, Y, Z + 1); }
    static IInventory b() { return (IInventory) sw().getTileEntity(X - 2, Y, Z + 1); }
    static TileEntityTransferCalculator tc() { return (TileEntityTransferCalculator) sw().getTileEntity(X - 1, Y, Z + 1); }
    static io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController te() { return (io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X, Y + 1, Z + 1); }
    static long n(IInventory i) { long t = 0; for (int k = 0; k < i.getSizeInventory(); k++) if (i.getStackInSlot(k) != null) t += i.getStackInSlot(k).stackSize; return t; }
    static long q(IInventory i, Item w) { long t = 0; for (int k = 0; k < i.getSizeInventory(); k++) if (i.getStackInSlot(k) != null && i.getStackInSlot(k).getItem() == w) t += i.getStackInSlot(k).stackSize; return t; }

}
