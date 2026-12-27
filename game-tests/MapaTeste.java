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

/** Review tool, never committed: builds the test map square by square and tries it. */
@Mod(modid = "scc_prova_mapa", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class MapaTeste {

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
    static void poe(String nome, ItemStack q, long n) { if (q == null) return; NetworkView v = vista(nome); while (n > 0) { ItemStack k = q.copy(); k.stackSize = (int) Math.min(n, Math.max(1, q.getMaxStackSize())); int vai = k.stackSize; ItemStack s = v.insert(k, false); int foi = vai - (s == null ? 0 : s.stackSize); if (foi <= 0) { diz("nao coube " + q.getDisplayName()); return; } n -= foi; } }
    static ItemStack ore(String n) { List<ItemStack> l = OreDictionary.getOres(n, false); if (l.isEmpty()) { diz("sem ore " + n); return null; } ItemStack q = l.get(0).copy(); for (ItemStack k : l) { String id = String.valueOf(Item.itemRegistry.getNameForObject(k.getItem())); if (id.startsWith("gregtech:")) { q = k.copy(); break; } } if (q.getItemDamage() == OreDictionary.WILDCARD_VALUE) q.setItemDamage(0); q.stackSize = 1; return q; }
    static ItemStack gt(String n) { try { Object e = Class.forName("gregtech.api.enums.ItemList").getField(n).get(null); if (!Boolean.TRUE.equals(e.getClass().getMethod("hasBeenSet").invoke(e))) return null; return (ItemStack) e.getClass().getMethod("get", long.class, Object[].class).invoke(e, 1L, new Object[0]); } catch (Throwable t) { diz("sem item GT " + n + " " + t); return null; } }
    static Object chama(Object o, String n, Object... a) throws Exception { for (Method m : o.getClass().getMethods()) if (m.getName().equals(n) && m.getParameterTypes().length == a.length) { m.setAccessible(true); return m.invoke(o, a); } throw new NoSuchMethodException(n); }
    static TileEntity poeGt(ItemStack q, int x, int y, int z) { if (q == null) return null; ((ItemBlock) q.getItem()).placeBlockAt(q.copy(), f, w, x, y, z, 1, 0.5F, 0.5F, 0.5F, 0); return w.getTileEntity(x, y, z); }
    static ItemStack gerador() { try { Object[] l = (Object[]) Class.forName("gregtech.api.GregTechAPI").getField("METATILEENTITIES").get(null); for (int i = 0; i < l.length; i++) if (l[i] != null && l[i].getClass().getSimpleName().equals("MTEDebugPowerGenerator")) return new ItemStack((Block) Class.forName("gregtech.api.GregTechAPI").getField("sBlockMachines").get(null), 1, i); } catch (Throwable t) { diz("ERRADO gerador " + t); } return null; }
    /** Power line under the machines: test generator at the west end, one thick tin cable below every machine. */
    static void linhaGt(int x, int z, int n) {
        try { TileEntity g = poeGt(gerador(), x - 1, Y, z); Object m = chama(g, "getMetaTileEntity"); for (String[] c : new String[][] { { "voltage", "32" }, { "amperage", "64" } }) { Field k = m.getClass().getDeclaredField(c[0]); k.setAccessible(true); k.setInt(m, Integer.parseInt(c[1])); } Field k = m.getClass().getDeclaredField("isProducing"); k.setAccessible(true); k.setBoolean(m, true);
            for (int i = 0; i < n; i++) poeGt(ore("cableGt16Tin"), x + i, Y, z);
        } catch (Throwable t) { falhas++; diz("ERRADO linha de energia " + t); }
    }
    static void ligaGt(int x, int z, int n) { try { for (int i = 0; i < n; i++) { Object m = chama(w.getTileEntity(x + i, Y, z), "getMetaTileEntity"); chama(m, "connect", ForgeDirection.WEST); if (i < n - 1) chama(m, "connect", ForgeDirection.EAST); TileEntity c = w.getTileEntity(x + i, Y + 1, z); if (c != null) chama(m, "connect", ForgeDirection.UP); } } catch (Throwable t) { falhas++; diz("ERRADO ligar cabos " + t); } }
    /** Machines in a row with a Processing Calculator behind each; the network cable runs behind them. */
    static void fabrica(String nome, int x, int z, SccTier nivel, String... maquinas) {
        linhaGt(x, z, maquinas.length * 2); for (int i = 0; i < maquinas.length * 2; i++) bloco(x + i, Y + 1, z + 2, SccPort.cable, 1);
        for (int i = 0; i < maquinas.length; i++) { ItemStack q = gt("Machine_LV_" + maquinas[i]); if (q == null) { diz("ERRADO sem maquina " + maquinas[i]); falhas++; continue; } TileEntity t = poeGt(q, x + i * 2, Y + 1, z); try { chama(t, "setFrontFacing", ForgeDirection.NORTH); } catch (Throwable e) { diz("frente " + e); } bloco(x + i * 2, Y + 1, z + 1, SccPort.processingCalculators[nivel.ordinal()], BlockProcessingCalculator.metadata(2, false)); }
        ligaGt(x, z, maquinas.length * 2);
    }
    static final String[] METAIS = { "Iron", "Copper", "Tin", "Steel", "Gold", "Silver", "Lead", "Nickel", "Zinc", "Aluminium", "Bronze", "Brass", "RedAlloy", "Electrum", "WroughtIron", "Rubber", "AnnealedCopper", "Cupronickel", "StainlessSteel" };
    static void material(String nome, int n) {
        for (String m : METAIS) poe(nome, ore("ingot" + m), n); for (String m : new String[] { "Redstone", "Sulfur", "Coal", "Glass", "RawRubber", "Carbon", "Silicon", "Glowstone", "Clay", "Ash", "Copper", "Iron", "Tin", "Stone", "Wood" }) poe(nome, ore("dust" + m), n);
        for (Object o : new Object[] { Blocks.log, Blocks.cobblestone, Blocks.stone, Blocks.sand, Blocks.gravel, Blocks.clay, Blocks.dirt, Blocks.glass, Blocks.wool, Items.redstone, Items.coal, Items.flint, Items.string, Items.paper, Items.reeds, Items.slime_ball, Items.diamond, Items.emerald, Items.quartz, Items.glowstone_dust, Items.ender_pearl, Items.blaze_rod, Items.leather, Items.clay_ball }) poe(nome, o instanceof Block ? new ItemStack((Block) o) : new ItemStack((Item) o), n);
        Item resina = GT_resina(); if (resina != null) poe(nome, new ItemStack(resina), n);
        int[] p = redes.get(nome); TileEntity t = w.getTileEntity(p[0] + 3, Y + 1, p[1]); if (t instanceof net.minecraftforge.fluids.IFluidHandler) for (String l : new String[] { "water", "lava", "molten.rubber", "molten.redstone", "molten.tin", "creosote" }) { net.minecraftforge.fluids.Fluid q = net.minecraftforge.fluids.FluidRegistry.getFluid(l); if (q != null) ((net.minecraftforge.fluids.IFluidHandler) t).fill(ForgeDirection.UP, new net.minecraftforge.fluids.FluidStack(q, 1000000), true); }
    }
    static Item GT_resina() { return (Item) Item.itemRegistry.getObject("IC2:itemHarz"); }
    static void ferramentas(String nome) { try { Object g = Class.forName("gregtech.common.items.MetaGeneratedTool01").getField("INSTANCE").get(null); Class<?> mats = Class.forName("gregtech.api.enums.Materials"); Object aco = mats.getField("Steel").get(null); for (int id : new int[] { 10, 12, 16, 18, 20, 22, 26, 32, 34, 46 }) for (Method m : g.getClass().getMethods()) if (m.getName().equals("getToolWithStats") && m.getParameterTypes().length == 5) { poe(nome, (ItemStack) m.invoke(g, id, 1, aco, aco, null), 1); break; } } catch (Throwable t) { diz("ferramentas " + t); } }
    static void bau(int x, int z, Object... coisas) { bloco(x, Y, z, Blocks.chest, 2); IInventory v = (IInventory) w.getTileEntity(x, Y, z); int i = 0; for (Object o : coisas) if (o != null && i < 27) v.setInventorySlotContents(i++, o instanceof ItemStack ? ((ItemStack) o).copy() : o instanceof Block ? new ItemStack((Block) o, 64) : new ItemStack((Item) o, ((Item) o).getItemStackLimit())); }
    static void grande(int x, int y, int z, BlockGreatCrafter b, boolean completo) { int r = Multiblock.reach(b.size()), h = Multiblock.pillarHeight(b.size()); if (completo) { for (int a = -r; a <= r; a++) for (int c = -r; c <= r; c++) if (a != 0 || c != 0) bloco(x + a, y, z + c, CrafterBlocks.LATTICE, 0); for (int a = -r; a <= r; a += r * 2) for (int c = -r; c <= r; c += r * 2) for (int k = 1; k <= h; k++) bloco(x + a, y + k, z + c, CrafterBlocks.SPIRE, 0); } bloco(x, y, z, b, 0); }
    static ItemStack equipado(Item i, int n) { ItemStack q = new ItemStack(i); StellarGear.setTier(q, n); StellarGear.setEnergy(q, Integer.MAX_VALUE); return q; }
    static Object[] nossos(String regra) { List<ItemStack> l = new ArrayList<ItemStack>(); for (Object o : Item.itemRegistry) { String n = String.valueOf(Item.itemRegistry.getNameForObject(o)); if (n.matches("scc_(?!prova)[a-z]+:.*(" + regra + ").*")) l.add(new ItemStack((Item) o, Math.min(16, ((Item) o).getItemStackLimit()))); } return l.toArray(); }
    static Block parede() { for (Object o : Block.blockRegistry) if (String.valueOf(Block.blockRegistry.getNameForObject(o)).endsWith(":wall_processing_calculator")) return (Block) o; diz("ERRADO sem processing de parede"); falhas++; return null; }
    static void receitasDe(String item) { ItemStack a = gt(item); if (a == null) return; int n = 0; Map<String, Integer> k = new TreeMap<String, Integer>(); for (Object o : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) { ItemStack r = ((net.minecraft.item.crafting.IRecipe) o).getRecipeOutput(); if (r != null && r.getItem() == a.getItem() && r.getItemDamage() == a.getItemDamage()) { n++; String c = o.getClass().getSimpleName(); k.put(c, k.containsKey(c) ? k.get(c) + 1 : 1); } } List<CraftRecipe> l = RecipePreparer.current().recipesFor(ItemKey.of(a)); diz("RECEITAS " + item + " " + a.getDisplayName() + " " + Item.itemRegistry.getNameForObject(a.getItem()) + "/" + a.getItemDamage() + " nbt " + a.stackTagCompound + ": na mesa do jogo " + n + " " + k + ", na nossa lista " + (l == null ? 0 : l.size())); }
    static Block mod(String n) { Block b = Block.getBlockFromName(n); if (b == null || b == Blocks.air) { diz("sem bloco " + n); return null; } return b; }

    // ---------------------------------------------------------------- the squares

    static void o(String nome, Runnable r) { obra.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO quadrado " + nome + " " + t); t.printStackTrace(); } }); }
    static void p(int depois, Runnable r) { prova.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO prova " + t); t.printStackTrace(); } }); pausa.add(depois); }

    static void monta() {
        SccTier[] ts = SccTier.values();
        o("chao", () -> { w = MinecraftServer.getServer().worldServerForDimension(0); f = FakePlayerFactory.getMinecraft(w); carrega(); w.setWorldTime(6000); GameRules g = w.getGameRules(); g.setOrCreateGameRule("doMobSpawning", "false"); g.setOrCreateGameRule("doDaylightCycle", "false"); g.setOrCreateGameRule("keepInventory", "true"); g.setOrCreateGameRule("doFireTick", "false"); g.setOrCreateGameRule("mobGriefing", "false"); w.getWorldInfo().setRaining(false); w.setSpawnLocation(-6, Y, -6); placa(-6, Y, -4, "MAPA DE TESTES", "SCC no GTNH", "letra = fileira", "numero = coluna"); });
        o("A1", () -> { int[] q = quadro("A1", "Rede basica", "terminal e", "fabricacao"); rede("A1", q[0] + 6, q[1] + 9, 7); material("A1", 256); });
        o("A2", () -> { int[] q = quadro("A2", "Paineis e", "monitores"); rede("A2", q[0] + 3, q[1] + 9, 13); material("A2", 64); int x = q[0] + 3, z = q[1] + 9; usa(new ItemStack(TerminalMod.wallTerminal), x + 7, Y, z, 2); usa(new ItemStack(TerminalMod.wallCraftingTerminal), x + 8, Y, z, 2); usa(new ItemStack(TerminalMod.storageMonitor), x + 9, Y, z, 2); usa(new ItemStack(TerminalMod.craftingMonitor), x + 10, Y, z, 2); usa(new ItemStack(TerminalMod.calculatorMonitor), x + 11, Y, z, 2); });
        o("A3", () -> { int[] q = quadro("A3", "Sem fio", "antena e par", "de radio"); rede("A3", q[0] + 2, q[1] + 6, 8); material("A3", 64); int x = q[0] + 2, z = q[1] + 6; bloco(x + 6, Y + 1, z, TerminalMod.networkAntenna, 0); bloco(x + 7, Y + 1, z, TerminalMod.wirelessTransmitter, 0); bloco(x + 12, Y, z + 7, SccPort.cable, 1); bloco(x + 12, Y + 1, z + 7, TerminalMod.wirelessReceiver, 0); bloco(x + 13, Y, z + 7, SccPort.storageTerminal, 2); bau(x + 1, z + 7, nossos("wireless.*terminal")); });
        o("A4", () -> { int[] q = quadro("A4", "Cofres: item", "liquido energia", "6 niveis"); rede("A4", q[0] + 2, q[1] + 9, 15); for (int t = 0; t < 6; t++) for (int k = 0; k < 3; k++) bloco(q[0] + 9 + t, Y + 1 + k, q[1] + 9, VaultStorage.block(VaultKind.values()[k], StorageTier.values()[t]), 0); material("A4", 64); });
        o("A5", () -> { int[] q = quadro("A5", "Energia GregTech", "cabo liga no", "controlador"); int x = q[0] + 5, z = q[1] + 9; linhaGt(x, z, 4); bloco(x + 1, Y + 1, z, SccPort.calculatorController, 0); bloco(x + 3, Y + 1, z, VaultStorage.block(VaultKind.ENERGY, StorageTier.BLUE_GIANT), 0); ligaGt(x, z, 4); placa(x + 1, Y, z - 2, "controlador", "vazio: deve", "encher sozinho"); });
        o("A6", () -> { int[] q = quadro("A6", "Blocos de luz", "e decoracao"); int i = 0; for (Object b : Block.blockRegistry) { String n = String.valueOf(Block.blockRegistry.getNameForObject(b)); if (n.startsWith("scc_") && n.contains("starlight")) { bloco(q[0] + 2 + (i % 8) * 2, Y, q[1] + 6 + (i / 8) * 3, (Block) b, 0); i++; } } });

        o("B1", () -> { int[] q = quadro("B1", "Fabricadores", "6 niveis"); rede("B1", q[0] + 2, q[1] + 9, 14); material("B1", 512); for (int t = 0; t < 6; t++) bloco(q[0] + 9 + t, Y + 1, q[1] + 9, CrafterBlocks.CALCULATION.get(SccTier.values()[t]), 0); });
        o("B2", () -> { int[] q = quadro("B2", "Fabricador", "Grande montado", "3x3"); rede("B2", q[0] + 2, q[1] + 9, 10); material("B2", 512); grande(q[0] + 13, Y, q[1] + 9, CrafterBlocks.BIG.get(SccTier.BASIC), true); });
        o("B3", () -> { int[] q = quadro("B3", "Fabricador", "Enorme montado", "5x5"); rede("B3", q[0] + 1, q[1] + 9, 10); material("B3", 512); grande(q[0] + 13, Y, q[1] + 9, CrafterBlocks.HUGE.get(SccTier.BASIC), true); });
        o("B4", () -> { int[] q = quadro("B4", "MONTE VOCE", "nucleos prontos", "segure a peca"); grande(q[0] + 5, Y, q[1] + 11, CrafterBlocks.BIG.get(SccTier.BASIC), false); grande(q[0] + 13, Y, q[1] + 11, CrafterBlocks.HUGE.get(SccTier.BASIC), false); bau(q[0] + 9, q[1] + 3, CrafterBlocks.LATTICE, CrafterBlocks.SPIRE, CrafterBlocks.BIG.get(SccTier.BASIC), CrafterBlocks.HUGE.get(SccTier.BASIC)); });
        o("B5", () -> { int[] q = quadro("B5", "Forja Estelar", "montada, com", "materiais"); int x = q[0] + 9, z = q[1] + 10; for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a != 0 || b != 0) bloco(x + a, Y, z + b, ForgeBlocks.STAR_FORGE_FRAME, 0); for (int[] c : StarForgeRules.CORNERS) bloco(x + c[0], Y + 1, z + c[1], ForgeBlocks.FOCUS_PYLON, 0); bloco(x, Y, z, ForgeBlocks.STAR_FORGE, 0); rede("B5", x - 8, z, 7); material("B5", 64); int k = 0; List<Object> m = new ArrayList<Object>(); for (ForgeRecipe r : ForgeRecipes.forging()) { ItemStack a = new ItemStack(r.input().sampleItem(), 16), b = new ItemStack(r.matter().sampleItem(), 64); if (k++ < 13) { m.add(a); m.add(b); } } bau(q[0] + 14, q[1] + 3, m.toArray()); });
        o("B6", () -> { int[] q = quadro("B6", "Bigorna Estelar", "melhorias e", "modulos"); bloco(q[0] + 9, Y, q[1] + 9, ForgeBlocks.STAR_ANVIL, 0); bau(q[0] + 3, q[1] + 5, equipado(Gear.BLADE, 0), equipado(Gear.DRILL, 0), equipado(Gear.BOW, 0), equipado(Gear.SHIELD, 0), equipado(Gear.EXO_HELMET, 0), equipado(Gear.EXO_CHEST, 0), equipado(Gear.EXO_LEGS, 0), equipado(Gear.EXO_BOOTS, 0)); bau(q[0] + 6, q[1] + 5, nossos("star_core")); bau(q[0] + 12, q[1] + 5, nossos("stellar_module")); bau(q[0] + 15, q[1] + 5, nossos("design|upgrade")); });

        o("C1", () -> { int[] q = quadro("C1", "Processing", "com fornalhas", "6 niveis"); rede("C1", q[0] + 2, q[1] + 9, 15); material("C1", 128); for (int t = 0; t < 6; t++) { int x = q[0] + 9 + t; if (t % 2 != 0) continue; bloco(x, Y + 1, q[1] + 9, SccPort.processingCalculators[t], BlockProcessingCalculator.metadata(2, false)); bloco(x, Y + 1, q[1] + 8, Blocks.furnace, 2); IInventory v = (IInventory) w.getTileEntity(x, Y + 1, q[1] + 8); v.setInventorySlotContents(1, new ItemStack(Items.coal, 64)); } });
        o("C2", () -> { int[] q = quadro("C2", "Maquinas LV 1", "metal"); rede("C2", q[0] + 1, q[1] + 12, 17); material("C2", 256); fabrica("C2", q[0] + 2, q[1] + 9, SccTier.BASIC, "Bender", "Wiremill", "Lathe", "Extruder", "Cutter", "Hammer", "Macerator", "Polarizer"); liga(q[0] + 1, q[1] + 12, q[1] + 11); });
        o("C3", () -> { int[] q = quadro("C3", "Maquinas LV 2", "quimica e", "montagem"); rede("C3", q[0] + 1, q[1] + 12, 17); material("C3", 256); fabrica("C3", q[0] + 2, q[1] + 9, SccTier.BASIC, "Assembler", "AlloySmelter", "ChemicalReactor", "FluidSolidifier", "Extractor", "Mixer", "Compressor", "E_Furnace"); liga(q[0] + 1, q[1] + 12, q[1] + 11); });
        o("C4", () -> { int[] q = quadro("C4", "Maquinas LV 3", "minerio e", "separacao"); rede("C4", q[0] + 1, q[1] + 12, 17); material("C4", 256); fabrica("C4", q[0] + 2, q[1] + 9, SccTier.BASIC, "Centrifuge", "Electrolyzer", "OreWasher", "ThermalCentrifuge", "ChemicalBath", "Press", "Canner", "CircuitAssembler"); liga(q[0] + 1, q[1] + 12, q[1] + 11); });
        o("C5", () -> { int[] q = quadro("C5", "UMA POR VEZ", "2 calculadoras", "1 maquina"); rede("C5", q[0] + 1, q[1] + 12, 9); material("C5", 256); fabrica("C5", q[0] + 3, q[1] + 9, SccTier.BASIC, "Bender"); bloco(q[0] + 4, Y + 1, q[1] + 9, SccPort.processingCalculators[0], BlockProcessingCalculator.metadata(4, false)); bloco(q[0] + 4, Y + 1, q[1] + 10, SccPort.cable, 1); liga(q[0] + 3, q[1] + 12, q[1] + 11); });
        o("C6", () -> { int[] q = quadro("C6", "Processing", "de parede"); rede("C6", q[0] + 2, q[1] + 9, 15); material("C6", 128); for (int t = 0; t < 3; t++) { int x = q[0] + 10 + t * 2; bloco(x, Y, q[1] + 7, Blocks.furnace, 2); Block b = parede(); if (b != null) bloco(x, Y, q[1] + 8, b, BlockProcessingCalculator.metadata(2, false)); } });

        o("D1", () -> { int[] q = quadro("D1", "Transferencia", "6 niveis"); rede("D1", q[0] + 1, q[1] + 9, 17); material("D1", 128); for (int t = 0; t < 6; t++) { int x = q[0] + 8 + t * 2 - (t > 4 ? 1 : 0); if (x > q[0] + 17) continue; bloco(x, Y, q[1] + 8, SccPort.transferCalculators[t], BlockTransferCalculator.metadata(2, false)); bau(x, q[1] + 7, Blocks.dirt, Items.iron_ingot); } });
        o("D2", () -> { int[] q = quadro("D2", "Interface e", "Solicitador"); rede("D2", q[0] + 3, q[1] + 9, 11); material("D2", 256); bloco(q[0] + 10, Y + 1, q[1] + 9, PartsMod.blockInterface, 0); bloco(q[0] + 12, Y + 1, q[1] + 9, PartsMod.blockRequester, 0); });
        o("D3", () -> { int[] q = quadro("D3", "Redstone:", "emissor e", "barramento"); rede("D3", q[0] + 3, q[1] + 9, 12); material("D3", 64); bloco(q[0] + 10, Y + 1, q[1] + 9, PartsMod.blockRedstoneEmitter, 2); bloco(q[0] + 10, Y + 1, q[1] + 8, Blocks.redstone_lamp, 0); bloco(q[0] + 15, Y, q[1] + 9, PartsMod.blockToggleBus, 0); bloco(q[0] + 16, Y, q[1] + 9, SccPort.storageTerminal, 2); });
        o("D4", () -> { int[] q = quadro("D4", "Construtor e", "destruidor"); rede("D4", q[0] + 3, q[1] + 9, 12); material("D4", 128); bloco(q[0] + 10, Y, q[1] + 8, PartsMod.blockConstructor, 2); bloco(q[0] + 13, Y, q[1] + 8, PartsMod.blockDestructor, 2); });
        o("D5", () -> { int[] q = quadro("D5", "Coletor de", "itens do chao"); rede("D5", q[0] + 3, q[1] + 9, 9); material("D5", 64); bloco(q[0] + 11, Y + 1, q[1] + 9, PartsMod.blockItemCollector, 0); });
        o("D6", () -> { int[] q = quadro("D6", "Ferramentas", "e cartoes"); bau(q[0] + 5, q[1] + 8, nossos("wrench|network_tool|settings_card|brush")); bau(q[0] + 9, q[1] + 8, nossos("module")); bau(q[0] + 13, q[1] + 8, nossos("card|survey|chart|lens")); });

        o("E1", () -> { int[] q = quadro("E1", "Colheita do Ceu", "6 lentes no", "bau"); rede("E1", q[0] + 2, q[1] + 9, 8); int x = q[0] + 9, z = q[1] + 9; bloco(x, Y + 1, z, Sky.SKY_HARVESTER, 0); bloco(x, Y + 2, z, Sky.HARVESTER_MAST, 0); bloco(x, Y + 3, z, Sky.HARVESTER_MAST, 0); ((IInventory) w.getTileEntity(x, Y + 1, z)).setInventorySlotContents(0, new ItemStack(Sky.lens(SccTier.SINGULARITY))); bau(q[0] + 14, z - 4, nossos("lens")); });
        o("E2", () -> { int[] q = quadro("E2", "MONTE VOCE", "colheita e forja", "segure a peca"); bloco(q[0] + 5, Y, q[1] + 11, Sky.SKY_HARVESTER, 0); bloco(q[0] + 13, Y, q[1] + 11, ForgeBlocks.STAR_FORGE, 0); bau(q[0] + 9, q[1] + 3, Sky.SKY_HARVESTER, Sky.HARVESTER_MAST, ForgeBlocks.STAR_FORGE, ForgeBlocks.STAR_FORGE_FRAME, ForgeBlocks.FOCUS_PYLON); });
        o("E3", () -> { int[] q = quadro("E3", "Pedreira", "campo de pedra", "para minerar"); rede("E3", q[0] + 1, q[1] + 15, 8); for (int a = 8; a < 17; a++) for (int b = 4; b < 13; b++) for (int k = 0; k < 4; k++) bloco(q[0] + a, Y + k, q[1] + b, (a * 7 + b * 3 + k) % 9 == 0 ? Blocks.iron_ore : (a + b * 5 + k) % 17 == 0 ? Blocks.diamond_ore : Blocks.stone, 0); bloco(q[0] + 7, Y + 1, q[1] + 15, Sky.STAR_QUARRIES[3], 0); bau(q[0] + 3, q[1] + 6, nossos("quarry.*card|card")); });
        o("E4", () -> { int[] q = quadro("E4", "Armas e", "armaduras prontas"); Item[] g = { Gear.BLADE, Gear.DRILL, Gear.BOW, Gear.SHIELD, Gear.EXO_HELMET, Gear.EXO_CHEST, Gear.EXO_LEGS, Gear.EXO_BOOTS }; for (int n = 0; n < 6; n++) { Object[] c = new Object[8]; for (int i = 0; i < 8; i++) c[i] = equipado(g[i], n); bau(q[0] + 2 + n * 3, q[1] + 8, c); placa(q[0] + 2 + n * 3, Y, q[1] + 7, "nivel " + n); } });
        o("E5", () -> { int[] q = quadro("E5", "Encantar e", "minerar GregTech"); bloco(q[0] + 5, Y, q[1] + 9, Blocks.enchanting_table, 0); bloco(q[0] + 7, Y, q[1] + 9, Blocks.anvil, 0); List<Object> l = new ArrayList<Object>(); for (net.minecraft.enchantment.Enchantment e : net.minecraft.enchantment.Enchantment.enchantmentsList) if (e != null && l.size() < 27) l.add(Items.enchanted_book.getEnchantedItemStack(new net.minecraft.enchantment.EnchantmentData(e, e.getMaxLevel()))); bau(q[0] + 9, q[1] + 9, l.toArray()); bau(q[0] + 12, q[1] + 9, equipado(Gear.DRILL, 5), equipado(Gear.BLADE, 5), equipado(Gear.BOW, 5)); });
        o("E6", () -> { int[] q = quadro("E6", "Livre", "para seus testes"); rede("E6", q[0] + 6, q[1] + 9, 7); material("E6", 256); });

        String[][] cofres = { { "F1", "Gavetas", "StorageDrawers:fullDrawers1", "StorageDrawers:fullDrawers2", "StorageDrawers:fullDrawers4", "StorageDrawers:controller" }, { "F2", "Barris e baus", "JABBA:barrel", "IronChest:BlockIronChest", "minecraft:chest", "minecraft:trapped_chest" }, { "F3", "Applied", "appliedenergistics2:tile.BlockChest", "appliedenergistics2:tile.BlockDrive", "appliedenergistics2:tile.BlockInterface", "appliedenergistics2:tile.BlockCreativeEnergyCell" }, { "F5", "Outros mods", "ExtraUtilities:filing", "Avaritia:Infinity_Chest", "OpenBlocks:tank", "Railcraft:machine.beta" } };
        for (String[] c : cofres) o(c[0], () -> { int[] q = quadro(c[0], "Compatibilidade", c[1]); rede(c[0], q[0] + 1, q[1] + 9, 17); material(c[0], 64); for (int i = 2; i < c.length; i++) { Block b = mod(c[i]); int x = q[0] + 5 + i * 2; if (b == null) continue; bloco(x, Y, q[1] + 7, b, 2); usa(new ItemStack(SccPort.storageConnector), x, Y, q[1] + 9, 2); } });
        o("F4", () -> { int[] q = quadro("F4", "Compatibilidade", "GregTech: baus", "e tanques"); rede("F4", q[0] + 1, q[1] + 9, 17); material("F4", 64); String[] n = { "Super_Chest_LV", "Quantum_Chest_LV", "Super_Tank_LV", "Quantum_Tank_LV" }; for (int i = 0; i < 4; i++) { int x = q[0] + 9 + i * 2; if (poeGt(gt(n[i]), x, Y, q[1] + 7) != null) usa(new ItemStack(SccPort.storageConnector), x, Y, q[1] + 9, 2); } });
        o("F6", () -> { int[] q = quadro("F6", "Compatibilidade", "fornalhas e IC2"); rede("F6", q[0] + 1, q[1] + 9, 17); material("F6", 64); });

        // three workshops for the circuit
        o("G1", () -> { int[] q = quadro("G1", "CIRCUITO A MAO", "so fabricador", "sem ferramentas"); rede("G1", q[0] + 3, q[1] + 9, 9); material("G1", 2048); bloco(q[0] + 9, Y + 1, q[1] + 9, CrafterBlocks.CALCULATION.get(SccTier.BASIC), 0); });
        o("G2", () -> { int[] q = quadro("G2", "CIRCUITO", "com maquinas LV", "todas"); rede("G2", q[0] + 1, q[1] + 15, 17); material("G2", 2048); fabrica("G2", q[0] + 2, q[1] + 6, SccTier.BASIC, "Bender", "Wiremill", "Lathe", "Extruder", "Cutter", "Hammer", "Assembler", "AlloySmelter"); fabrica("G2", q[0] + 2, q[1] + 11, SccTier.BASIC, "ChemicalReactor", "FluidSolidifier", "Extractor", "Mixer", "Macerator", "Compressor", "CircuitAssembler", "E_Furnace"); liga(q[0] + 1, q[1] + 15, q[1] + 8); bloco(q[0] + 9, Y + 1, q[1] + 15, CrafterBlocks.CALCULATION.get(SccTier.BASIC), 0); });
        o("G3", () -> { int[] q = quadro("G3", "CIRCUITO", "faltam maquinas", "e ferramentas"); rede("G3", q[0] + 1, q[1] + 12, 17); material("G3", 2048); fabrica("G3", q[0] + 2, q[1] + 9, SccTier.BASIC, "Bender", "Assembler", "AlloySmelter"); liga(q[0] + 1, q[1] + 12, q[1] + 11); bloco(q[0] + 9, Y + 1, q[1] + 12, CrafterBlocks.CALCULATION.get(SccTier.BASIC), 0); });
        o("G4", () -> { int[] q = quadro("G4", "FABRICA GRANDE", "peca qualquer", "receita aqui"); rede("G4", q[0] + 1, q[1] + 15, 17); material("G4", 100000); ferramentas("G4"); fabrica("G4", q[0] + 2, q[1] + 6, SccTier.SINGULARITY, "Bender", "Wiremill", "Lathe", "Extruder", "Cutter", "Hammer", "Assembler", "AlloySmelter"); fabrica("G4", q[0] + 2, q[1] + 11, SccTier.SINGULARITY, "ChemicalReactor", "FluidSolidifier", "Extractor", "Mixer", "Macerator", "Compressor", "CircuitAssembler", "E_Furnace"); liga(q[0] + 1, q[1] + 15, q[1] + 8); for (int i = 9; i < 13; i++) bloco(q[0] + i, Y + 1, q[1] + 15, CrafterBlocks.CALCULATION.get(SccTier.SINGULARITY), 0); });

        // ------------------------------------------------------------ checks
        p(200, () -> { for (String n : redes.keySet()) { energia(redes.get(n)[0], redes.get(n)[1]); NetworkView v = vista(n); int tipos = v.list().size(); if (v.nodeCount() < 6 || tipos == 0 && !n.equals("E1") && !n.equals("E3")) { falhas++; diz("ERRADO rede " + n + " nos " + v.nodeCount() + " tipos " + tipos); } else diz("CERTO rede " + n + " nos " + v.nodeCount() + " armazenamentos " + v.storages().size() + " tipos " + tipos); } });
        p(20, () -> { int bons = 0; for (Object o : w.loadedTileEntityList) { if (o instanceof TileEntityProcessingCalculator) { TileEntityProcessingCalculator c = (TileEntityProcessingCalculator) o; MachineTarget m = c.machineInFront(); if (m == null) { falhas++; diz("ERRADO processing sem maquina em " + onde(c) + " na frente " + c.targetBlockName()); } else bons++; } if (o instanceof TileEntityGreatCrafter) { TileEntityGreatCrafter c = (TileEntityGreatCrafter) o; diz("fabricador grande em " + onde(c) + " nome " + c.getBlockType().getUnlocalizedName() + " estado " + c.status() + " meta " + c.getBlockMetadata()); } if (o instanceof TileEntityStarForge) diz("forja em " + onde((TileEntity) o) + " montada " + ((TileEntityStarForge) o).isFormed()); if (o instanceof TileEntitySkyHarvester) diz("colheita em " + onde((TileEntity) o) + " montada " + ((TileEntitySkyHarvester) o).core().formed() + " estado " + ((TileEntitySkyHarvester) o).core().status()); if (o instanceof TileEntityCalculatorController && onde((TileEntity) o).startsWith("A5")) diz("controlador do A5 tem " + ((TileEntityCalculatorController) o).getEnergyStored() + " FE pelo cabo"); } diz("processing com maquina: " + bons); });
        p(20, () -> { for (Object o : w.loadedTileEntityList) if (o.getClass().getSimpleName().equals("BaseMetaTileEntity")) try { Object m = chama(o, "getMetaTileEntity"); if (m != null && m.getClass().getSimpleName().startsWith("MTEBasic")) { long eu = ((Number) chama(o, "getStoredEU")).longValue(); if (eu <= 0) { falhas++; diz("ERRADO maquina sem energia em " + onde((TileEntity) o) + " " + m.getClass().getSimpleName()); } } } catch (Throwable t) { } });
        p(5, () -> { for (String c : new String[] { "Circuit_Primitive", "Circuit_Basic", "Circuit_BasicElectronic", "Circuit_Integrated_Good", "Circuit_Board_Coated", "Circuit_Board_Coated_Basic", "Electric_Motor_LV" }) receitasDe(c); });
        for (String n : new String[] { "G1", "G2", "G3", "G4" }) for (String c : new String[] { "Circuit_Primitive", "Circuit_Basic", "Circuit_BasicElectronic" }) p(5, () -> plano(n, c));
        p(1, () -> { diz("FIM falhas=" + falhas); });
        p(1, () -> { try { MinecraftServer.getServer().getConfigurationManager().saveAllPlayerData(); w.saveAllChunks(true, null); } catch (Throwable t) { diz("ERRADO salvar " + t); } MinecraftServer.getServer().initiateShutdown(); });
    }
    /** Joins the network row with the cable behind the machines. */
    static void liga(int x, int zRede, int zMaq) { for (int z = Math.min(zRede, zMaq); z <= Math.max(zRede, zMaq); z++) { bloco(x, Y + 2, z, SccPort.cable, 1); } bloco(x, Y + 1, zMaq, SccPort.cable, 1); for (int z = zMaq; z < zRede; z++) if (w.isAirBlock(x, Y + 1, z)) bloco(x, Y + 1, z, SccPort.cable, 1); for (int z = zMaq; z <= zRede; z++) if (w.getBlock(x, Y + 2, z) == SccPort.cable) w.setBlockToAir(x, Y + 2, z); if (zMaq + 1 < zRede || true) { for (int z = zMaq; z <= zRede - 1; z++) bloco(x, Y + 1, z, SccPort.cable, 1); bloco(x, Y, zRede - 1, SccPort.cable, 1); } }
    static String onde(TileEntity t) { return "" + (char) ('A' + Math.floorDiv(t.zCoord, PASSO)) + (Math.floorDiv(t.xCoord, PASSO) + 1) + "(" + t.xCoord + " " + t.yCoord + " " + t.zCoord + ")"; }
    static String nome(ItemKey k) { try { return k.toStack(1).getDisplayName(); } catch (Throwable t) { return String.valueOf(k); } }
    static FluidStore liquidos(NetworkView v) { try { Object n = Class.forName("io.github.miguelsilvaporto.sccport.fluid.NetworkFluids").getConstructor(NetworkView.class).newInstance(v); for (Method m : Class.forName("io.github.miguelsilvaporto.sccport.order.NetworkFluidStore").getDeclaredMethods()) if (m.getName().equals("snapshot")) { m.setAccessible(true); return (FluidStore) m.invoke(null, n); } } catch (Throwable t) { falhas++; diz("ERRADO liquidos " + t); } return FluidStore.empty(); }
    static CraftPlan plano(String rede, String item) {
        ItemStack alvo = gt(item); if (alvo == null) return null; RecipePreparer pr = RecipePreparer.current(); if (pr == null || OrderKeys.stateKey(pr) != null) { falhas++; diz("ERRADO receitas nao prontas"); return null; }
        NetworkView v = vista(rede); NetworkMachines.Info m = NetworkMachines.scan(w, v); Map<ItemKey, Long> tem = new LinkedHashMap<ItemKey, Long>(v.list()); long i = System.nanoTime();
        CraftPlan c = OrderPlanning.planCraft(alvo, 1, tem, m.source(pr), liquidos(v), FluidOption.AUTO, tem, m.heldTools()); long ms = (System.nanoTime() - i) / 1000000L;
        diz("PLANO " + rede + " " + item + " (" + alvo.getDisplayName() + "): possivel " + c.isPossible() + " problema " + c.getProblem() + " em " + ms + " ms, maquinas vistas " + m.machineTypes().size());
        for (CraftStep s : c.getSteps()) { StringBuilder b = new StringBuilder(); for (Map.Entry<ItemKey, Long> e : s.getItemsUsed().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); diz("   " + s.getTimes() + "x -> " + s.getRecipe().getOutputCount() + " " + nome(s.getRecipe().getOutputKey()) + " [" + (s.getRecipe().isMachineRecipe() ? s.getRecipe().getMachineType() : "mesa") + "] usa " + b + (s.getToolUses().isEmpty() ? "" : " ferramentas " + s.getToolUses().size())); }
        StringBuilder b = new StringBuilder(); for (Map.Entry<ItemKey, Long> e : c.getItemsTaken().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); diz("   tira do armazem: " + b); b.setLength(0); for (Map.Entry<ItemKey, Long> e : c.getMissingItems().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); if (b.length() > 0) diz("   FALTA: " + b); return c;
    }

    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++; if (tick < 60) return; if (w != null && tick % 40 == 0) carrega();
        if (passo < obra.size()) { obra.get(passo++).run(); if (passo == obra.size()) { diz("mapa montado: " + passo + " partes"); espera = tick; } return; }
        int k = passo - obra.size(); if (k >= prova.size()) return;
        if (k == 3 && falhas < 100000 && (RecipePreparer.current() == null || OrderKeys.stateKey(RecipePreparer.current()) != null) && tick - espera < 6000) return;
        if (tick - espera < pausa.get(k)) return; espera = tick; passo++; prova.get(k).run();
    }
}
