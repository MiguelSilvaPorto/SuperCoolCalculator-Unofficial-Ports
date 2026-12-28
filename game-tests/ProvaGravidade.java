package io.github.miguelsilvaporto.sccport.prova;

import net.minecraft.block.Block;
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

    static ItemStack cheia(Item i) { ItemStack q = new ItemStack(i); io.github.miguelsilvaporto.sccport.gear.StellarGear.setEnergy(q, 250000); return q; }
    static boolean preso(net.minecraft.entity.Entity e) { try { Method m = Class.forName("io.github.miguelsilvaporto.sccport.gravity.Gauntlet").getDeclaredMethod("heldByAnyone", net.minecraft.entity.Entity.class); m.setAccessible(true); return (Boolean) m.invoke(null, e); } catch (Exception q) { diz("sem Gauntlet " + q); return false; } }
    static void buracos(String n) { StringBuilder b = new StringBuilder(); for (int a = -12; a <= 12; a++) for (int d = -12; d <= 24; d++) { Block q = sw().getBlock(X + a, Y - 1, Z + d); if (q != Blocks.grass) b.append(" (").append(a).append(",").append(d).append(" ").append(q.getLocalizedName()).append(")"); } for (Object q : sw().loadedEntityList) if (!(q instanceof net.minecraft.entity.player.EntityPlayer)) { net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) q; b.append(String.format(" [%s %.1f %.1f %.1f%s]", e.getClass().getSimpleName(), e.posX - X, e.posY - Y, e.posZ - Z, preso(e) ? " PRESO" : "")); } diz(n + ":" + b); }
    static void mira() { s(() -> { net.minecraft.entity.Entity v = bichos(net.minecraft.entity.passive.EntityCow.class).get(0); double dx = v.posX - sp().posX, dz = v.posZ - sp().posZ, dy = v.posY + 0.8 - (sp().posY + 1.62), d = Math.sqrt(dx * dx + dz * dz); sp().playerNetServerHandler.setPlayerLocation(sp().posX, sp().posY, sp().posZ, (float) (Math.atan2(-dx, dz) * 180 / Math.PI), (float) (-Math.atan2(dy, d) * 180 / Math.PI)); v.motionX = v.motionZ = 0; }); }
    static void usa() { net.minecraft.client.settings.KeyBinding.onTick(mc().gameSettings.keyBindUseItem.getKeyCode()); }
    static void tecla(net.minecraft.client.settings.KeyBinding b, boolean v) { net.minecraft.client.settings.KeyBinding.setKeyBindState(b.getKeyCode(), v); }
    static void fica(double x, double y, double z, float yaw, float pitch) { s(() -> sp().playerNetServerHandler.setPlayerLocation(X + x, Y + y, Z + z, yaw, pitch)); c(15, () -> {}); }
    static void mao(int k, ItemStack q) { s(() -> { sp().inventory.mainInventory[k] = q; sp().inventoryContainer.detectAndSendChanges(); }); }
    static <T> List<T> bichos(Class<T> k) { List<T> l = new ArrayList<T>(); for (Object q : sw().loadedEntityList) if (k.isInstance(q) && !((net.minecraft.entity.Entity) q).isDead) l.add(k.cast(q)); return l; }
    static void nasce(net.minecraft.entity.EntityLiving e, double x, double y, double z) { e.setLocationAndAngles(x, y, z, 0F, 0F); sw().spawnEntityInWorld(e); }
    static int areiaY;
    static boolean areiaParada() { return sw().getBlock(X, Y, Z + 3) == Blocks.sand || sw().getBlock(X, Y - 1, Z + 3) == Blocks.sand; }
    static int areia() { int n = 0; for (int a = -12; a <= 12; a++) for (int b = -2; b < 12; b++) for (int d = -12; d <= 20; d++) if (sw().getBlock(X + a, Y + b, Z + d) == Blocks.sand) n++; for (net.minecraft.entity.item.EntityItem q : bichos(net.minecraft.entity.item.EntityItem.class)) if (q.getEntityItem().getItem() == Item.getItemFromBlock(Blocks.sand)) n += q.getEntityItem().stackSize; return n; }
    static void montar() {
        s(() -> { EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ); sw().setWorldTime(6000); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); for (net.minecraft.entity.EntityLiving q : bichos(net.minecraft.entity.EntityLiving.class)) q.setDead(); for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null;
            MinecraftServer.getServer().getCommandManager().executeCommand(MinecraftServer.getServer(), "/scc power off"); p.setGameType(WorldSettings.GameType.SURVIVAL); p.setHealth(20F);
            sw().setBlock(X + 6, Y, Z, io.github.miguelsilvaporto.sccport.gravity.GravityContent.LIFT); sw().setBlock(X + 6, Y + 12, Z, io.github.miguelsilvaporto.sccport.gravity.GravityContent.LIFT); p.inventoryContainer.detectAndSendChanges(); }); c(30, () -> {});
        // elevador
        fica(6.5, 1, 0.5, 0F, 10F); c(30, () -> foto("gr-1")); c(5, () -> { diz("elevador: pula"); tecla(mc().gameSettings.keyBindJump, true); }); c(4, () -> tecla(mc().gameSettings.keyBindJump, false)); c(12, () -> foto("gr-2")); c(80, () -> {});
        s(() -> { diz(String.format("altura depois de pular %.2f", sp().posY - Y)); ok("subiu ate o segundo elevador", "13.0", String.format(java.util.Locale.ROOT, "%.1f", sp().posY - Y)); });
        c(10, () -> { diz("elevador: agacha"); tecla(mc().gameSettings.keyBindSneak, true); }); c(5, () -> tecla(mc().gameSettings.keyBindSneak, false)); c(90, () -> foto("gr-3"));
        s(() -> { ok("desceu ate o primeiro", "1.0", String.format(java.util.Locale.ROOT, "%.1f", sp().posY - Y)); ok("sem dano", "20.0", String.valueOf(sp().getHealth())); });
        // manopla
        mao(0, cheia(io.github.miguelsilvaporto.sccport.gravity.GravityContent.GAUNTLET)); s(() -> { sp().inventory.currentItem = 0; sw().setBlock(X, Y, Z + 3, Blocks.sand); areiaY = Y; }); c(5, () -> mc().thePlayer.inventory.currentItem = 0); fica(0.5, 0, 0.5, 0F, 22F);
        c(10, () -> { diz("manopla: levanta a areia"); usa(); }); c(25, () -> foto("gr-4")); s(() -> buracos("areia na manopla")); c(1, () -> {}); s(() -> { ok("a areia saiu do lugar", false, areiaParada()); ok("nao virou item", 0, areia()); });
        c(10, () -> { diz("manopla: arremessa"); usa(); }); c(6, () -> foto("gr-5")); c(60, () -> {}); s(() -> { buracos("areia arremessada"); ok("a areia existe uma vez", 1, areia()); for (int a = -14; a <= 14; a++) for (int b = -2; b < 12; b++) for (int d = -14; d <= 30; d++) if (sw().getBlock(X + a, Y + b, Z + d) == Blocks.sand) sw().setBlockToAir(X + a, Y + b, Z + d); for (net.minecraft.entity.item.EntityItem q : bichos(net.minecraft.entity.item.EntityItem.class)) q.setDead(); });
        s(() -> { nasce(new net.minecraft.entity.passive.EntityCow(sw()), X + 0.5, Y, Z + 3); }); c(15, () -> {}); fica(0.5, 0, 0.5, 0F, 20F); s(() -> buracos("antes da vaca")); mira(); c(3, () -> { net.minecraft.util.MovingObjectPosition m = mc().objectMouseOver; diz("manopla: levanta a vaca, na mira " + (m == null ? "nada" : m.typeOfHit + " " + m.entityHit)); usa(); }); c(10, () -> {}); s(() -> ok("a manopla segura a vaca", true, preso(bichos(net.minecraft.entity.passive.EntityCow.class).get(0)))); s(() -> sp().playerNetServerHandler.setPlayerLocation(sp().posX, sp().posY, sp().posZ, 0F, -12F)); c(20, () -> {}); c(25, () -> foto("gr-6"));
        s(() -> { ok("a vaca esta no ar", true, bichos(net.minecraft.entity.passive.EntityCow.class).get(0).posY > sp().posY + 0.3); ok("uma vaca so", 1, bichos(net.minecraft.entity.passive.EntityCow.class).size()); diz(String.format("vaca a %.1f do chao", bichos(net.minecraft.entity.passive.EntityCow.class).get(0).posY - Y)); }); c(5, () -> usa()); c(80, () -> {}); s(() -> { ok("vaca viva depois do arremesso", 1, bichos(net.minecraft.entity.passive.EntityCow.class).size()); for (net.minecraft.entity.passive.EntityCow v : bichos(net.minecraft.entity.passive.EntityCow.class)) v.setDead(); });
        // laco e bolha
        s(() -> { net.minecraft.entity.passive.EntityCow v = new net.minecraft.entity.passive.EntityCow(sw()); v.setCustomNameTag("Mimosa"); nasce(v, X + 0.5, Y, Z + 3); sp().inventory.mainInventory[0] = cheia(io.github.miguelsilvaporto.sccport.gravity.GravityContent.LASSO); sp().inventory.mainInventory[1] = new ItemStack(io.github.miguelsilvaporto.sccport.gravity.GravityContent.BUBBLE); sp().inventoryContainer.detectAndSendChanges(); }); c(15, () -> {}); fica(0.5, 0, 0.5, 0F, 20F);
        mira(); c(3, () -> { diz("laco: captura a vaca Mimosa"); usa(); }); c(20, () -> foto("gr-7")); s(() -> { ok("a vaca entrou na bolha", 0, bichos(net.minecraft.entity.passive.EntityCow.class).size()); for (int k = 0; k < 9; k++) if (sp().inventory.mainInventory[k] != null) diz("barra " + k + ": " + sp().inventory.mainInventory[k].getDisplayName()); });
        c(10, () -> { ItemStack b = mc().thePlayer.inventory.mainInventory[1]; diz("na minha tela a bolha se chama: " + (b == null ? "nada" : b.getDisplayName())); ok("a bolha cheia aparece na minha tela", true, b != null && b.hasTagCompound()); for (int k = 0; k < 9; k++) { ItemStack q = mc().thePlayer.inventory.mainInventory[k]; if (q != null && q.getItem() == io.github.miguelsilvaporto.sccport.gravity.GravityContent.BUBBLE && q.hasTagCompound()) mc().thePlayer.inventory.currentItem = k; } }); fica(0.5, 0, 0.5, 0F, 40F); c(10, () -> { diz("bolha: solta no chao"); usa(); }); c(30, () -> foto("gr-8"));
        s(() -> { List<net.minecraft.entity.passive.EntityCow> l = bichos(net.minecraft.entity.passive.EntityCow.class); ok("uma vaca de volta", 1, l.size()); if (!l.isEmpty()) ok("com o mesmo nome", "Mimosa", l.get(0).getCustomNameTag()); for (net.minecraft.entity.passive.EntityCow v : l) v.setDead(); });
        // granada
        s(() -> { for (int k = 0; k < 8; k++) nasce(new net.minecraft.entity.passive.EntityPig(sw()), X + 0.5 + 2.4 * Math.cos(k * Math.PI / 4), Y, Z + 8 + 2.4 * Math.sin(k * Math.PI / 4)); for (int k = 0; k < 9; k++) sp().inventory.mainInventory[k] = null; sp().inventory.mainInventory[0] = new ItemStack(io.github.miguelsilvaporto.sccport.gravity.GravityContent.GRENADE, 4); sp().inventoryContainer.detectAndSendChanges(); }); c(10, () -> mc().thePlayer.inventory.currentItem = 0); fica(0.5, 0, 0.5, 0F, 9F);
        c(10, () -> { diz("granada no meio de 8 porcos"); foto("gr-9"); usa(); }); c(15, () -> {}); c(1, () -> foto("gr-10")); s(() -> { double cx = 0, cz = 0; List<net.minecraft.entity.passive.EntityPig> l = bichos(net.minecraft.entity.passive.EntityPig.class); for (net.minecraft.entity.passive.EntityPig q : l) { cx += q.posX / l.size(); cz += q.posZ / l.size(); } int perto = 0; for (Object g : sw().loadedEntityList) if (g.getClass().getSimpleName().equals("GravityGrenadeEntity")) for (net.minecraft.entity.passive.EntityPig q : l) if (q.getDistanceToEntity((net.minecraft.entity.Entity) g) < 2.2) perto++; diz("porcos colados na granada: " + perto + " de " + l.size()); ok("a granada juntou pelo menos 5 porcos", true, perto >= 5); ok("nenhum morreu", 8, l.size()); float v = 0; for (net.minecraft.entity.passive.EntityPig q : l) v += q.getHealth(); ok("sem dano nos porcos", "80.0", String.valueOf(v)); });
        c(60, () -> foto("gr-11")); c(20, () -> {});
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
