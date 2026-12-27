package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.*;
import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;
import net.minecraft.world.*;
import net.minecraftforge.common.util.*;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.*;
import io.github.miguelsilvaporto.sccport.forge.*;
import io.github.miguelsilvaporto.sccport.gear.*;
import io.github.miguelsilvaporto.sccport.order.*;
import io.github.miguelsilvaporto.sccport.parts.*;
import io.github.miguelsilvaporto.sccport.processing.*;
import io.github.miguelsilvaporto.sccport.sky.*;
import io.github.miguelsilvaporto.sccport.storage.*;
import io.github.miguelsilvaporto.sccport.terminal.*;
import io.github.miguelsilvaporto.sccport.tier.*;
import io.github.miguelsilvaporto.sccport.vault.*;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;

/** Review tool, never committed: builds the test map square by square and tries it. */
@Mod(modid = "scc_prova_mapa", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ProvaPerda {

    static final int LADO = 19, PASSO = 23, CHAO = 3, Y = 4;
    static WorldServer w; static EntityPlayerMP f; static int tick, falhas, passo; static long espera;
    static final List<Runnable> obra = new ArrayList<Runnable>(), prova = new ArrayList<Runnable>();
    static final List<Integer> pausa = new ArrayList<Integer>();
    static final Map<String, int[]> redes = new LinkedHashMap<String, int[]>();
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object e, Object v) { boolean c = String.valueOf(e).equals(String.valueOf(v)); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + e + ", veio " + v); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); monta(); }

    // ---------------------------------------------------------------- helpers

    /** The server gives empty chunks for land nobody has loaded, so the whole map is loaded first and kept. */
    static void carrega() { net.minecraft.world.gen.ChunkProviderServer c = (net.minecraft.world.gen.ChunkProviderServer) w.getChunkProvider(); for (int a = -3; a <= (6 * PASSO) / 16 + 2; a++) for (int b = -3; b <= (7 * PASSO) / 16 + 2; b++) c.loadChunk(a, b); }
    static void bloco(int x, int y, int z, Block b, int m) { w.setBlock(x, y, z, b, m, 3); }
    static void placa(int x, int y, int z, String... l) { w.setBlock(x, y, z, Blocks.standing_sign, 8, 3); TileEntity t = w.getTileEntity(x, y, z); if (t instanceof TileEntitySign) for (int i = 0; i < 4; i++) ((TileEntitySign) t).signText[i] = i < l.length ? (l[i].length() > 15 ? l[i].substring(0, 15) : l[i]) : ""; }
    /** Item used by hand on the side of a block, as a player does. */
    static boolean usa(ItemStack q, int x, int y, int z, int lado) { f.setPosition(x + 0.5, y, z - 2.5); f.inventory.setInventorySlotContents(f.inventory.currentItem, q); boolean r = q.getItem().onItemUse(q, f, w, x, y, z, lado, 0.5F, 0.5F, 0.5F); f.inventory.setInventorySlotContents(f.inventory.currentItem, null); return r; }
    static int[] quadro(String nome, String... texto) {
        int linha = nome.charAt(0) - 'A', col = nome.charAt(1) - '1', x = col * PASSO, z = linha * PASSO;
        for (int a = -1; a <= LADO; a++) for (int b = -1; b <= LADO; b++) { boolean borda = a < 0 || b < 0 || a == LADO || b == LADO; w.setBlock(x + a, CHAO, z + b, borda ? Blocks.wool : Blocks.stonebrick, borda ? 4 : 0, 2); if (!borda && a % 6 == 3 && b % 6 == 3) w.setBlock(x + a, CHAO, z + b, Blocks.glowstone, 0, 2); }
        String[] t = new String[4]; t[0] = "[ " + nome + " ]"; for (int i = 0; i < 3; i++) t[i + 1] = i < texto.length ? texto[i] : ""; placa(x + LADO / 2, Y, z, t); return new int[] { x, z };
    }
    /** A complete small network: cables in a row, terminals, stores and controller on top. */
    static void rede(String nome, int x, int z, int comprido) {
        for (int i = 0; i < comprido; i++) bloco(x + i, Y, z, SccPort.cable, 1);
        bloco(x, Y + 1, z, SccPort.storageTerminal, 2); bloco(x + 1, Y + 1, z, TerminalMod.craftingTerminal, 2);
        bloco(x + 2, Y + 1, z, VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY), 0); bloco(x + 3, Y + 1, z, VaultStorage.block(VaultKind.FLUID, StorageTier.SINGULARITY), 0);
        bloco(x + 4, Y + 1, z, VaultStorage.block(VaultKind.ENERGY, StorageTier.SINGULARITY), 0); bloco(x + 5, Y + 1, z, SccPort.calculatorController, 0); redes.put(nome, new int[] { x, z });
        energia(x, z);
    }
    static void energia(int x, int z) { TileEntity c = w.getTileEntity(x + 5, Y + 1, z), v = w.getTileEntity(x + 4, Y + 1, z); for (int i = 0; i < 400; i++) { if (c instanceof TileEntityCalculatorController) ((TileEntityCalculatorController) c).receiveEnergy(10000000, false); if (v instanceof TileEntityEnergyVault) ((TileEntityEnergyVault) v).receiveEnergy(100000000, false); } }
    static NetworkView vista(String nome) { int[] p = redes.get(nome); return NetworkCache.view(w, p[0], Y, p[1]); }
    static void poe(String nome, ItemStack q, long n) { if (q == null) return; NetworkView v = vista(nome); while (n > 0) { ItemStack k = q.copy(); k.stackSize = (int) Math.min(n, n >= 1000000000L ? 2000000000 : Math.max(1, q.getMaxStackSize())); int vai = k.stackSize; ItemStack s = v.insert(k, false); int foi = vai - (s == null ? 0 : s.stackSize); if (foi <= 0) { diz("nao coube " + q.getDisplayName()); return; } n -= foi; } }
    static void o(String nome, Runnable r) { obra.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO quadrado " + nome + " " + t); t.printStackTrace(); } }); }
    static void p(int depois, Runnable r) { prova.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO prova " + t); t.printStackTrace(); } }); pausa.add(depois); }

    static ItemStack espada() { ItemStack q = new ItemStack(Items.diamond_sword); q.addEnchantment(net.minecraft.enchantment.Enchantment.sharpness, 5); return q; }
    static long tem(ItemStack q) { return vista("P1").count(ItemKey.of(q)); }
    static void monta() {
        o("chao", () -> { w = MinecraftServer.getServer().worldServerForDimension(0); f = FakePlayerFactory.getMinecraft(w); carrega(); });
        o("P1", () -> { rede("P1", 0, 20, 12); poe("P1", new ItemStack(Blocks.cobblestone), 10); poe("P1", new ItemStack(Items.arrow), 20); poe("P1", new ItemStack(Items.bone), 1000);
            bloco(2, Y + 2, 20, Blocks.hopper, 0); IInventory h = (IInventory) w.getTileEntity(2, Y + 2, 20); h.setInventorySlotContents(0, new ItemStack(Blocks.cobblestone, 40)); h.setInventorySlotContents(1, new ItemStack(Items.bone, 20)); h.setInventorySlotContents(2, new ItemStack(Items.rotten_flesh, 15)); diz("funil montado, rede tem pedregulho " + tem(new ItemStack(Blocks.cobblestone)));
            bloco(14, Y, 20, TerminalMod.networkAntenna, 0); });
        p(900, () -> { IInventory h = (IInventory) w.getTileEntity(2, Y + 2, 20); int resta = 0; for (int i = 0; i < h.getSizeInventory(); i++) if (h.getStackInSlot(i) != null) resta += h.getStackInSlot(i).stackSize; diz("sobrou no funil " + resta);
            ok("funil: pedregulho", 50L, tem(new ItemStack(Blocks.cobblestone))); ok("funil: osso", 1020L, tem(new ItemStack(Items.bone))); ok("funil: carne", 15L, tem(new ItemStack(Items.rotten_flesh))); ok("funil vazio", 0, resta); });
        p(5, () -> { bloco(0, Y, 26, Blocks.chest, 2); TileEntityChest c = (TileEntityChest) w.getTileEntity(0, Y, 26); io.github.miguelsilvaporto.sccport.transfer.TransferSettings s = new io.github.miguelsilvaporto.sccport.transfer.TransferSettings(); s.setMode(io.github.miguelsilvaporto.sccport.transfer.TransferMode.EXPORT); s.exportList().setFilter(0, new ItemStack(Blocks.cobblestone)); s.exportList().setFilter(1, new ItemStack(Items.arrow));
            io.github.miguelsilvaporto.sccport.transfer.TransferEngine t = new io.github.miguelsilvaporto.sccport.transfer.TransferEngine(s, io.github.miguelsilvaporto.sccport.transfer.TransferTier.SINGULARITY); List<IInventory> net = new ArrayList<IInventory>(); for (ConnectorRef r : vista("P1").storages()) net.add(new io.github.miguelsilvaporto.sccport.block.ConnectorInventory(r));
            for (int k = 0; k < 20; k++) t.work(net, c, 1, false); int pedra = 0, flecha = 0; for (int i = 0; i < 27; i++) { ItemStack q = c.getStackInSlot(i); if (q == null) continue; if (q.getItem() == Items.arrow) flecha += q.stackSize; else pedra += q.stackSize; }
            ok("exportar: pedregulho inteiro", 50L, pedra + tem(new ItemStack(Blocks.cobblestone))); ok("exportar: flecha inteira", 20L, flecha + tem(new ItemStack(Items.arrow))); ok("exportar chegou no bau", "50 20", pedra + " " + flecha); ok("exportar nao mexeu no osso", 1020L, tem(new ItemStack(Items.bone))); });
        p(5, () -> { TileEntity a = w.getTileEntity(14, Y, 20); if (!(a instanceof TileEntityNetworkAntenna)) { falhas++; diz("ERRADO sem antena " + a); return; } net.minecraft.nbt.NBTTagCompound n = new net.minecraft.nbt.NBTTagCompound(); a.writeToNBT(n); diz("antena nbt " + n);
            n.setInteger("range", 3); n.setBoolean("dimensional", true); a.readFromNBT(n); int dentro = ((TileEntityNetworkAntenna) a).rangeState().rangeUpgrades(); diz("melhorias na antena " + dentro + " dimensional " + ((TileEntityNetworkAntenna) a).rangeState().dimensional());
            f.inventory.setInventorySlotContents(f.inventory.currentItem, new ItemStack(Items.diamond_pickaxe)); f.capabilities.isCreativeMode = false; f.theItemInWorldManager.setGameType(net.minecraft.world.WorldSettings.GameType.SURVIVAL); boolean q = f.theItemInWorldManager.tryHarvestBlock(14, Y, 20); int solto = 0, bl = 0, dim = 0; for (Object e : w.loadedEntityList) if (e instanceof net.minecraft.entity.item.EntityItem) { ItemStack s = ((net.minecraft.entity.item.EntityItem) e).getEntityItem(); if (s.getItem() == TierItems.RANGE_UPGRADE) solto += s.stackSize; else if (s.getItem() == TierItems.DIMENSIONAL_UPGRADE) dim += s.stackSize; else if (s.getItem() == Item.getItemFromBlock(TerminalMod.networkAntenna)) bl += s.stackSize; }
            ok("antena quebrada " + q + ": melhorias no chao", dentro, solto); ok("melhorias entraram", 3, dentro); ok("melhoria dimensional no chao", 1, dim); ok("uma antena no chao", 1, bl); });
        p(5, () -> { bloco(16, Y, 20, TerminalMod.wirelessTransmitter, 0); TileEntity a = w.getTileEntity(16, Y, 20); net.minecraft.nbt.NBTTagCompound n = new net.minecraft.nbt.NBTTagCompound(); a.writeToNBT(n); diz("transmissor nbt " + n); n.setInteger("range", 2); n.setInteger("rangeUpgrades", 2); a.readFromNBT(n); int dentro = ((TileEntityWirelessTransmitter) a).rangeUpgrades(); for (Object e : new ArrayList<Object>(w.loadedEntityList)) if (e instanceof net.minecraft.entity.item.EntityItem) ((net.minecraft.entity.Entity) e).setDead(); boolean q = f.theItemInWorldManager.tryHarvestBlock(16, Y, 20); int solto = 0; for (Object e : w.loadedEntityList) if (e instanceof net.minecraft.entity.item.EntityItem && !((net.minecraft.entity.Entity) e).isDead) { ItemStack s = ((net.minecraft.entity.item.EntityItem) e).getEntityItem(); if (s.getItem() == TierItems.RANGE_UPGRADE) solto += s.stackSize; }
            ok("transmissor quebrado " + q + ": melhorias no chao", dentro, solto); ok("transmissor tinha melhorias", 2, dentro); });
        p(5, () -> { poe("P1", espada(), 1); ItemStack alvo = null; Map<ItemKey, Long> tem = new LinkedHashMap<ItemKey, Long>(vista("P1").list()); CraftRecipe r = CraftRecipe.of(new ItemStack(Items.stick, 7), Ingredient.of(new ItemStack(Items.diamond_sword))); final CraftRecipe so = r; CraftPlan c = CraftPlanner.plan(new ItemStack(Items.stick), 7L, tem, new RecipeSource() { @Override public List<CraftRecipe> recipesFor(ItemKey k) { return ItemKey.of(new ItemStack(Items.stick)).equals(k) ? Collections.singletonList(so) : Collections.<CraftRecipe>emptyList(); } }); ok("espada encantada nao vira ingrediente", false, c.isPossible()); });
        p(1, () -> { diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown(); });
    }
    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++; if (tick < 60) return; if (w != null) { w.resetUpdateEntityTick(); } if (w != null && tick % 40 == 0) carrega();
        if (passo < obra.size()) { obra.get(passo++).run(); if (passo == obra.size()) { diz("mapa montado: " + passo + " partes"); espera = tick; } return; }
        int k = passo - obra.size(); if (k >= prova.size()) return;
        if (tick - espera < pausa.get(k)) return; espera = tick; passo++; prova.get(k).run();
    }
}
