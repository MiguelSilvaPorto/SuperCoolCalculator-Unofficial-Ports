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
import io.github.miguelsilvaporto.sccport.gear.*;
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
        mc().gameSettings.pauseOnLostFocus = false; if (mc().currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) mc().displayGuiScreen(null);
        if (++vida > 20 * 1500) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
        if (!lancado) {
            if (!(mc().currentScreen instanceof GuiMainMenu) && !(mc().currentScreen != null && mc().currentScreen.getClass().getName().contains("custommainmenu"))) { if (vida % 100 == 0) diz("INFO esperando o menu, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName())); if (vida > 400 && mc().theWorld == null) mc().displayGuiScreen(new GuiMainMenu()); return; }
            if (++noMenu < 60) return;
            lancado = true; if (!vigiando) { vigiando = true; cl = Thread.currentThread(); net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new VigiaSom()); }
            mc().gameSettings.pauseOnLostFocus = false; mc().gameSettings.language = "pt_BR"; mc().getLanguageManager().setCurrentLanguage(new net.minecraft.client.resources.Language("pt_BR", "BR", "Portugues", false)); mc().refreshResources();
            mc().launchIntegratedServer("prova" + System.currentTimeMillis(), "prova", new WorldSettings(5L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            espera = 60;
            return;
        }
        if (mc().theWorld == null || mc().thePlayer == null) { if (mc().currentScreen != null && mc().currentScreen.getClass().getName().contains("GuiCrashScreen")) { diz("ERRADO o jogo caiu no passo " + passo); diz("FIM falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(4, true); } if (++presoNoMenu % 100 == 0) diz("INFO sem mundo ha " + presoNoMenu / 20 + " s, tela " + (mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getName()) + ", tentativa " + tentativas); if (presoNoMenu >= 4000 && passo == 0 && tentativas < 3) { diz("INFO preso no menu, tento de novo"); tentativas++; noMenu = 0; mc().loadWorld(null); presoNoMenu = 0; lancado = false; mc().displayGuiScreen(new GuiMainMenu()); } return; } mc().guiAchievement.func_146257_b();
        if (!noServidor.isEmpty()) { if (++preso % 60 == 0) { diz("INFO servidor nao anda, tela " + tela() + " pausado " + mc().isGamePaused()); if (preso == 60) foto("preso"); } if (preso % 60 == 20 && mc().currentScreen != null && mc().currentScreen.doesGuiPauseGame()) { diz("INFO fechei a janela que pausa: " + mc().currentScreen.getClass().getName()); mc().displayGuiScreen(null); } return; } preso = 0;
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
            Method m = metodo(); m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
            m = solta(); m.setAccessible(true); m.invoke(mc().currentScreen, x, y, b);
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
        s(() -> { EntityPlayerMP p = sp(); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 6; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); sw().getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            for (Object k : net.minecraft.block.Block.blockRegistry.getKeys()) if (String.valueOf(k).startsWith("scc_")) blocos.add(net.minecraft.block.Block.getBlockFromName(String.valueOf(k))); Collections.sort(blocos, (a, b) -> a.getUnlocalizedName().compareTo(b.getUnlocalizedName())); diz("blocos " + blocos.size());
            for (int k = 0; k < blocos.size(); k++) try { sw().setBlock(X + (k % 16) * 2 - 16, 5 + (k / 16) * 2, Z + 4, blocos.get(k), blocos.get(k) == SccPort.cable ? 1 : 0, 3); } catch (Throwable t) { falhas++; diz("ERRADO por " + blocos.get(k).getUnlocalizedName() + " " + t); }
            p.playerNetServerHandler.setPlayerLocation(X - 0.5, 6, Z - 8, 0F, 0F); }); c(100, () -> {}); c(5, () -> foto("tl1-todos")); s(() -> sp().playerNetServerHandler.setPlayerLocation(X - 9.5, 7, Z - 1, 0F, 0F)); c(40, () -> {}); c(5, () -> foto("tl2-esquerda")); s(() -> sp().playerNetServerHandler.setPlayerLocation(X + 7.5, 7, Z - 1, 0F, 0F)); c(40, () -> {}); c(5, () -> foto("tl3-direita"));
        s(() -> { sw().setBlock(X, 5, Z - 6, SccPort.cable, 1, 3); sw().setBlock(X + 1, 5, Z - 6, SccPort.storageConnector, 5, 3); sw().setBlock(X + 2, 5, Z - 6, Blocks.chest, 4, 3); IInventory v = (IInventory) sw().getTileEntity(X + 2, 5, Z - 6); v.setInventorySlotContents(0, new ItemStack(Blocks.log, 64)); v.setInventorySlotContents(1, new ItemStack(Blocks.cobblestone, 64)); v.setInventorySlotContents(2, new ItemStack(Items.iron_ingot, 50)); v.setInventorySlotContents(3, new ItemStack(Items.redstone, 64)); v.setInventorySlotContents(4, new ItemStack(Items.water_bucket)); sw().setBlock(X, 6, Z - 6, SccPort.calculatorController); for (int k = 0; k < 60; k++) ((io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X, 6, Z - 6)).receiveEnergy(100000, false); sw().setBlock(X - 1, 5, Z - 6, SccPort.storageTerminal, 2, 3); sp().playerNetServerHandler.setPlayerLocation(X - 0.5, 5, Z - 8.2, 0F, 5F); }); c(60, () -> {});
        c(20, () -> noServidor.add(() -> SccPort.storageTerminal.onBlockActivated(sw(), X - 1, 5, Z - 6, sp(), 2, 0, 0, 0))); for (int k = 0; k < 15; k++) c(20, () -> {}); c(5, () -> { ok("terminal abre", "GuiTerminal", tela()); foto("tl4-terminal"); diz("fabricaveis " + CraftableClient.size()); });
        c(10, () -> { if (mc().currentScreen instanceof GuiTerminal) abre(Blocks.chest, 2); }); c(100, () -> {}); c(5, () -> foto("tl9-falta")); c(5, () -> aperta("cancel")); c(20, () -> { if (mc().currentScreen instanceof GuiTerminal) abre(Blocks.planks, 6); }); c(100, () -> {}); c(5, () -> { foto("tl5-pedido"); ok("pedido aceito", true, m().canConfirm()); }); c(40, () -> aperta("confirm")); s(() -> { IInventory v = (IInventory) sw().getTileEntity(X + 2, 5, Z - 6); int n = 0; for (int k = 0; k < v.getSizeInventory(); k++) if (v.getStackInSlot(k) != null && v.getStackInSlot(k).getItem() == Item.getItemFromBlock(Blocks.planks)) n += v.getStackInSlot(k).stackSize; ok("6 tabuas ou mais feitas no pacote completo", true, n >= 6); });
        c(5, () -> fecha());
        passos.add(new Object[] { 4, (Runnable) () -> { if (blocos.isEmpty() || vez >= blocos.size()) return; passo--; if (fase == 0) { String n = blocos.get(vez).getUnlocalizedName(); if (n.matches(".*(starlight|_red_dwarf|_yellow_star|_blue_giant|_neutron_star|_singularity|storage_terminal).*")) { vez++; return; } noServidor.add(() -> { try { sw().setBlock(X, 7, Z - 6, blocos.get(vez), blocos.get(vez) == SccPort.cable ? 1 : 0, 3); } catch (Throwable t) { diz("ERRADO por " + t); } }); fase = 1; } else if (fase == 1) { noServidor.add(() -> { try { sw().getBlock(X, 7, Z - 6).onBlockActivated(sw(), X, 7, Z - 6, sp(), 2, 0.5F, 0.5F, 0.02F); } catch (Throwable t) { falhas++; diz("ERRADO usar " + blocos.get(vez).getUnlocalizedName() + " " + t); t.printStackTrace(); } }); fase = 2; } else if (fase < 9) fase++; else { String n = blocos.get(vez).getUnlocalizedName().replace("tile.", ""); if (mc().currentScreen != null) { janelas++; diz("janela " + n + " " + tela()); foto("jan-" + n); fecha(); } else diz("sem janela " + n); vez++; fase = 0; } } });
        s(() -> { sw().setBlockToAir(X, 7, Z - 6); sp().inventory.currentItem = 0; int k = 0; for (Item i : new Item[] { Gear.BLADE, Gear.DRILL, Gear.BOW, Gear.SHIELD }) { ItemStack q = new ItemStack(i); StellarGear.setTier(q, 5); StellarGear.setEnergy(q, 900000); sp().inventory.mainInventory[k++] = q; } Item[] a = { Gear.EXO_BOOTS, Gear.EXO_LEGS, Gear.EXO_CHEST, Gear.EXO_HELMET }; for (int b = 0; b < 4; b++) { ItemStack q = new ItemStack(a[b]); StellarGear.setTier(q, 5); StellarGear.setEnergy(q, 900000); sp().inventory.armorInventory[b] = q; } sp().inventoryContainer.detectAndSendChanges(); }); c(40, () -> {}); c(5, () -> foto("tl6-espada")); c(20, () -> mc().gameSettings.thirdPersonView = 2); c(5, () -> foto("tl7-armadura")); c(5, () -> mc().gameSettings.thirdPersonView = 0); c(20, () -> GearScreens.openTool(GearScreens.MAIN_HAND)); c(5, () -> { diz("ajustes " + tela()); foto("tl8-ajustes"); fecha(); });
        s(() -> ok("abriu janelas", true, janelas >= 12)); c(5, () -> diz("janelas abertas " + janelas));
    }
    static final List<net.minecraft.block.Block> blocos = Collections.synchronizedList(new ArrayList<net.minecraft.block.Block>()); static volatile int vez, fase; static int janelas;
    static boolean vigiando; static Thread cl; static int avisosSom;
    public static class VigiaSom { @SubscribeEvent public void som(net.minecraftforge.client.event.sound.PlaySoundEvent17 e) { StackTraceElement[] t = Thread.currentThread().getStackTrace(); boolean dentro = false; for (StackTraceElement q : t) if (q.getMethodName().equals("updateAllSounds") || q.getMethodName().equals("func_148605_d")) dentro = true; if ((Thread.currentThread() != cl || dentro) && avisosSom++ < 12) { StringBuilder b = new StringBuilder(); for (int i = 2; i < Math.min(t.length, 26); i++) b.append("\n      ").append(t[i]); diz("SOM fora do lugar " + e.name + " linha " + Thread.currentThread().getName() + b); } } }
    static java.lang.reflect.Method metodo() throws Exception { try { return GuiTerminal.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class); } catch (NoSuchMethodException e) { return GuiTerminal.class.getDeclaredMethod("func_73864_a", int.class, int.class, int.class); } }
    static java.lang.reflect.Method solta() throws Exception { try { return GuiTerminal.class.getDeclaredMethod("mouseMovedOrUp", int.class, int.class, int.class); } catch (NoSuchMethodException e) { return GuiTerminal.class.getDeclaredMethod("func_146286_b", int.class, int.class, int.class); } }
    static int preso;
    static String tela() { return mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getSimpleName(); }
    static void fecha() { if (mc().currentScreen != null) mc().thePlayer.closeScreen(); }

    static long n(net.minecraft.block.Block b) { long t = 0; for (Map.Entry<io.github.miguelsilvaporto.sccport.storage.ItemKey, Long> e : rede().list().entrySet()) if (e.getKey().toStack(1).getItem() == Item.getItemFromBlock(b)) t += e.getValue(); return t; }
    static String resto() { return "troncos " + n(Blocks.log) + " baus " + n(Blocks.chest) + " tabuas " + n(Blocks.planks) + " pedra " + n(Blocks.cobblestone); }
    static String solto() { int a = 0, b = 0; for (ItemStack q : sp().inventory.mainInventory) if (q != null) a++; for (Object q : sw().loadedEntityList) if (q instanceof net.minecraft.entity.item.EntityItem) b++; return a + " " + b; }
    static OrderDialog dialogo() { try { Field f = GuiTerminal.class.getDeclaredField("orderDialog"); f.setAccessible(true); return (OrderDialog) f.get(mc().currentScreen); } catch (Exception e) { throw new RuntimeException(e); } }
    static OrderDialogModel m() { return dialogo().getModel(); }
    static void abre(Object o, long n) { try { Method q = GuiTerminal.class.getDeclaredMethod("openOrderDialog", io.github.miguelsilvaporto.sccport.storage.ItemKey.class, long.class); q.setAccessible(true); q.invoke(mc().currentScreen, io.github.miguelsilvaporto.sccport.storage.ItemKey.of(o instanceof Item ? new ItemStack((Item) o) : new ItemStack((net.minecraft.block.Block) o)), n); } catch (Exception e) { throw new RuntimeException(e); } }
    static void aperta(String id) { for (OrderDialogModel.Button b : m().getButtons()) if (b.getId().equals(id)) { try { mouse(b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2, 0); } catch (Exception e) { throw new RuntimeException(e); } return; } throw new RuntimeException("sem botao " + id); }

}
