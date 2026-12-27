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
import io.github.miguelsilvaporto.sccport.sky.*;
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
        s(() -> { EntityPlayerMP p = sp(); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 4; for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null; sw().setWorldTime(6000); sw().getWorldInfo().setRaining(false); sw().getGameRules().setOrCreateGameRule("doMobSpawning", "false"); sw().getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            for (int a = -1; a <= 1; a++) sw().setBlock(X + a, Y, Z, SccPort.cable, 1, 3); sw().setBlock(X + 2, Y, Z, SccPort.storageConnector, 5, 3); bau(X + 3, Y, Z); sw().setBlock(X + 1, Y + 1, Z, SccPort.calculatorController); energia();
            sw().setBlock(X - 1, Y + 1, Z, Sky.SKY_HARVESTER, 0, 3); col().setInventorySlotContents(0, new ItemStack(Sky.lens(io.github.miguelsilvaporto.sccport.tier.SccTier.SINGULARITY))); }); c(60, () -> {});
        s(() -> { ok("sem mastros: incompleto", "incomplete", col().core().status()); sw().setBlock(X - 1, Y + 2, Z, Sky.HARVESTER_MAST, 0, 3); sw().setBlock(X - 1, Y + 3, Z, Sky.HARVESTER_MAST, 0, 3); energia(); }); c(80, () -> {});
        s(() -> { diz("coletor " + col().core().status() + " montado " + col().core().formed() + " feixes " + col().core().beams() + " gasta " + col().core().drawing()); ok("coletor montado e colhendo", "true harvesting", col().core().formed() + " " + col().core().status()); });
        for (int k = 0; k < 14; k++) { c(60, () -> {}); s(() -> energia()); }
        s(() -> { long t = 0; StringBuilder b = new StringBuilder(); for (SkyObject o : SkyObject.values()) { long a = nI(bu(), SkyHarvesterCore.matterFor(o)); t += a; b.append(o).append(' ').append(a).append("  "); } diz("colhido: " + b); ok("materia das estrelas chegou na rede", true, t > 0); });
        c(20, () -> noServidor.add(() -> clica(X - 1, Y + 1, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("ce1-coletor"); mc().thePlayer.closeScreen(); });
        s(() -> { sw().setWorldTime(18000); sp().playerNetServerHandler.setPlayerLocation(X + 6.5, Y, Z - 9.5, 40F, -28F); }); c(60, () -> {}); c(5, () -> foto("ce2-feixe")); s(() -> sp().playerNetServerHandler.setPlayerLocation(X + 6.5, Y, Z - 9.5, 0F, -65F)); c(30, () -> {}); c(5, () -> foto("ce3-ceu")); s(() -> sp().playerNetServerHandler.setPlayerLocation(X + 6.5, Y, Z - 9.5, 90F, -40F)); c(30, () -> {}); c(5, () -> foto("ce4-ceu-leste"));
        s(() -> { sw().getWorldInfo().setRaining(true); sw().rainingStrength = 1F; }); c(60, () -> {}); s(() -> { diz("na chuva: " + col().core().status()); sw().getWorldInfo().setRaining(false); sw().rainingStrength = 0F; sw().setWorldTime(6000); });
        s(() -> { varre(); int antes = 0; sw().func_147480_a(X - 1, Y + 1, Z, true); ok("quebrar o coletor devolve a lente", 1L, chao(Sky.lens(io.github.miguelsilvaporto.sccport.tier.SccTier.SINGULARITY))); sw().setBlockToAir(X - 1, Y + 2, Z); sw().setBlockToAir(X - 1, Y + 3, Z); varre(); });
        // pedreira
        s(() -> { sp().playerNetServerHandler.setPlayerLocation(X - 3.5, Y + 1, Z - 6.5, 20F, 0F); for (int k = 0; k < 27; k++) bu().setInventorySlotContents(k, null); sw().setBlock(X - 2, Y, Z, Sky.STAR_QUARRIES[3], 0, 3); QuarryEngine e = ped(); e.setOwner(sp()); e.setField(QuarryEngine.F_WIDTH, 6); e.setField(QuarryEngine.F_LENGTH, 6); e.setField(QuarryEngine.F_DEPTH, 4); e.setField(QuarryEngine.F_HEIGHT, 3); energia(); }); c(20, () -> {});
        s(() -> { QuarryEngine.Area a = ped().area(); diz("area " + a.minX() + ".." + a.maxX() + " " + a.minY() + ".." + a.maxY() + " " + a.minZ() + ".." + a.maxZ() + " pedreira em " + (X - 2) + " " + Y + " " + Z); postas = 0; for (int i = a.minX(); i <= a.maxX(); i++) for (int j = a.minY(); j <= a.maxY(); j++) for (int k = a.minZ(); k <= a.maxZ(); k++) { sw().setBlock(i, j, k, Blocks.stone, 0, 2); postas++; } sw().setBlock(a.minX(), a.maxY(), a.minZ(), Blocks.bedrock, 0, 2); postas--; int cx = a.minX() + 2, cz = a.minZ() + 2; sw().setBlock(cx, a.maxY(), cz, Blocks.chest, 0, 3); postas--; ((IInventory) sw().getTileEntity(cx, a.maxY(), cz)).setInventorySlotContents(0, new ItemStack(Items.diamond, 5)); bx = cx; by = a.maxY(); bz = cz; diz("postas " + postas); ped().toggleRunning(); energia(); });
        c(40, () -> foto("ce5-pedreira")); for (int k = 0; k < 10; k++) { c(60, () -> {}); s(() -> energia()); }
        s(() -> { QuarryEngine.Area a = ped().area(); int resta = 0; for (int i = a.minX(); i <= a.maxX(); i++) for (int j = a.minY(); j <= a.maxY(); j++) for (int k = a.minZ(); k <= a.maxZ(); k++) if (sw().getBlock(i, j, k) == Blocks.stone) resta++; long rede = nI(bu(), Item.getItemFromBlock(Blocks.cobblestone)), dentro = 0; TileEntityStarQuarry t = (TileEntityStarQuarry) sw().getTileEntity(X - 2, Y, Z); dentro = nI(t, Item.getItemFromBlock(Blocks.cobblestone)); for (ItemStack q : ped().overflow()) if (q != null && q.getItem() == Item.getItemFromBlock(Blocks.cobblestone)) dentro += q.stackSize; diz("pedreira " + ped().status() + " minerou " + ped().mined() + " pulou " + ped().skipped() + ", resta " + resta + ", rede " + rede + ", dentro " + dentro + ", chao " + chao(Item.getItemFromBlock(Blocks.cobblestone)));
            ok("pedra: nada sumiu nem foi criado", (long) postas, resta + rede + dentro + chao(Item.getItemFromBlock(Blocks.cobblestone))); ok("pedreira tirou tudo", 0, resta); ok("rocha-mae ficou", true, sw().getBlock(a.minX(), a.maxY(), a.minZ()) == Blocks.bedrock); long dia = nI(bu(), Items.diamond) + nI(t, Items.diamond) + chao(Items.diamond); if (sw().getTileEntity(bx, by, bz) instanceof IInventory) dia += nI((IInventory) sw().getTileEntity(bx, by, bz), Items.diamond); ok("diamantes do bau no caminho nao sumiram", 5L, dia); });
        c(20, () -> noServidor.add(() -> clica(X - 2, Y, Z))); c(20, () -> {}); c(5, () -> { diz("janela " + tela()); foto("ce6-pedreira-janela"); if (mc().currentScreen != null) mc().thePlayer.closeScreen(); });
        s(() -> { sw().func_147480_a(X - 2, Y, Z, true); varre(); sp().inventory.mainInventory[0] = new ItemStack(Sky.STAR_CHART); sp().inventory.currentItem = 0; sp().inventoryContainer.detectAndSendChanges(); }); c(20, () -> { mc().thePlayer.inventory.currentItem = 0; mc().playerController.sendUseItem(mc().thePlayer, mc().theWorld, mc().thePlayer.getCurrentEquippedItem()); }); c(20, () -> {}); c(5, () -> { diz("mapa " + tela()); foto("ce7-mapa"); if (mc().currentScreen != null) mc().thePlayer.closeScreen(); });
        // modulos
        s(() -> { sp().theItemInWorldManager.setGameType(net.minecraft.world.WorldSettings.GameType.SURVIVAL); for (int i = 0; i < 36; i++) sp().inventory.mainInventory[i] = null; Item[] a = { Gear.EXO_BOOTS, Gear.EXO_LEGS, Gear.EXO_CHEST, Gear.EXO_HELMET }; for (int b = 0; b < 4; b++) { ItemStack q = new ItemStack(a[b]); StellarGear.setTier(q, 5); StellarGear.setEnergy(q, 900000); sp().inventory.armorInventory[b] = q; } ItemStack l = new ItemStack(Gear.BLADE); StellarGear.setTier(l, 5); StellarGear.setEnergy(l, 900000); sp().inventory.mainInventory[0] = l; sp().inventory.currentItem = 0; vida0 = sp().getMaxHealth(); });
        for (StellarModule md : new StellarModule[] { StellarModule.VITALITY, StellarModule.SPEED, StellarModule.JUMP, StellarModule.SHARPNESS }) s(() -> { Item it = modulo(md); int w = -1; for (int k = 0; k < 8; k++) if (GearScreens.validWhere(k)) { ItemStack g = GearScreens.stack(sp(), k); if (g != null && GearModules.modular(g) && GearModules.fits(g, md)) { w = k; break; } } sp().inventory.mainInventory[5] = new ItemStack(it, 2); boolean deu = ModuleActionMessage.apply(sp(), w, ModuleActionMessage.INSTALL, md.ordinal(), 1); long sobra = tem(it); boolean tirou = ModuleActionMessage.apply(sp(), w, ModuleActionMessage.REMOVE, md.ordinal(), 1); long volta = tem(it); ModuleActionMessage.apply(sp(), w, ModuleActionMessage.INSTALL, md.ordinal(), 1); ok("modulo " + md + " poe, tira e nao some", "true 1 true 2", deu + " " + sobra + " " + tirou + " " + volta); for (int k = 0; k < 36; k++) if (k != 0) sp().inventory.mainInventory[k] = null; });
        c(60, () -> {}); s(() -> { diz("vida maxima " + vida0 + " -> " + sp().getMaxHealth() + ", velocidade " + sp().getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.movementSpeed).getAttributeValue()); ok("vitalidade aumenta a vida", true, sp().getMaxHealth() > vida0); guarda = sp().inventory.armorInventory[2]; sp().inventory.armorInventory[2] = null; }); c(60, () -> {});
        s(() -> { ok("tirar o peitoral tira a vida extra", vida0, sp().getMaxHealth()); sp().inventory.armorInventory[2] = guarda; sp().inventoryContainer.detectAndSendChanges(); }); c(40, () -> {});
        c(20, () -> GearScreens.openTool(GearScreens.MAIN_HAND)); c(10, () -> { diz("ajustes " + tela()); foto("ce8-ajustes"); }); c(10, () -> io.github.miguelsilvaporto.sccport.client.gear.StellarModuleScreen.open(GearScreens.MAIN_HAND, null)); c(10, () -> { diz("modulos " + tela()); foto("ce9-modulos"); if (mc().currentScreen != null) mc().thePlayer.closeScreen(); });
    }
    static int postas, bx, by, bz; static float vida0; static ItemStack guarda;
    static TileEntitySkyHarvester col() { return (TileEntitySkyHarvester) sw().getTileEntity(X - 1, Y + 1, Z); }
    static QuarryEngine ped() { return ((TileEntityStarQuarry) sw().getTileEntity(X - 2, Y, Z)).core(); }
    static Item modulo(StellarModule md) { for (Object k : Item.itemRegistry.getKeys()) if (String.valueOf(k).endsWith("stellar_module_" + md.id)) return (Item) Item.itemRegistry.getObject(k); throw new RuntimeException("sem item " + md.id); }
    static long tem(Item i) { long t = 0; for (ItemStack q : sp().inventory.mainInventory) if (q != null && q.getItem() == i) t += q.stackSize; return t; }
    static IInventory bu() { return (IInventory) sw().getTileEntity(X + 3, Y, Z); }
    static void clica(int a, int b, int e) { sw().getBlock(a, b, e).onBlockActivated(sw(), a, b, e, sp(), 2, 0.5F, 0.5F, 0.5F); }
    static String tela() { return mc().currentScreen == null ? "nenhuma" : mc().currentScreen.getClass().getSimpleName(); }
    static void energia() { for (int i = 0; i < 1000; i++) ((io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) sw().getTileEntity(X + 1, Y + 1, Z)).receiveEnergy(4000, false); }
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
