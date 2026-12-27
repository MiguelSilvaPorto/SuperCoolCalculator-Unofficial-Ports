package io.github.miguelsilvaporto.sccport.vault;

import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.*;
import net.minecraftforge.fluids.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.*;
import io.github.miguelsilvaporto.sccport.storage.*;
import io.github.miguelsilvaporto.sccport.tier.*;

/** Review probe, never committed. */
@Mod(modid = "scc_prova_cofre", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaCofreTroca {

    static int tick, falhas, x, y = 180, z; static WorldServer w;
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object a, Object b) { boolean c = String.valueOf(a).equals(String.valueOf(b)); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + a + ", veio " + b); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }

    static NetworkView rede() { return NetworkCache.view(w, x, y, z); }
    static long total() { long n = 0; for (long v : rede().list().values()) n += v; return n; }
    static ItemStack solta() { ItemStack r = null; int n = 0; for (Object o : w.getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(x - 4, y - 4, z - 4, x + 6, y + 4, z + 4))) { if (((EntityItem) o).isDead) continue; r = ((EntityItem) o).getEntityItem(); n++; ((EntityItem) o).setDead(); } if (n != 1) diz("no chao " + n + " itens"); return r; }
    static void limpa() { w.setBlock(x + 1, y, z, Blocks.air); for (Object o : w.getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(x - 4, y - 4, z - 4, x + 6, y + 4, z + 4))) ((EntityItem) o).setDead(); }

    /** Saves the tile, throws it away and loads it from the bytes, as a restart does. */
    static void reinicia() throws Exception { TileEntity a = w.getTileEntity(x + 1, y, z); NBTTagCompound t = new NBTTagCompound(); a.writeToNBT(t); byte[] b = CompressedStreamTools.compress(t); NBTTagCompound u = CompressedStreamTools.func_152457_a(b, NBTSizeTracker.field_152451_a); TileEntity c = TileEntity.createAndLoadEntity(u); ok("carregou o mesmo tipo", a.getClass().getName(), c == null ? "nada" : c.getClass().getName()); w.setTileEntity(x + 1, y, z, c); NetworkCache.invalidate(w); }

    static void itens(StorageTier tier) throws Exception {
        limpa(); BlockVaultStorage b = VaultStorage.block(VaultKind.ITEM, tier); w.setBlock(x + 1, y, z, b, 0, 3); NetworkCache.invalidate(w); NetworkView v = rede(); long cap = ((TileEntityItemVault) w.getTileEntity(x + 1, y, z)).totalCapacity();
        ItemStack livro = new ItemStack(Items.written_book); livro.setTagInfo("title", new NBTTagString("teste")); Random r = new Random(5); List<ItemStack> tipos = new ArrayList<ItemStack>(); tipos.add(livro); tipos.add(new ItemStack(Items.diamond_sword, 1, 7)); for (Object o : Item.itemRegistry) if (tipos.size() < 500 && o instanceof Item && !((Item) o).getHasSubtypes() && r.nextInt(6) == 0) tipos.add(new ItemStack((Item) o)); if (cap > 0 && cap < 5000) tipos = tipos.subList(0, 60);
        Map<ItemKey, Long> certo = new HashMap<ItemKey, Long>(); long erros = 0; long t0 = System.nanoTime();
        for (int i = 0; i < 6000; i++) { ItemStack t = tipos.get(r.nextInt(tipos.size())).copy(); ItemKey k = ItemKey.of(t); long tem = certo.containsKey(k) ? certo.get(k) : 0; if (r.nextInt(3) > 0) { t.stackSize = 1 + r.nextInt(64); int q = t.stackSize; ItemStack so = rede().insert(t, false); certo.put(k, tem + q - (so == null ? 0 : so.stackSize)); } else { ItemStack sai = rede().extract(t, 1 + r.nextInt(64), false); certo.put(k, tem - (sai == null ? 0 : sai.stackSize)); } }
        long us = (System.nanoTime() - t0) / 6000000; for (Map.Entry<ItemKey, Long> e : certo.entrySet()) if (rede().count(e.getKey()) != e.getValue()) erros++; long soma = 0; for (long q : certo.values()) soma += q;
        ok("itens " + tier + " capacidade " + cap + " tipos " + tipos.size() + " (" + us + " us por movimento): tipos errados, total", "0 " + soma, erros + " " + total());
        reinicia(); ok("itens " + tier + ": depois de salvar e carregar", soma, total()); erros = 0; int doMod = 0; for (Map.Entry<ItemKey, Long> e : certo.entrySet()) if (rede().count(e.getKey()) != e.getValue()) { ItemStack a = e.getKey().toStack(1); ItemStack volta = ItemStack.loadItemStackFromNBT(a.writeToNBT(new NBTTagCompound())); ItemKey kb = volta == null ? null : ItemKey.of(volta); boolean sozinho = !e.getKey().equals(kb); if (sozinho) doMod++; else erros++; if (tier.ordinal() < 3) diz("mudou " + Item.itemRegistry.getNameForObject(a.getItem()) + ":" + a.getItemDamage() + " " + a.stackTagCompound + " -> no salvamento comum do jogo " + (volta == null ? "nada" : volta.getItemDamage() + " " + volta.stackTagCompound) + "; tinha " + e.getValue() + ", com a chave antiga " + rede().count(e.getKey()) + ", com a nova " + (kb == null ? -1 : rede().count(kb))); } ok("itens " + tier + ": tipos mudados por nos (pelo proprio mod do item: " + doMod + ")", 0, erros);
        w.func_147480_a(x + 1, y, z, true); ItemStack bloco = solta(); ok("itens " + tier + ": quebrar deixa um bloco so, com tudo dentro", soma, bloco == null ? -1 : VaultStorage.storedInItem(bloco)); if (bloco == null) return;
        FakePlayer fp = FakePlayerFactory.getMinecraft(w); w.setBlock(x + 1, y - 1, z, Blocks.stone); ((ItemBlock) bloco.getItem()).placeBlockAt(bloco, fp, w, x + 1, y, z, 1, 0.5F, 1F, 0.5F, 0); NetworkCache.invalidate(w); ok("itens " + tier + ": recolocado tem tudo", soma, total());
        if (tier.ordinal() < 5) { SccTier alvo = SccTier.values()[tier.ordinal() + 1]; Object f = TierUpgrades.class.getMethods(); ItemStack pedra = new ItemStack(TierItems.all().get(tier.ordinal())); fp.inventory.mainInventory[0] = pedra; fp.inventory.currentItem = 0; boolean usou = pedra.getItem().onItemUseFirst(pedra, fp, w, x + 1, y, z, 1, 0.5F, 0.5F, 0.5F) || pedra.getItem().onItemUse(pedra, fp, w, x + 1, y, z, 1, 0.5F, 0.5F, 0.5F); NetworkCache.invalidate(w); Block agora = w.getBlock(x + 1, y, z); ok("itens " + tier + ": melhorado para " + alvo + " sem perder nada", alvo + " " + soma, (agora instanceof BlockVaultStorage ? ((BlockVaultStorage) agora).tier() : agora) + " " + total()); }
    }

    static void cheio() throws Exception {
        limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC), 0, 3); NetworkCache.invalidate(w); long cap = ((TileEntityItemVault) w.getTileEntity(x + 1, y, z)).totalCapacity(), foi = 0; for (int i = 0; i < 100000; i++) { ItemStack so = rede().insert(new ItemStack(Blocks.stone, 64), false); int q = 64 - (so == null ? 0 : so.stackSize); foi += q; if (q == 0) break; } ok("basico cheio para na capacidade", cap, foi);
        limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.ITEM, StorageTier.values()[5]), 0, 3); NetworkCache.invalidate(w); TileEntityItemVault t = (TileEntityItemVault) w.getTileEntity(x + 1, y, z); ItemKey k = ItemKey.of(new ItemStack(Items.diamond)); long e = t.insertKey(k, 9000000000L, false); ok("9 bilhoes contados sem estourar", e, rede().count(k)); reinicia(); ok("9 bilhoes depois de salvar", e, rede().count(k));
        int n = 0; for (Object o : Item.itemRegistry) { if (n >= 5000) break; if (o instanceof Item) { ItemStack a = new ItemStack((Item) o); a.setTagInfo("n", new NBTTagInt(n++)); rede().insert(a, false); } } NBTTagCompound c = new NBTTagCompound(); w.getTileEntity(x + 1, y, z).writeToNBT(c); diz(n + " tipos com dados: " + CompressedStreamTools.compress(c).length / 1024 + " KB comprimido, pacote para o jogador " + (w.getTileEntity(x + 1, y, z).getDescriptionPacket() != null)); w.func_147480_a(x + 1, y, z, true); ItemStack b = solta(); diz("quebrado com " + n + " tipos: guardou " + (b == null ? -1 : VaultStorage.storedInItem(b)));
    }

    static void liquido() throws Exception {
        limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC), 0, 3); IFluidHandler h = (IFluidHandler) w.getTileEntity(x + 1, y, z); int a = h.fill(ForgeDirection.UP, new FluidStack(FluidRegistry.WATER, 5000), true), l = h.fill(ForgeDirection.UP, new FluidStack(FluidRegistry.LAVA, 3000), true); String antes = "agua " + a + " lava " + l; reinicia(); h = (IFluidHandler) w.getTileEntity(x + 1, y, z); FluidStack d = h.drain(ForgeDirection.UP, new FluidStack(FluidRegistry.WATER, 99999), true), f = h.drain(ForgeDirection.UP, new FluidStack(FluidRegistry.LAVA, 99999), true); ok("liquidos depois de salvar", antes, "agua " + (d == null ? 0 : d.amount) + " lava " + (f == null ? 0 : f.amount));
    }

    static boolean tem(Object o, String n) { try { return Class.forName(n).isInstance(o); } catch (Throwable t) { return false; } }
    static int rf(Object o, String m, Object... a) throws Exception { for (java.lang.reflect.Method q : o.getClass().getMethods()) if (q.getName().equals(m) && q.getParameterTypes().length == a.length && q.getParameterTypes()[0] == ForgeDirection.class && !q.isBridge()) return (Integer) q.invoke(o, a); throw new Exception("sem " + m); }
    static void energia() throws Exception {
        limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC), 0, 3); TileEntity t = w.getTileEntity(x + 1, y, z); ok("outros mods reconhecem a energia RF", "true true", tem(t, "cofh.api.energy.IEnergyReceiver") + " " + tem(t, "cofh.api.energy.IEnergyProvider")); int foi = 0; for (int i = 0; i < 50; i++) foi += rf(t, "receiveEnergy", ForgeDirection.UP, 1000, false); reinicia(); t = w.getTileEntity(x + 1, y, z); ok("energia depois de salvar", foi, rf(t, "getEnergyStored", ForgeDirection.UP)); int sai = rf(t, "extractEnergy", ForgeDirection.UP, 700, false); diz("energia entrou " + foi + " saiu " + sai + " de 700 pedidos"); w.func_147480_a(x + 1, y, z, true); ItemStack b = solta(); ok("energia fica no bloco quebrado", foi - sai, b == null ? -1 : VaultStorage.storedInItem(b));
    }

    /** Full high tiers through a restart: nothing may be cut to the size of a smaller tier. */
    static void grandes() throws Exception {
        for (StorageTier t : StorageTier.values()) {
            limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.FLUID, t), 0, 3); IFluidHandler h = (IFluidHandler) w.getTileEntity(x + 1, y, z); int tipos = 0; long total = 0; for (Fluid f : FluidRegistry.getRegisteredFluids().values()) { if (tipos >= 40) break; int q = h.fill(ForgeDirection.UP, new FluidStack(f, 100000), true); if (q > 0) { tipos++; total += q; } } reinicia(); long tem = 0; Set<Object> vistos = new HashSet<Object>(); int n = 0; for (FluidTankInfo i : ((IFluidHandler) w.getTileEntity(x + 1, y, z)).getTankInfo(ForgeDirection.UP)) if (i != null && i.fluid != null && i.fluid.amount > 0) { if (vistos.add(i.fluid.getFluid())) n++; tem += i.fluid.amount; } ok("liquido " + t + " cheio, tipos e total depois de salvar", tipos + " " + total, n + " " + tem);
            limpa(); w.setBlock(x + 1, y, z, VaultStorage.block(VaultKind.ENERGY, t), 0, 3); TileEntityEnergyVault e = (TileEntityEnergyVault) w.getTileEntity(x + 1, y, z); long foi = e.giveEnergy(t.energy() < 0 ? 5000000000L : t.energy(), false); reinicia(); ok("energia " + t + " cheia depois de salvar", foi, ((TileEntityEnergyVault) w.getTileEntity(x + 1, y, z)).energyStore().storedExact());
        }
        limpa();
    }
    /** Leaves one of every block with something in it; the next start of the server must find it all. */
    static void religar() throws Exception {
        int bx = x + 32, by = 190, n = 0, achou = 0; StringBuilder b = new StringBuilder(); List<Block> l = new ArrayList<Block>(); for (Object k : Block.blockRegistry.getKeys()) if (String.valueOf(k).startsWith("scc_")) l.add(Block.getBlockFromName(String.valueOf(k))); Collections.sort(l, new Comparator<Block>() { public int compare(Block a, Block b) { return a.getUnlocalizedName().compareTo(b.getUnlocalizedName()); } });
        for (Block k : l) { int px = bx + (n % 8) * 3, pz = z + (n / 8) * 3; n++; TileEntity t = w.getTileEntity(px, by, pz); if (w.getBlock(px, by, pz) == k) { achou++; b.append(resumo(k, t)).append(" "); } }
        StringBuilder real = new StringBuilder(); for (int i = 0; i < 200; i++) { int px = bx + (i % 8) * 3, pz = z + (i / 8) * 3; Block k = w.getBlock(px, by, pz); if (String.valueOf(Block.blockRegistry.getNameForObject(k)).startsWith("scc_")) real.append(resumo(k, w.getTileEntity(px, by, pz))).append(" "); } diz("ACHADO NO MUNDO: " + real);
        if (achou > 0) { ok("depois de religar: blocos no lugar", n, achou); diz("conteudo depois de religar: " + b); }
        else diz("primeira vez: nada para conferir, deixo " + n + " blocos");
        n = 0; b = new StringBuilder(); for (Block k : l) { int px = bx + (n % 8) * 3, pz = z + (n / 8) * 3; n++; w.setBlock(px, by, pz, k, k == SccPort.cable ? 1 : 0, 3); TileEntity t = w.getTileEntity(px, by, pz); if (t instanceof TileEntityItemVault) ((TileEntityItemVault) t).insertKey(ItemKey.of(new ItemStack(Items.diamond)), 1000 + n, false); if (t instanceof TileEntityFluidVault) ((IFluidHandler) t).fill(ForgeDirection.UP, new FluidStack(FluidRegistry.WATER, 1000 + n), true); b.append(resumo(k, t)).append(" "); } diz("conteudo deixado: " + b);
    }
    static String resumo(Block k, TileEntity t) { String r = k.getUnlocalizedName().replace("tile.", ""); if (t instanceof TileEntityVaultStorage) r += "=" + ((TileEntityVaultStorage) t).fillUsed() + "/" + ((TileEntityVaultStorage) t).fillTotal(); if (t instanceof TileEntityTransferCalculator) r += "=" + ((TileEntityTransferCalculator) t).tier(); return r; }
    interface Parte { void roda() throws Throwable; }
    static void parte(String n, Parte p) { long t = System.nanoTime(); try { p.roda(); } catch (Throwable e) { falhas++; diz("EXCECAO " + n + ": " + e + " em " + e.getStackTrace()[0]); e.printStackTrace(); } diz("parte " + n + " " + (System.nanoTime() - t) / 1000000 + " ms"); }
    @SubscribeEvent public void tique(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++tick != 60) return; w = MinecraftServer.getServer().worldServerForDimension(0); x = (w.getSpawnPoint().posX & ~15) + 5; z = (w.getSpawnPoint().posZ & ~15) + 7; w.setBlock(x, y, z, SccPort.cable, 1, 3);
        for (final StorageTier t : StorageTier.values()) parte("itens " + t, new Parte() { public void roda() throws Throwable { itens(t); } }); parte("cheio", new Parte() { public void roda() throws Throwable { cheio(); } }); parte("liquido", new Parte() { public void roda() throws Throwable { liquido(); } }); parte("energia", new Parte() { public void roda() throws Throwable { energia(); } });
        parte("grandes", new Parte() { public void roda() throws Throwable { grandes(); } });
        parte("religar", new Parte() { public void roda() throws Throwable { religar(); } });
        diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown();
    }
}
