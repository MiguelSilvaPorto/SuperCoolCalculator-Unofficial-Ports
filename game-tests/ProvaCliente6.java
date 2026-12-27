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
        if (++vida > 20 * 200) { diz("FIM por tempo no passo " + passo + " falhas=" + (falhas + 1)); FMLCommonHandler.instance().exitJava(3, true); }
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

    static void montar() {
        s(() -> {
            EntityPlayerMP p = sp(); p.addStat(net.minecraft.stats.AchievementList.openInventory, 1); X = (int) Math.floor(p.posX); Z = (int) Math.floor(p.posZ) + 3;
            for (int i = 0; i < 36; i++) p.inventory.mainInventory[i] = null;
            sw().setWorldTime(6000);
            sw().setBlock(X, Y, Z, SccPort.storageTerminal, 2, 3);
            usa(new ItemStack(SccPort.cable, 8), X, Y, Z, 3); ok("cabo posto na mao, clicando no terminal", true, sw().getBlock(X, Y, Z + 1) == SccPort.cable);
            bau(X + 1, Y, Z + 1); bau(X - 1, Y, Z + 1);
            IInventory a = (IInventory) sw().getTileEntity(X + 1, Y, Z + 1), b = (IInventory) sw().getTileEntity(X - 1, Y, Z + 1);
            for (int i = 0; i < 5; i++) a.setInventorySlotContents(i, new ItemStack(Blocks.cobblestone, 64));
            a.setInventorySlotContents(5, new ItemStack(Blocks.stone, 40)); a.setInventorySlotContents(6, new ItemStack(Items.redstone, 64));
            ItemStack esp = new ItemStack(Items.diamond_sword); NBTTagCompound t = new NBTTagCompound(), d = new NBTTagCompound(); d.setString("Name", "Espada do Miguel"); t.setTag("display", d); esp.setTagCompound(t); a.setInventorySlotContents(7, esp);
            int n = 0; for (int i = 0; i < 16; i++) b.setInventorySlotContents(n++, new ItemStack(Blocks.wool, 10 + i, i));
            for (Item i : new Item[] { Items.apple, Items.bread, Items.coal, Items.diamond, Items.emerald, Items.gold_ingot, Items.iron_ingot, Items.string, Items.bone }) b.setInventorySlotContents(n++, new ItemStack(i, 12));
            p.playerNetServerHandler.setPlayerLocation(X + 0.5, Y, Z - 1.6, 0F, 25F);
            usa(new ItemStack(SccPort.storageConnector, 4), X, Y, Z + 1, 5); usa(new ItemStack(SccPort.storageConnector, 4), X, Y, Z + 1, 4); usa(null, X, Y + 5, Z, 1);
            ok("rede: terminal e cabo, dois conectores", "2 2", rede().nodeCount() + " " + rede().storages().size());
            antes = tudo();
        });
        c(20, () -> {}); c(5, () -> foto("1-blocos"));
        s(() -> { for (int i = 0; i < 4; i++) sw().setBlock(X - 3 + i * 2, Y, Z + 5, SccPort.storageTerminal, 2 + i, 3); sp().inventory.mainInventory[0] = new ItemStack(SccPort.storageTerminal); sp().playerNetServerHandler.setPlayerLocation(X + 0.5, Y + 1, Z + 2.2, 0F, 30F); });
        c(20, () -> {}); c(5, () -> foto("1b-quatro-lados"));
        s(() -> { sw().setWorldTime(18000); sp().playerNetServerHandler.setPlayerLocation(X + 0.5, Y, Z - 1.6, 0F, 25F); sp().inventory.mainInventory[0] = null; });
        c(30, () -> mc().theWorld.setWorldTime(18000)); c(5, () -> foto("1c-noite"));
        s(() -> { sw().setWorldTime(6000); for (int i = 0; i < 4; i++) sw().setBlockToAir(X - 3 + i * 2, Y, Z + 5); });
        c(0, () -> filma("abre", 60)); c(0, () -> noServidor.add(() -> SccPort.storageTerminal.onBlockActivated(sw(), X, Y, Z, sp(), 2, 0, 0, 0))); c(60, () -> {}); c(5, () -> salvaFilme()); c(10, () -> {});
        c(5, () -> { ok("tela aberta", "GuiTerminal", mc().currentScreen == null ? "nada" : mc().currentScreen.getClass().getSimpleName()); ok("itens diferentes na tela", antes.size(), vista().size()); ok("primeiro da lista e a pedra, com 320", 320, vista().get(0).getCount()); foto("2-terminal"); });
        c(12, () -> clicaItem(Item.getItemFromBlock(Blocks.cobblestone), 0));
        c(5, () -> { ok("clique esquerdo tira 64, no cliente", "64 minecraft:cobblestone", cursor(mc().thePlayer.inventory.getItemStack())); ok("lista baixou para 256", 256, vista().get(0).getCount()); });
        s(() -> { ok("clique esquerdo tira 64, no servidor", "64 minecraft:cobblestone", cursor(sp().inventory.getItemStack())); conserva("tirar"); });
        c(12, () -> clicaItem(Items.redstone, 0));
        s(() -> { ok("guardar tudo com o esquerdo", "vazio", cursor(sp().inventory.getItemStack())); conserva("guardar"); });
        c(12, () -> clicaItem(Items.redstone, 1));
        s(() -> { ok("direito tira metade", "32 minecraft:redstone", cursor(sp().inventory.getItemStack())); conserva("metade"); });
        c(12, () -> clicaItem(Items.redstone, 1));
        s(() -> { ok("direito guarda um", "31 minecraft:redstone", cursor(sp().inventory.getItemStack())); conserva("guardar um"); });
        c(12, () -> { try { mouse(num(GuiContainer.class, "guiLeft") + 16, num(GuiContainer.class, "guiTop") + 154, 0); } catch (Exception e) { throw new RuntimeException(e); } });
        s(() -> { ok("colocar no inventario do jogador", "31 minecraft:redstone", cursor(sp().inventory.mainInventory[9])); conserva("inventario"); });
        c(12, () -> manda(X, TerminalClick.AREA_PLAYER, 0, true, 9, null));
        s(() -> { ok("shift no inventario guarda", "vazio", cursor(sp().inventory.mainInventory[9])); conserva("shift guardar"); });
        c(12, () -> manda(X, TerminalClick.AREA_STORAGE, 0, true, -1, new ItemStack(Blocks.cobblestone)));
        s(() -> { long n = 0; for (ItemStack i : sp().inventory.mainInventory) if (i != null) n += i.stackSize; ok("shift na lista manda 64 para o jogador", 64, n); conserva("shift tirar"); });
        c(12, () -> { manda(X, TerminalClick.AREA_STORAGE, 99, false, -1, new ItemStack(Items.diamond)); manda(X, TerminalClick.AREA_PLAYER, 0, true, 500, null); manda(X, TerminalClick.AREA_PLAYER, 0, false, -7, null); manda(X, 42, 0, false, 0, null);
            manda(X, TerminalClick.AREA_STORAGE, 0, false, -1, new ItemStack(Items.nether_star, 64)); manda(X + 1, TerminalClick.AREA_STORAGE, 0, false, -1, new ItemStack(Items.diamond)); });
        s(() -> { ok("pacotes falsos nao dao nada", "vazio", cursor(sp().inventory.getItemStack())); conserva("pacotes falsos"); });
        c(4, () -> { for (char ch : "vermelha".toCharArray()) tecla(ch, ch == 'e' ? 18 : 30); });
        c(2, () -> { ok("letra E nao fecha a tela", true, mc().currentScreen instanceof GuiTerminal); ok("busca 'vermelha' acha so a la vermelha", "1 14", vista().size() + " " + (vista().isEmpty() ? -1 : vista().get(0).getKey().getDamage())); foto("3-busca"); });
        c(2, () -> { for (int i = 0; i < 8; i++) tecla('\b', 14); for (char ch : "miguel".toCharArray()) tecla(ch, 30); });
        c(2, () -> { ok("busca pelo nome da espada", 1, vista().size()); for (int i = 0; i < 6; i++) tecla('\b', 14); for (char ch : "@minecraft".toCharArray()) tecla(ch, 30); ok("busca por mod", antes.size(), vista().size()); });
        c(4, () -> { for (int i = 0; i < 12; i++) tecla('\b', 14); });
        c(4, () -> { for (char ch : "zzzz".toCharArray()) tecla(ch, 44); ok("busca sem resultado", 0, vista().size()); }); for (int i = 0; i < 4; i++) { int k = i; c(8, () -> foto("v-vazia-" + k)); } c(4, () -> { for (int i = 0; i < 6; i++) tecla('\b', 14); });
        c(4, () -> { ok("busca vazia mostra tudo", antes.size(), vista().size()); ordem = nomes(); botao(-13 + 7, 32 + 7, 0); });
        c(6, () -> { diz("ordem mudou: " + !ordem.equals(nomes())); ok("ordenar nao perde itens", antes.size(), vista().size()); foto("6-ordenar"); botao(-13 + 7, 47 + 7, 0); });
        c(6, () -> foto("7-categoria")); c(4, () -> botao(-13 + 7, 47 + 7, 0));
        c(6, () -> botao(157 + 7, 16 + 7, 0)); c(6, () -> foto("8-filtros")); c(4, () -> botao(157 + 7, 16 + 7, 0));
        c(6, () -> botao(-13 + 7, 122 + 7, 0)); c(6, () -> foto("9-mais")); c(4, () -> botao(-13 + 7, 122 + 7, 0)); c(6, () -> { ok("tela continua aberta", true, mc().currentScreen instanceof GuiTerminal); foto("10-depois"); });        c(10, () -> tecla((char) 27, 1));
        c(12, () -> { ok("Esc fecha", "null", mc().currentScreen); manda(X, TerminalClick.AREA_STORAGE, 0, false, -1, new ItemStack(Items.diamond)); });
        s(() -> { ok("com a tela fechada nao tira nada", "vazio", cursor(sp().inventory.getItemStack())); conserva("tela fechada"); });
        s(() -> {
            for (int i = 0; i < 40; i++) { usa(new ItemStack(SccPort.cable, 8), X, Y, Z + 1 + i, 3); int by = i % 2 == 0 ? Y + 1 : Y - 1; bau(X, by, Z + 2 + i); usa(new ItemStack(SccPort.storageConnector, 4), X, Y, Z + 2 + i, i % 2 == 0 ? 1 : 0); IInventory b = (IInventory) sw().getTileEntity(X, by, Z + 2 + i);
                for (int k = 0; k < 27; k++) { ItemStack st = new ItemStack(Items.paper, 1 + k); NBTTagCompound t = new NBTTagCompound(); t.setString("texto", "papel numero " + (i * 27 + k)); st.setTagCompound(t); b.setInventorySlotContents(k, st); } }
            usa(null, X, Y + 5, Z, 1); ok("rede grande: 42 blocos e 42 conectores", "42 42", rede().nodeCount() + " " + rede().storages().size()); antes = tudo(); SccPort.storageTerminal.onBlockActivated(sw(), X, Y, Z, sp(), 2, 0, 0, 0); });
        c(25, () -> {});
        c(12, () -> { ok("lista grande chega inteira", antes.size(), vista().size()); foto("4-lista-grande"); clicaItem(Items.paper, 0); });
        s(() -> { ok("tira da lista grande", true, sp().inventory.getItemStack() != null); conserva("lista grande"); });
        s(() -> { long t0 = System.nanoTime(); for (int i = 0; i < 50; i++) rede().list(); double ms = (System.nanoTime() - t0) / 50e6;
            diz(String.format("rede de 42 baus: %.2f ms por leitura, lista de %d bytes por envio", ms, TerminalItemCodec.encode(rede().list()).length)); });
        s(() -> { sp().inventory.setItemStack(null); sp().updateHeldItem(); for (int i = 0; i < 40; i++) sw().setBlockToAir(X, Y, Z + 2 + i); for (int[] q : baus) { Object t = sw().getTileEntity(q[0], q[1], q[2]); if (t instanceof IInventory) for (int k = 0; k < ((IInventory) t).getSizeInventory(); k++) ((IInventory) t).setInventorySlotContents(k, null); } });
        c(40, () -> {}); c(0, () -> { ok("rede sem itens", 0, vista().size()); filma("estrelas", 45); }); c(60, () -> {}); c(5, () -> salvaFilme());
        s(() -> sw().setBlockToAir(X, Y, Z + 1));
        c(15, () -> {}); c(5, () -> { try { ok("sem cabo a tela avisa que nao ha rede", false, campo("hasNetwork")); } catch (Exception e) { throw new RuntimeException(e); } foto("5-sem-rede"); });
        s(() -> sw().setBlockToAir(X, Y, Z)); c(15, () -> {});
        c(5, () -> ok("quebrar o terminal fecha a tela", "null", mc().currentScreen));
    }
}