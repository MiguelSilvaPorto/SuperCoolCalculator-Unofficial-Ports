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
import io.github.miguelsilvaporto.sccport.distributor.*;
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
public class ProvaQuebrador {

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
    static ItemStack ore(String n) { List<ItemStack> l = OreDictionary.getOres(n, false); if (l.isEmpty()) { diz("sem ore " + n); return null; } ItemStack q = l.get(0).copy(); for (ItemStack k : l) { String id = String.valueOf(Item.itemRegistry.getNameForObject(k.getItem())); if (id.startsWith("gregtech:")) { q = k.copy(); break; } } if (q.getItemDamage() == OreDictionary.WILDCARD_VALUE) q.setItemDamage(0); q.stackSize = 1; return q; }
    static ItemStack gt(String n) { try { Object e = Class.forName("gregtech.api.enums.ItemList").getField(n).get(null); if (!Boolean.TRUE.equals(e.getClass().getMethod("hasBeenSet").invoke(e))) return null; return (ItemStack) e.getClass().getMethod("get", long.class, Object[].class).invoke(e, 1L, new Object[0]); } catch (Throwable t) { diz("sem item GT " + n + " " + t); return null; } }
    static Object chama(Object o, String n, Object... a) throws Exception { for (Method m : o.getClass().getMethods()) if (m.getName().equals(n) && m.getParameterTypes().length == a.length) { m.setAccessible(true); return m.invoke(o, a); } throw new NoSuchMethodException(n); }
    static TileEntity poeGt(ItemStack q, int x, int y, int z) { if (q == null) return null; ((ItemBlock) q.getItem()).placeBlockAt(q.copy(), f, w, x, y, z, 1, 0.5F, 0.5F, 0.5F, 0); return w.getTileEntity(x, y, z); }
    static ItemStack gerador() { try { Object[] l = (Object[]) Class.forName("gregtech.api.GregTechAPI").getField("METATILEENTITIES").get(null); for (int i = 0; i < l.length; i++) if (l[i] != null && l[i].getClass().getSimpleName().equals("MTEDebugPowerGenerator")) return new ItemStack((Block) Class.forName("gregtech.api.GregTechAPI").getField("sBlockMachines").get(null), 1, i); } catch (Throwable t) { diz("ERRADO gerador " + t); } return null; }
    /** Power line under the machines: test generator at the west end, one thick tin cable below every machine. */
    /** One endless source right under every machine: a cable row starved the machines at its middle. */
    static void fonte(int x, int y, int z) { try { TileEntity g = poeGt(gerador(), x, y, z); Object m = chama(g, "getMetaTileEntity"); for (String[] c : new String[][] { { "voltage", "32" }, { "amperage", "64" } }) { Field k = m.getClass().getDeclaredField(c[0]); k.setAccessible(true); k.setInt(m, Integer.parseInt(c[1])); } Field k = m.getClass().getDeclaredField("isProducing"); k.setAccessible(true); k.setBoolean(m, true); chama(g, "setFrontFacing", ForgeDirection.DOWN); } catch (Throwable t) { falhas++; diz("ERRADO fonte " + t); } }
    static void linhaGt(int x, int z, int n) {
        if (n > 4) { for (int i = 0; i < n; i++) fonte(x + i, Y, z); return; }
        try { for (int ponta : new int[] { x - 1, x + n }) { TileEntity g = poeGt(gerador(), ponta, Y, z); Object m = chama(g, "getMetaTileEntity"); for (String[] c : new String[][] { { "voltage", "32" }, { "amperage", "64" } }) { Field k = m.getClass().getDeclaredField(c[0]); k.setAccessible(true); k.setInt(m, Integer.parseInt(c[1])); } Field k = m.getClass().getDeclaredField("isProducing"); k.setAccessible(true); k.setBoolean(m, true); }
            for (int i = 0; i < n; i++) poeGt(ore("cableGt16Tin"), x + i, Y, z);
            if (n > 10) { TileEntity g = poeGt(gerador(), x + n / 2, CHAO, z); Object m = chama(g, "getMetaTileEntity"); for (String[] c : new String[][] { { "voltage", "32" }, { "amperage", "64" } }) { Field k = m.getClass().getDeclaredField(c[0]); k.setAccessible(true); k.setInt(m, Integer.parseInt(c[1])); } Field k = m.getClass().getDeclaredField("isProducing"); k.setAccessible(true); k.setBoolean(m, true); }
        } catch (Throwable t) { falhas++; diz("ERRADO linha de energia " + t); }
    }
    static void ligaGt(int x, int z, int n) { if (n > 4) return; try { for (int i = 0; i < n; i++) { Object m = chama(w.getTileEntity(x + i, Y, z), "getMetaTileEntity"); chama(m, "connect", ForgeDirection.WEST); chama(m, "connect", ForgeDirection.EAST); if (n > 10 && i == n / 2) chama(m, "connect", ForgeDirection.DOWN); TileEntity c = w.getTileEntity(x + i, Y + 1, z); if (c != null) chama(m, "connect", ForgeDirection.UP); } } catch (Throwable t) { falhas++; diz("ERRADO ligar cabos " + t); } }
    /** Machines in a row with a Processing Calculator behind each; the network cable runs behind them. */
    static void fabrica(String nome, int x, int z, SccTier nivel, String... maquinas) {
        linhaGt(x, z, maquinas.length * 2); for (int i = 0; i < maquinas.length * 2; i++) bloco(x + i, Y + 1, z + 2, SccPort.cable, 1);
        for (int i = 0; i < maquinas.length; i++) { ItemStack q = gt("Machine_LV_" + maquinas[i]); if (q == null) { diz("ERRADO sem maquina " + maquinas[i]); falhas++; continue; } TileEntity t = poeGt(q, x + i * 2, Y + 1, z); try { chama(t, "setFrontFacing", ForgeDirection.NORTH); } catch (Throwable e) { diz("frente " + e); } bloco(x + i * 2, Y + 1, z + 1, SccPort.processingCalculators[nivel.ordinal()], BlockProcessingCalculator.metadata(2, false)); }
        ligaGt(x, z, maquinas.length * 2);
    }
    static final String[] METAIS = { "Iron", "Copper", "Tin", "Steel", "Gold", "Silver", "Lead", "Nickel", "Zinc", "Aluminium", "Bronze", "Brass", "RedAlloy", "Electrum", "Rubber", "AnnealedCopper", "Cupronickel", "StainlessSteel" };
    static void material(String nome, int n) {
        for (String m : METAIS) poe(nome, ore("ingot" + m), n); for (String m : new String[] { "Redstone", "Sulfur", "Coal", "Glass", "RawRubber", "Carbon", "Silicon", "Glowstone", "Clay", "Ash", "Copper", "Iron", "Tin", "Stone", "Wood" }) poe(nome, ore("dust" + m), n);
        for (Object o : new Object[] { Blocks.log, Blocks.cobblestone, Blocks.stone, Blocks.sand, Blocks.gravel, Blocks.clay, Blocks.dirt, Blocks.glass, Blocks.wool, Items.redstone, Items.coal, Items.flint, Items.string, Items.paper, Items.reeds, Items.slime_ball, Items.diamond, Items.emerald, Items.quartz, Items.glowstone_dust, Items.ender_pearl, Items.blaze_rod, Items.leather, Items.clay_ball }) poe(nome, o instanceof Block ? new ItemStack((Block) o) : new ItemStack((Item) o), n);
        Item resina = GT_resina(); if (resina != null) poe(nome, new ItemStack(resina), n);
        int[] p = redes.get(nome); TileEntity t = w.getTileEntity(p[0] + 3, Y + 1, p[1]); if (t instanceof net.minecraftforge.fluids.IFluidHandler) for (String l : new String[] { "water", "lava", "molten.rubber", "molten.redstone", "molten.tin", "creosote" }) { net.minecraftforge.fluids.Fluid q = net.minecraftforge.fluids.FluidRegistry.getFluid(l); if (q != null) ((net.minecraftforge.fluids.IFluidHandler) t).fill(ForgeDirection.UP, new net.minecraftforge.fluids.FluidStack(q, 2000000000), true); }
    }
    static Item GT_resina() { return (Item) Item.itemRegistry.getObject("IC2:itemHarz"); }
    static void ferramentas(String nome) { try { Object g = Class.forName("gregtech.common.items.MetaGeneratedTool01").getField("INSTANCE").get(null); Class<?> mats = Class.forName("gregtech.api.enums.Materials"); Object aco = mats.getField("Steel").get(null); for (int id : new int[] { 10, 12, 16, 18, 20, 22, 26, 32, 34, 46 }) for (Method m : g.getClass().getMethods()) if (m.getName().equals("getToolWithStats") && m.getParameterTypes().length == 5) { poe(nome, (ItemStack) m.invoke(g, id, 1, aco, aco, null), 1); break; } } catch (Throwable t) { diz("ferramentas " + t); } }
    static void bau(int x, int z, Object... coisas) { bloco(x, Y, z, Blocks.chest, 2); IInventory v = (IInventory) w.getTileEntity(x, Y, z); int i = 0; for (Object o : coisas) if (o != null && i < 27) v.setInventorySlotContents(i++, o instanceof ItemStack ? ((ItemStack) o).copy() : o instanceof Block ? new ItemStack((Block) o, 64) : new ItemStack((Item) o, ((Item) o).getItemStackLimit())); }
    static void grande(int x, int y, int z, BlockGreatCrafter b, boolean completo) { int r = Multiblock.reach(b.size()), h = Multiblock.pillarHeight(b.size()); if (completo) { for (int a = -r; a <= r; a++) for (int c = -r; c <= r; c++) if (a != 0 || c != 0) bloco(x + a, y, z + c, CrafterBlocks.LATTICE, 0); for (int a = -r; a <= r; a += r * 2) for (int c = -r; c <= r; c += r * 2) for (int k = 1; k <= h; k++) bloco(x + a, y + k, z + c, CrafterBlocks.SPIRE, 0); } bloco(x, y, z, b, 0); }
    static ItemStack equipado(Item i, int n) { ItemStack q = new ItemStack(i); StellarGear.setTier(q, n); StellarGear.setEnergy(q, Integer.MAX_VALUE); return q; }
    static Object[] nossos(String regra) { List<ItemStack> l = new ArrayList<ItemStack>(); for (Object o : Item.itemRegistry) { String n = String.valueOf(Item.itemRegistry.getNameForObject(o)); if (n.matches("scc_(?!prova)[a-z]+:.*(" + regra + ").*")) l.add(new ItemStack((Item) o, Math.min(16, ((Item) o).getItemStackLimit()))); } return l.toArray(); }
    static Block parede() { for (Object o : Block.blockRegistry) if (String.valueOf(Block.blockRegistry.getNameForObject(o)).endsWith(":wall_processing_calculator")) return (Block) o; diz("ERRADO sem processing de parede"); falhas++; return null; }
    static void receitasDe(String item) { ItemStack a = gt(item); if (a == null) return; int n = 0; Map<String, Integer> k = new TreeMap<String, Integer>(); for (Object o : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) { ItemStack r = ((net.minecraft.item.crafting.IRecipe) o).getRecipeOutput(); if (r != null && r.getItem() == a.getItem() && r.getItemDamage() == a.getItemDamage()) { n++; String c = o.getClass().getSimpleName(); k.put(c, k.containsKey(c) ? k.get(c) + 1 : 1); } } List<CraftRecipe> l = RecipePreparer.current().recipesFor(ItemKey.of(a)); diz("RECEITAS " + item + " " + a.getDisplayName() + " " + Item.itemRegistry.getNameForObject(a.getItem()) + "/" + a.getItemDamage() + " nbt " + a.stackTagCompound + ": na mesa do jogo " + n + " " + k + ", na nossa lista " + (l == null ? 0 : l.size())); }
    static final Map<String, List<ItemStack>> circuitos = new LinkedHashMap<String, List<ItemStack>>();
    static void achaCircuitos() { for (String o : new String[] { "circuitPrimitive", "circuitBasic" }) { List<ItemStack> l = new ArrayList<ItemStack>(); for (ItemStack a : OreDictionary.getOres(o, false)) { ItemStack q = a.copy(); q.stackSize = 1; if (q.getItemDamage() == OreDictionary.WILDCARD_VALUE) q.setItemDamage(0); int mesa = 0; for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) { ItemStack s = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput(); if (s != null && s.getItem() == q.getItem() && s.getItemDamage() == q.getItemDamage()) mesa++; } StringBuilder m = new StringBuilder(); try { Map<?, ?> mapas = (Map<?, ?>) Class.forName("gregtech.api.recipe.RecipeMap").getField("ALL_RECIPE_MAPS").get(null); for (Map.Entry<?, ?> e : mapas.entrySet()) { int n = 0; for (Object r : (Collection<?>) chama(e.getValue(), "getAllRecipes")) { ItemStack[] s = (ItemStack[]) r.getClass().getField("mOutputs").get(r); if (s != null) for (ItemStack k : s) if (k != null && k.getItem() == q.getItem() && k.getItemDamage() == q.getItemDamage()) { n++; break; } } if (n > 0) m.append(e.getKey()).append('=').append(n).append(' '); } } catch (Throwable t) { m.append(t); } diz("CIRCUITO " + o + " " + q.getDisplayName() + " " + Item.itemRegistry.getNameForObject(q.getItem()) + "/" + q.getItemDamage() + " mesa " + mesa + " maquinas " + m); if (mesa > 0 || m.length() > 0) l.add(q); } circuitos.put(o, l); } }
    // ------------------------------------------------------------ real orders
    static ProcessingOrderJob trabalho; static long antes, comecou; static ItemStack pedido; static int maior;
    static CraftPlan planeja(String rede, ItemStack alvo, int n) { NetworkView v = vista(rede); NetworkMachines.Info m = NetworkMachines.scan(w, v); Map<ItemKey, Long> tem = new LinkedHashMap<ItemKey, Long>(v.list()); return OrderPlanning.planCraft(alvo, n, tem, m.source(RecipePreparer.current()), liquidos(v), FluidOption.AUTO, tem, m.heldTools(), m.selectableCircuitTypes()); }
    static void pede(String rede, String oreNome, int n, int esperaTicks) {
        p(5, () -> { trabalho = null; pedido = ore(oreNome); if (pedido == null) return; antes = vista(rede).count(ItemKey.of(pedido)); CraftPlan c = planeja(rede, pedido, n); StringBuilder b = new StringBuilder(); for (CraftStep s : c.getSteps()) b.append(s.getTimes()).append("x ").append(nome(s.getRecipe().getOutputKey())).append(" [").append(s.getRecipe().isMachineRecipe() ? s.getRecipe().getMachineType() : "mesa").append("] "); diz("PEDIDO " + rede + " " + n + "x " + pedido.getDisplayName() + ": possivel " + c.isPossible() + " passos " + b); if (!c.isPossible()) { StringBuilder f = new StringBuilder(); for (Map.Entry<ItemKey, Long> e : c.getMissingItems().entrySet()) f.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); falhas++; diz("ERRADO nao da para pedir, " + c.getProblem() + " falta " + f); return; } int[] q = redes.get(rede); comecou = w.getTotalWorldTime(); trabalho = ProcessingOrders.start(w, q[0], Y, q[1], f, c); if (trabalho == null) diz("sem maquina no plano ou nao comecou"); });
        for (int k = 0; k < esperaTicks / 40; k++) p(40, () -> { if (trabalho != null && trabalho.isFinished() && comecou > 0) { diz("   terminou em " + (w.getTotalWorldTime() - comecou) + " tiques: " + trabalho.state()); comecou = 0; } else if (trabalho != null && !trabalho.isFinished() && ++maior % 5 == 1) dentro(rede); });
        p(20, () -> { if (trabalho == null) return; long veio = vista(rede).count(ItemKey.of(pedido)) - antes; ok("pedido " + rede + " " + oreNome + " chegou na rede", true, veio >= n); diz("   veio " + veio + ", estado " + trabalho.state() + " " + trabalho.message() + ", passo " + trabalho.stepIndex() + "/" + trabalho.steps().size()); if (!trabalho.isFinished()) ProcessingOrders.cancelAll(w); });
        p(60, () -> { });
    }
    static void dentro(String rede) {
        if (trabalho == null) return; StringBuilder b = new StringBuilder("   dentro: estado " + trabalho.state() + " motor " + trabalho.engine().status() + " ativo " + trabalho.engine().isActive() + " espera maquina " + trabalho.isWaitingForMachine() + " msg '" + trabalho.message() + "'"); int[] q = redes.get(rede); NetworkView v = vista(rede); b.append(" lugares ").append(NetworkMachines.machineSlots(w, v).size());
        for (Object o : w.loadedTileEntityList) { TileEntity t = (TileEntity) o; if (!onde(t).startsWith(rede) || !t.getClass().getSimpleName().equals("BaseMetaTileEntity")) continue; try { Object m = chama(t, "getMetaTileEntity"); if (!m.getClass().getSimpleName().startsWith("MTEBasic")) continue; IInventory i = (IInventory) m; StringBuilder s = new StringBuilder(); for (int k = 0; k < i.getSizeInventory(); k++) if (i.getStackInSlot(k) != null) s.append(k).append(':').append(i.getStackInSlot(k).stackSize).append('x').append(i.getStackInSlot(k).getDisplayName()).append(' '); int pr = ((Number) chama(m, "getProgresstime")).intValue(), mx = ((Number) chama(m, "maxProgresstime")).intValue(); if (s.length() > 0 || mx > 0) b.append(" | ").append(chama(m, "getLocalName")).append(" slots ").append(s).append("progresso ").append(pr).append('/').append(mx).append(" EU ").append(chama(t, "getStoredEU")).append(" pode ").append(chama(t, "isAllowedToWork")); } catch (Throwable e) { b.append(e); } }
        for (Object o : w.loadedTileEntityList) if (o instanceof TileEntityProcessingCalculator && onde((TileEntity) o).startsWith(rede)) { TileEntityProcessingCalculator c = (TileEntityProcessingCalculator) o; if (c.hasExternalTask() || c.isWorking()) b.append(" | calculadora ").append(onde(c)).append(" motor ").append(c.engine().status()); } diz(b.toString()); }
    // ------------------------------------------------------------ real recipes for the planner tests
    static final Map<ItemKey, Integer> nums = new LinkedHashMap<ItemKey, Integer>();
    static String limpo(Object o) { return String.valueOf(o).replace('\t', ' ').replace('\n', ' ').replace('\r', ' '); }
    static int num(ItemStack q) { ItemKey k = ItemKey.of(q); Integer n = nums.get(k); if (n == null) { n = nums.size(); nums.put(k, n); } return n; }
    static String lados(List<Ingredient> l) { StringBuilder b = new StringBuilder(); for (Ingredient i : l) { if (b.length() > 0) b.append(';'); boolean p = true; for (ItemStack a : i.getAccepted()) { if (!p) b.append('|'); p = false; b.append(num(a)).append('*').append(a.stackSize); } } return b.toString(); }
    static String fl(Map<?, Long> m) { StringBuilder b = new StringBuilder(); for (Map.Entry<?, Long> e : m.entrySet()) b.append(b.length() > 0 ? ";" : "").append(chamaQ(e.getKey(), "getName")).append('*').append(e.getValue()); return b.toString(); }
    static Object chamaQ(Object o, String n) { try { return o.getClass().getMethod(n).invoke(o); } catch (Throwable t) { return "?"; } }
    static void grava(String[] redesG) throws Exception {
        java.io.File d = new java.io.File("receitas-reais"); d.mkdirs(); java.io.Writer o = new java.io.OutputStreamWriter(new java.util.zip.GZIPOutputStream(new java.io.FileOutputStream(new java.io.File(d, "receitas.tsv.gz"))), "UTF-8"); int n = 0; Set<CraftRecipe> ja = Collections.newSetFromMap(new IdentityHashMap<CraftRecipe, Boolean>());
        RecipeSource base = RecipePreparer.current(); for (ItemKey k : new ArrayList<ItemKey>(base.outputKeys())) for (CraftRecipe r : base.recipesFor(k)) if (ja.add(r)) { o.write("mesa\t" + num(r.getOutput()) + "*" + r.getOutputCount() + "\t" + lados(r.getIngredients()) + "\t" + lados(r.getTools()) + "\t" + fl(r.getFluidInputs()) + "\t" + fl(r.getFluidOutputs()) + "\n"); n++; }
        Set<String> tipos = new TreeSet<String>(); for (String s : redesG) tipos.addAll(NetworkMachines.scan(w, vista(s)).machineTypes()); int g = 0;
        for (TaughtRecipe t : MachineRecipeSource.gregTechRecipes(tipos)) for (CraftRecipe r : MachineRecipeIndex.of(Collections.singletonList(t)).allRecipes()) { o.write(r.getMachineType() + "\t" + num(r.getOutput()) + "*" + r.getOutputCount() + "\t" + lados(r.getIngredients()) + "\t" + lados(r.getTools()) + "\t" + fl(r.getFluidInputs()) + "\t" + fl(r.getFluidOutputs()) + "\n"); g++; }
        o.close();
        java.io.Writer q = new java.io.OutputStreamWriter(new java.io.FileOutputStream(new java.io.File(d, "redes.tsv")), "UTF-8"); for (String s : redesG) { NetworkView v = vista(s); NetworkMachines.Info m = NetworkMachines.scan(w, v); q.write("rede\t" + s + "\nmaquinas\t" + m.machineTypes() + "\n"); for (ItemKey k : m.heldTools()) q.write("ferramenta na maquina\t" + num(k.toStack(1)) + "\n"); for (Map.Entry<ItemKey, Long> e : v.list().entrySet()) q.write("tem\t" + num(e.getKey().toStack(1)) + "\t" + e.getValue() + "\n"); } q.close();
        java.io.Writer i = new java.io.OutputStreamWriter(new java.io.FileOutputStream(new java.io.File(d, "itens.tsv")), "UTF-8"); int c = 0; for (Map.Entry<ItemKey, Integer> e : new ArrayList<Map.Entry<ItemKey, Integer>>(nums.entrySet())) { ItemStack a = e.getKey().toStack(1); String nm, ct = "", mx = ""; try { nm = a.getDisplayName(); } catch (Throwable t) { nm = "?"; } try { mx = a.getMaxDamage() + "/" + a.isItemStackDamageable() + "/" + a.getMaxStackSize(); ItemStack r = a.getItem().hasContainerItem(a) ? a.getItem().getContainerItem(a.copy()) : null; if (r != null) { ItemKey rk = ItemKey.of(r); ct = Item.itemRegistry.getNameForObject(r.getItem()) + "/" + r.getItemDamage() + " " + limpo(r.stackTagCompound); } } catch (Throwable t) { } i.write(e.getValue() + "\t" + Item.itemRegistry.getNameForObject(a.getItem()) + "\t" + a.getItemDamage() + "\t" + limpo(e.getKey().getTag()) + "\t" + limpo(nm) + "\t" + mx + "\t" + limpo(ct) + "\t" + a.getItem().getClass().getName() + "\n"); c++; } i.close();
        diz("GRAVADO receitas de mesa " + n + ", de maquina " + g + " " + tipos + ", itens " + c + " em " + d.getAbsolutePath());
    }
    static String liquidosDe(NetworkView v) { try { Object n = Class.forName("io.github.miguelsilvaporto.sccport.fluid.NetworkFluids").getConstructor(NetworkView.class).newInstance(v); StringBuilder b = new StringBuilder(); for (Map.Entry<?, ?> e : ((Map<?, ?>) chama(n, "list")).entrySet()) b.append(chamaQ(e.getKey(), "getName")).append(' ').append(e.getValue()).append(", "); return b.toString(); } catch (Throwable t) { return "" + t; } }
    static TileEntityStellarDistributor dist; static final List<TileEntity> maquinas = new ArrayList<TileEntity>(), baterias = new ArrayList<TileEntity>(); static boolean gasta; static long t0, vault0, inicio, cobrado0; static String nbt0; static final long[] gasto = new long[32], menor = new long[32], faltou = new long[32];
    static Object chamaF(Object o, String n) throws Exception { for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try { Field k = c.getDeclaredField(n); k.setAccessible(true); return k.get(o); } catch (NoSuchFieldException e) { } throw new NoSuchFieldException(n); }
    static long volt(TileEntity t) { try { return 8L << (2 * ((Number) chamaF(chama(t, "getMetaTileEntity"), "mTier")).intValue()); } catch (Throwable e) { return -1; } }
    static long carga(TileEntity t) { try { return ((Number) chama(t, "getStoredEU")).longValue(); } catch (Throwable e) { return -1; } }
    static long cofre() { return ((TileEntityEnergyVault) w.getTileEntity(4, Y + 1, 20)).fillUsed() + ((TileEntityCalculatorController) w.getTileEntity(5, Y + 1, 20)).getEnergyStored(); }
    static String estado() { StringBuilder b = new StringBuilder(); for (TileEntity t : baterias) { net.minecraft.nbt.NBTTagCompound n = new net.minecraft.nbt.NBTTagCompound(); t.writeToNBT(n); for (Object k : new TreeSet<Object>(n.func_150296_c())) if (String.valueOf(k).toLowerCase().contains("energy") || String.valueOf(k).toLowerCase().contains("power")) b.append(t.getClass().getSimpleName()).append(' ').append(k).append('=').append(n.getTag((String) k)).append("; "); } return b.toString(); }
    static void conta(String q) { StringBuilder b = new StringBuilder(q + ":"); for (TileEntity t : maquinas) try { b.append(" ").append(volt(t)).append("V=").append(carga(t)).append('/').append(chama(t, "getEUCapacity")); } catch (Throwable e) { b.append(e); } diz(b.toString()); }
    static String linha(Object r) { StringBuilder b = new StringBuilder(); for (Field k : r.getClass().getDeclaredFields()) if (!Modifier.isStatic(k.getModifiers())) try { k.setAccessible(true); b.append(k.getName()).append('=').append(k.get(r)).append(' '); } catch (Throwable e) { } return b.toString(); }
    static void queima() { for (int n = 0; n < maquinas.size(); n++) { TileEntity t = maquinas.get(n); long v = volt(t); try { if (carga(t) >= v && Boolean.TRUE.equals(chama(t, "decreaseStoredEnergyUnits", v, false))) gasto[n] += v; else faltou[n]++; } catch (Throwable e) { faltou[n]++; } long c = carga(t); if (gasto[n] == v || c < menor[n]) menor[n] = c; } }
    static Block mod(String n) { Block b = Block.getBlockFromName(n); if (b == null || b == Blocks.air) { diz("sem bloco " + n); return null; } return b; }

    // ---------------------------------------------------------------- the squares

    static void o(String nome, Runnable r) { obra.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO quadrado " + nome + " " + t); t.printStackTrace(); } }); }
    static void p(int depois, Runnable r) { prova.add(() -> { try { r.run(); } catch (Throwable t) { falhas++; diz("ERRADO prova " + t); t.printStackTrace(); } }); pausa.add(depois); }

    static final List<Object[]> casos = new ArrayList<Object[]>();
    static double media() { long s = 0; int n = 0; for (long l : MinecraftServer.getServer().tickTimeArray) { if (l > 0) { s += l; n++; } } return n == 0 ? 0 : Math.round(s / (double) n / 10000.0) / 100.0; }
    static ItemStack enc(Item i, int e, int l) { ItemStack q = new ItemStack(i); if (l > 0) q.addEnchantment(net.minecraft.enchantment.Enchantment.enchantmentsList[e], l); return q; }
    static ItemStack tinkers(String qual, int material) { try { Class<?> t = Class.forName("tconstruct.tools.TinkerTools"); Object b = Class.forName("tconstruct.library.crafting.ToolBuilder").getField("instance").get(null); ItemStack[] pe = new ItemStack[3]; String[] nomes = { "pickaxeHead", "toolRod", "binding" }; for (int i = 0; i < 3; i++) pe[i] = new ItemStack((Item) t.getField(nomes[i]).get(null), 1, material);
        ItemStack q = (ItemStack) b.getClass().getMethod("buildTool", ItemStack.class, ItemStack.class, ItemStack.class, String.class).invoke(b, pe[0], pe[1], pe[2], qual); diz("ferramenta Tinkers " + (q == null ? "nula" : q.getDisplayName() + " " + String.valueOf(q.getTagCompound()).replaceAll("(.{400}).*", "$1"))); return q; } catch (Throwable e) { diz("sem Tinkers " + e); return null; } }
    static ItemStack gtFerramenta(int id, long carga) { try { Object g = Class.forName("gregtech.common.items.MetaGeneratedTool01").getField("INSTANCE").get(null); Class<?> m = Class.forName("gregtech.api.enums.Materials"); Object aco = m.getField("Steel").get(null); ItemStack q = null; for (Method k : g.getClass().getMethods()) if (k.getName().equals("getToolWithStats") && k.getParameterTypes().length == 5) { q = (ItemStack) k.invoke(g, id, 1, aco, aco, carga > 0 ? new long[] { carga, 32L, 1L, -1L } : null); break; }
        if (carga > 0) for (Method k : g.getClass().getMethods()) if (k.getName().equals("setCharge") && k.getParameterTypes().length == 2) { k.invoke(g, q, carga); break; } diz("ferramenta GT " + id + " " + q.getDisplayName() + " " + q.getTagCompound()); return q; } catch (Throwable t) { diz("sem ferramenta GT " + t); return null; } }
    static io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator quebra(Object[] c) { int[] p = redes.get((String) c[0]); return (io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator) w.getTileEntity(p[0] + 8, Y + 1, p[1]); }
    static Map<String, Long> bauDe(Object[] c) { int[] p = redes.get((String) c[0]); Map<String, Long> m = new TreeMap<String, Long>(); TileEntity t = w.getTileEntity(p[0] + 8, Y + 2, p[1]); if (t instanceof TileEntityChest) { IInventory v = (IInventory) t; for (int i = 0; i < v.getSizeInventory(); i++) { ItemStack q = v.getStackInSlot(i); if (q != null) { String n = q.getDisplayName(); m.put(n, (m.containsKey(n) ? m.get(n) : 0L) + q.stackSize); } } } return m; }
    static void caso(String nome, int z, SccTier nivel, ItemStack ferramenta, ItemStack alvo, long quantos, boolean cofre) {
        o(nome, () -> { rede(nome, 0, z, 12); bloco(8, Y + 1, z, io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks.block(nivel), 0); if (cofre) bloco(8, Y + 2, z, VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY), 0); else bloco(8, Y + 2, z, Blocks.chest, 2);
            for (int r = 0; r < 40; r++) energia(0, z); if (ferramenta == null || alvo == null) { falhas++; diz("ERRADO " + nome + " sem ferramenta ou bloco"); return; } Object[] c = { nome, alvo, quantos, cofre }; casos.add(c); poe(nome, alvo, quantos);
            diz(nome + " " + nivel + " com " + ferramenta.getDisplayName() + " em " + quantos + "x " + alvo.getDisplayName() + ": na rede " + vista(nome).count(ItemKey.of(alvo))); quebra(c).setInventorySlotContents(0, ferramenta.copy()); ok(nome + " aceita o filtro", true, quebra(c).addFilter(alvo)); quebra(c).wake(); });
    }
    static void mostra(String quando) { diz("--- " + quando + ", tique medio " + media() + " ms"); for (Object[] c : casos) { io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator t = quebra(c); ItemStack k = t.tool(); String nome = (String) c[0]; ItemStack alvo = (ItemStack) c[1]; long resta = vista(nome).count(ItemKey.of(alvo));
        diz(nome + " estado " + t.status() + " " + t.refusal() + " " + t.refusalDetail() + " | por vez " + t.blocksPerOperation() + " fortuna extra " + t.bonusFortune() + " | quebrou " + t.brokenSinceLoad() + " sobrou " + resta + " | bau " + bauDe(c) + ((Boolean) c[3] ? " pedregulho na rede " + vista(nome).count(ItemKey.of(new ItemStack(Blocks.cobblestone))) : "") + " | ferramenta " + (k == null ? "sumiu" : "dano " + k.getItemDamage() + " nbt " + String.valueOf(k.getTagCompound())).replaceAll("(.{160}).*", "$1")); } }
    static long soma(Map<String, Long> m) { long s = 0; for (Long l : m.values()) s += l; return s; }
    static Object[] c(String n) { for (Object[] k : casos) if (k[0].equals(n)) return k; return null; }
    static long resta(String n) { return vista(n).count(ItemKey.of((ItemStack) c(n)[1])); }
    static void monta() {
        o("chao", () -> { w = MinecraftServer.getServer().worldServerForDimension(0); f = FakePlayerFactory.getMinecraft(w); carrega(); });
        caso("Q1", 10, SccTier.BASIC, new ItemStack(Items.iron_pickaxe), new ItemStack(Blocks.stone), 64, false);
        caso("Q2", 20, SccTier.BLUE_GIANT, enc(Items.diamond_pickaxe, 35, 3), new ItemStack(Blocks.diamond_ore), 400, false);
        caso("Q3", 30, SccTier.YELLOW_STAR, enc(Items.diamond_pickaxe, 33, 1), new ItemStack(Blocks.coal_ore), 200, false);
        caso("Q6", 60, SccTier.BASIC, new ItemStack(Items.wooden_pickaxe), new ItemStack(Blocks.diamond_ore), 16, false);
        caso("Q7", 70, SccTier.BASIC, new ItemStack(Items.iron_pickaxe), new ItemStack(Blocks.stone), 5000, false);
        obra.add(() -> { final ItemStack g = gtFerramenta(12, 0L), broca = gtFerramenta(100, 100000L); ItemStack ferro = null; for (ItemStack a : OreDictionary.getOres("oreIron", false)) if (String.valueOf(Item.itemRegistry.getNameForObject(a.getItem())).startsWith("gregtech:")) { ferro = a.copy(); break; } caso("Q4", 40, SccTier.RED_DWARF, g, new ItemStack(Blocks.stone), 300, false); caso("Q5", 50, SccTier.RED_DWARF, broca, ferro, 64, false); ItemStack pic = tinkers("Prova", 16); caso("Q9", 90, SccTier.RED_DWARF, pic, new ItemStack(Blocks.stone), 300, false); ItemStack gasta = tinkers("Gasta", 16); if (gasta != null) { net.minecraft.nbt.NBTTagCompound g2 = gasta.getTagCompound().getCompoundTag("InfiTool"); g2.setInteger("Damage", g2.getInteger("TotalDurability") - 10); } caso("Q10", 100, SccTier.RED_DWARF, gasta, new ItemStack(Blocks.stone), 300, false); ItemStack morta = tinkers("Quebrada", 16); if (morta != null) morta.getTagCompound().getCompoundTag("InfiTool").setBoolean("Broken", true); caso("Q11", 110, SccTier.RED_DWARF, morta, new ItemStack(Blocks.dirt), 50, false); caso("Q12", 120, SccTier.SINGULARITY, morta, new ItemStack(Blocks.dirt), 50, false); });
        p(10, () -> mostra("no comeco"));
        p(600, () -> { mostra("30 segundos depois"); });
        p(1200, () -> { mostra("90 segundos depois");
            ok("Q1 nada se perde", 64L, resta("Q1") + soma(bauDe(c("Q1")))); ok("Q1 gasto da picareta de ferro", (int) soma(bauDe(c("Q1"))), quebra(c("Q1")).tool() == null ? -1 : quebra(c("Q1")).tool().getItemDamage());
            long d = soma(bauDe(c("Q2"))), usado = 400 - resta("Q2"); diz("Q2 " + usado + " minerios deram " + d + " diamantes, media " + (usado == 0 ? 0 : d * 100 / usado / 100.0)); ok("Q2 fortuna rende mais que um por minerio", true, usado > 0 && d > usado * 3 / 2);
            ok("Q3 toque suave devolve o minerio", 200L, resta("Q3") + soma(bauDe(c("Q3")))); ok("Q3 so minerio no bau", 1, bauDe(c("Q3")).size());  ok("Q3 minerio passa todo para o bau", true, soma(bauDe(c("Q3"))) > 100); if (c("Q4") != null) { ok("Q4 trabalhou", true, soma(bauDe(c("Q4"))) > 20); ok("Q5 trabalhou", true, resta("Q5") < 50); } ok("Q9 picareta do Tinkers trabalhou", true, soma(bauDe(c("Q9"))) > 20); ok("Q9 nada se perde", 300L, resta("Q9") + soma(bauDe(c("Q9")))); ok("Q10 nada se perde", 300L, resta("Q10") + soma(bauDe(c("Q10")))); ok("Q10 picareta gasta continua la", true, quebra(c("Q10")).tool() != null); ok("Q10 parou quando a picareta acabou", true, soma(bauDe(c("Q10"))) >= 5 && soma(bauDe(c("Q10"))) <= 14); for (String n : new String[] { "Q11", "Q12" }) { ok(n + " picareta quebrada nao trabalha", "50 0 broken", resta(n) + " " + soma(bauDe(c(n))) + " " + quebra(c(n)).status()); ok(n + " picareta quebrada continua no lugar", true, quebra(c(n)).tool() != null); }
            if (c("Q4") != null) ok("Q4 picareta do GregTech", 300L, resta("Q4") + soma(bauDe(c("Q4")))); ok("Q6 picareta fraca nao gasta o minerio", "16 0", resta("Q6") + " " + soma(bauDe(c("Q6"))));
            io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator t = quebra(c("Q7")); ok("Q7 bau cheio ou picareta gasta nao perde nada", 5000L, resta("Q7") + soma(bauDe(c("Q7")))); });
        p(5, () -> { diz("tique antes dos bilhoes " + media() + " ms"); List<Runnable> guarda = new ArrayList<Runnable>(obra); caso("Q8", 80, SccTier.SINGULARITY, new ItemStack(Items.iron_pickaxe), new ItemStack(Blocks.stone), 2000000000L, true); obra.get(obra.size() - 1).run(); obra.clear(); obra.addAll(guarda); });
        p(200, () -> mostra("Singularidade 10 segundos"));
        p(200, () -> { mostra("Singularidade 20 segundos"); ok("Q8 nada se perde", 2000000000L, resta("Q8") + vista("Q8").count(ItemKey.of(new ItemStack(Blocks.cobblestone)))); ok("Q8 ferramenta nao gasta", 0, quebra(c("Q8")).tool().getItemDamage()); });
        p(1, () -> { diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown(); });
    }
    /** Joins the network row with the cable behind the machines. */
    static void liga(int x, int zRede, int zMaq) { for (int z = Math.min(zRede, zMaq); z <= Math.max(zRede, zMaq); z++) { bloco(x, Y + 2, z, SccPort.cable, 1); } bloco(x, Y + 1, zMaq, SccPort.cable, 1); for (int z = zMaq; z < zRede; z++) if (w.isAirBlock(x, Y + 1, z)) bloco(x, Y + 1, z, SccPort.cable, 1); for (int z = zMaq; z <= zRede; z++) if (w.getBlock(x, Y + 2, z) == SccPort.cable) w.setBlockToAir(x, Y + 2, z); if (zMaq + 1 < zRede || true) { for (int z = zMaq; z <= zRede - 1; z++) bloco(x, Y + 1, z, SccPort.cable, 1); bloco(x, Y, zRede - 1, SccPort.cable, 1); } }
    static String onde(TileEntity t) { return "" + (char) ('A' + Math.floorDiv(t.zCoord, PASSO)) + (Math.floorDiv(t.xCoord, PASSO) + 1) + "(" + t.xCoord + " " + t.yCoord + " " + t.zCoord + ")"; }
    static String nome(ItemKey k) { try { return k.toStack(1).getDisplayName(); } catch (Throwable t) { return String.valueOf(k); } }
    static FluidStore liquidos(NetworkView v) { try { Object n = Class.forName("io.github.miguelsilvaporto.sccport.fluid.NetworkFluids").getConstructor(NetworkView.class).newInstance(v); for (Method m : Class.forName("io.github.miguelsilvaporto.sccport.order.NetworkFluidStore").getDeclaredMethods()) if (m.getName().equals("snapshot")) { m.setAccessible(true); return (FluidStore) m.invoke(null, n); } } catch (Throwable t) { falhas++; diz("ERRADO liquidos " + t); } return FluidStore.empty(); }
    static CraftPlan plano(String rede, ItemStack alvo) {
        String item = ""; RecipePreparer pr = RecipePreparer.current(); if (pr == null || OrderKeys.stateKey(pr) != null) { falhas++; diz("ERRADO receitas nao prontas"); return null; }
        NetworkView v = vista(rede); NetworkMachines.Info m = NetworkMachines.scan(w, v); Map<ItemKey, Long> tem = new LinkedHashMap<ItemKey, Long>(v.list()); long i = System.nanoTime();
        CraftPlan c = OrderPlanning.planCraft(alvo, 1, tem, m.source(pr), liquidos(v), FluidOption.AUTO, tem, m.heldTools(), m.selectableCircuitTypes()); long ms = (System.nanoTime() - i) / 1000000L;
        diz("PLANO " + rede + " " + item + " (" + alvo.getDisplayName() + "): possivel " + c.isPossible() + " problema " + c.getProblem() + " em " + ms + " ms, maquinas vistas " + m.machineTypes().size());
        for (CraftStep s : c.getSteps()) { StringBuilder b = new StringBuilder(); for (Map.Entry<ItemKey, Long> e : s.getItemsUsed().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); diz("   " + s.getTimes() + "x -> " + s.getRecipe().getOutputCount() + " " + nome(s.getRecipe().getOutputKey()) + " [" + (s.getRecipe().isMachineRecipe() ? s.getRecipe().getMachineType() : "mesa") + "] usa " + b + (s.getToolUses().isEmpty() ? "" : " ferramentas " + s.getToolUses().size())); }
        StringBuilder b = new StringBuilder(); for (Map.Entry<ItemKey, Long> e : c.getItemsTaken().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); diz("   tira do armazem: " + b); b.setLength(0); for (Map.Entry<ItemKey, Long> e : c.getMissingItems().entrySet()) b.append(e.getValue()).append("x ").append(nome(e.getKey())).append(", "); if (b.length() > 0) diz("   FALTA: " + b); return c;
    }

    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++; if (tick < 60) return; if (w != null) { w.resetUpdateEntityTick(); if (gasta) queima(); } if (w != null && tick % 40 == 0) carrega();
        if (passo < obra.size()) { obra.get(passo++).run(); if (passo == obra.size()) { diz("mapa montado: " + passo + " partes"); espera = tick; } return; }
        int k = passo - obra.size(); if (k >= prova.size()) return;
        if (k == 3 && falhas < 100000 && (RecipePreparer.current() == null || OrderKeys.stateKey(RecipePreparer.current()) != null) && tick - espera < 6000) return;
        if (tick - espera < pausa.get(k)) return; espera = tick; passo++; prova.get(k).run();
    }
}
