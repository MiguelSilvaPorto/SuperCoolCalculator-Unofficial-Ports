package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.*;
import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.init.*;
import net.minecraft.inventory.*;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.*;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Review probe, never committed. */
@Mod(modid = "scc_prova_rede", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaRede {

    static boolean feito; static int tick, falhas;
    static int x, y = 180, z;
    static WorldServer w;

    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object esperado, Object veio) { boolean c = esperado.equals(veio); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + esperado + ", veio " + veio); }

    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }

    /** Real cable with a real connector that points at px. */
    static NetworkView rede(int px) { int cx = px - 1; if (!(w.getBlock(cx, y, z) instanceof io.github.miguelsilvaporto.sccport.block.BlockCable)) { w.setBlock(cx, y, z, io.github.miguelsilvaporto.sccport.SccPort.cable, 1, 3); io.github.miguelsilvaporto.sccport.block.TileEntityCable c = io.github.miguelsilvaporto.sccport.block.BlockCable.cableAt(w, cx, y, z); c.addPart(5, new ConnectorState()); if (px == x + 3) c.addPart(4, new ConnectorState()); c.markPartChanged(); }
        NetworkView v = NetworkCache.view(w, cx, y, z); return v.storages().isEmpty() || !v.storages().get(0).hasStorage() ? null : v; }
    static long conta(NetworkView r) { long n = 0; if (r != null) for (long v : r.list().values()) n += v; return n; }
    static long conta(NetworkView r, ItemStack t) { return r.count(ItemKey.of(t)); }
    static void limpa(int px) { TileEntity te = w.getTileEntity(px, y, z); if (te instanceof IInventory && !te.getClass().getName().contains("Infinity")) try { for (int i = 0; i < ((IInventory) te).getSizeInventory(); i++) ((IInventory) te).setInventorySlotContents(i, null); } catch (Throwable t) { } w.setBlock(px, y, z, Blocks.air, 0, 2); }

    /** Random moves; the storage is asked again through a new access each time, so nothing remembered can hide a loss. */
    static String mexe(int px, int voltas) {
        ItemStack[] tipos = { new ItemStack(Blocks.stone), new ItemStack(Blocks.dirt), new ItemStack(Items.ender_pearl), new ItemStack(Items.iron_sword) };
        long antes = conta(rede(px)), esperado = antes; int erros = 0; Random r = new Random(7); long entrou = 0;
        for (int i = 0; i < voltas; i++) {
            ItemStack t = tipos[r.nextInt(4)].copy();
            if (r.nextInt(10) < 6) { t.stackSize = 1 + r.nextInt(t.getMaxStackSize()); int q = t.stackSize; ItemStack so = rede(px).insert(t, false); int foi = q - (so == null ? 0 : so.stackSize); esperado += foi; entrou += foi; }
            else { ItemStack sai = rede(px).extract(t, 1 + r.nextInt(64), false); esperado -= sai == null ? 0 : sai.stackSize; }
            if (conta(rede(px)) != esperado) { erros++; esperado = conta(rede(px)); }
        }
        return erros + "/" + entrou;
    }

    static void blocos() {
        List<String> nomes = new ArrayList<String>(); int certos = 0, nada = 0, soLeitura = 0;
        for (Object k : Block.blockRegistry.getKeys()) { String n = (String) k; if (n.matches("(?i).*(chest|drawer|barrel|crate|shulker|cabinet|furnace|hopper|dispenser|storage).*") && !n.matches("(?i).*(trim|door|stair|minecart|key|slab|controller|slave).*")) nomes.add(n); }
        Collections.sort(nomes);
        for (String n : nomes) {
            try {
                w.setBlock(x + 1, y, z, Block.getBlockFromName(n), 0, 2);
                TileEntity te = w.getTileEntity(x + 1, y, z);
                if (te == null) continue;
                if (rede(x + 1) == null) { if (te instanceof IInventory) { nada++; diz("SEM ACESSO " + n + " " + te.getClass().getSimpleName()); } continue; }
                String r = mexe(x + 1, 250);
                if (r.endsWith("/0")) { soLeitura++; diz("NAO ACEITOU " + n + " " + te.getClass().getSimpleName() + " espacos " + rede(x + 1).slotUsage()[1]); }
                else if (r.startsWith("0/")) certos++;
                else { falhas++; diz("ERRADO " + n + " " + te.getClass().getSimpleName() + " passos errados/entraram " + r); }
            } catch (Throwable t) { falhas++; diz("EXCECAO " + n + ": " + t + " em " + t.getStackTrace()[0]); }
            finally { try { limpa(x + 1); } catch (Throwable t) { diz("limpeza " + n + ": " + t); } }
        }
        diz("RESUMO baus: certos " + certos + ", nao aceitaram " + soLeitura + ", sem acesso " + nada);
    }

    static void guardado() {
        for (int k = 0; k < 5; k++) { io.github.miguelsilvaporto.sccport.block.TileEntityCable v = io.github.miguelsilvaporto.sccport.block.BlockCable.cableAt(w, x + k, y, z); if (v != null) { diz("INFO cabo velho em " + k + " conector " + (v.getPart(5) != null)); w.setBlock(x + k, y, z, Blocks.air, 0, 3); } }
        int h = y + 20; io.github.miguelsilvaporto.sccport.block.TileEntityCable c = io.github.miguelsilvaporto.sccport.block.BlockCable.cableAt(w, x, h, z);
        if (c != null) { ok("cabo com conector sobrevive a religar", true, c.getPart(5) != null && w.getBlock(x + 1, h, z) == Blocks.chest); NetworkCache.clear(); NetworkView v = NetworkCache.view(w, x, h, z); ok("e a rede dele ainda ve o bau", "1 7", v.storages().size() + " " + conta(v)); return; }
        w.setBlock(x + 1, h, z, Blocks.chest, 0, 2); ((IInventory) w.getTileEntity(x + 1, h, z)).setInventorySlotContents(0, new ItemStack(Items.diamond, 7)); w.setBlock(x, h, z, io.github.miguelsilvaporto.sccport.SccPort.cable, 1, 3); c = io.github.miguelsilvaporto.sccport.block.BlockCable.cableAt(w, x, h, z); c.addPart(5, new ConnectorState()); c.markPartChanged(); diz("INFO deixei um cabo com conector para a proxima vez");
    }

    static void ender() {
        Block b = Block.getBlockFromName("EnderStorage:enderChest");
        w.setBlock(x + 1, y, z, b, 0, 2); w.setBlock(x + 3, y, z, b, 0, 2);
        rede(x + 1).insert(new ItemStack(Blocks.stone, 10), false);
        { NetworkView v = NetworkCache.view(w, x + 2, y, z); StringBuilder q = new StringBuilder(); for (ConnectorRef k : v.storages()) q.append(k.targetX() - x).append(" tem ").append(k.hasStorage()).append("; "); io.github.miguelsilvaporto.sccport.block.TileEntityCable cc = io.github.miguelsilvaporto.sccport.block.BlockCable.cableAt(w, x + 2, y, z); diz("INFO ender: bloco no meio " + w.getBlock(x + 2, y, z).getUnlocalizedName() + ", conectores " + v.storages().size() + " [" + q + "], partes 4 " + (cc != null && cc.getPart(4) != null) + " 5 " + (cc != null && cc.getPart(5) != null) + ", bloco em 1 " + w.getTileEntity(x + 1, y, z) + ", em 3 " + w.getTileEntity(x + 3, y, z)); }
        ok("ender: o segundo bau ve os 10 do primeiro", 10L, conta(rede(x + 3)));
        ok("ender: uma rede que toca os dois conta 10, nao 20", "2 10", rede(x + 3).storages().size() + " " + conta(rede(x + 3)));
        rede(x + 3).extract(new ItemStack(Blocks.stone), 10, false); ok("ender: vazio de novo", 0L, conta(rede(x + 1)));
        w.setBlock(x + 1, y, z, Blocks.air, 0, 2); w.setBlock(x + 3, y, z, Blocks.air, 0, 2); w.setBlock(x + 2, y, z, Blocks.air, 0, 3);
    }

    static void gavetas() throws Exception {
        Block g = Block.getBlockFromName("StorageDrawers:fullDrawers1"), c = Block.getBlockFromName("StorageDrawers:controller");
        int n = 0; for (int dx = 2; dx <= 10; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) { w.setBlock(x + dx, y + dy, z + dz, g, 0, 2); n++; }
        w.setBlock(x + 1, y, z, c, 0, 2); TileEntity te = w.getTileEntity(x + 1, y, z);
        long t = System.nanoTime(); Method m = te.getClass().getMethod("updateCache"); m.invoke(te); diz("gavetas " + n + ", o controlador delas levou " + (System.nanoTime() - t) / 1000 + " us para achar todas");
        List<ItemStack> itens = new ArrayList<ItemStack>(); for (Object o : Item.itemRegistry) { Item i = (Item) o; if (i != null && !i.getHasSubtypes() && i.getItemStackLimit() == 64 && itens.size() < 600) itens.add(new ItemStack(i, 64)); }
        t = System.nanoTime(); long pos = 0; long pior = 0; for (ItemStack i : itens) { long u = System.nanoTime(); ItemStack so = rede(x + 1).insert(i.copy(), false); pior = Math.max(pior, System.nanoTime() - u); pos += 64 - (so == null ? 0 : so.stackSize); }
        diz("guardar " + itens.size() + " tipos novos: media " + (System.nanoTime() - t) / 1000 / itens.size() + " us, pior " + pior / 1000 + " us");
        ok("gavetas: total guardado", pos, conta(rede(x + 1)));
        t = System.nanoTime(); for (int i = 0; i < 50; i++) conta(rede(x + 1)); diz("ler tudo: " + (System.nanoTime() - t) / 50000 + " us");
        t = System.nanoTime(); for (int i = 0; i < 300; i++) { ItemStack k = itens.get((i * 37) % itens.size()); ItemStack a = rede(x + 1).extract(k, 64, false); if (a != null) rede(x + 1).insert(a, false); } diz("tirar e devolver 64: " + (System.nanoTime() - t) / 300000 + " us");
        ok("gavetas: nada mudou depois", pos, conta(rede(x + 1)));
        w.setBlock(x + 1, y, z, Blocks.air, 0, 2); for (int dx = 2; dx <= 10; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) w.setBlock(x + dx, y + dy, z + dz, Blocks.air, 0, 2);
    }

    static void gregtech() throws Exception {
        Class<?> api = Class.forName("gregtech.api.GregTechAPI"); Object[] todos = (Object[]) api.getField("METATILEENTITIES").get(null); Block maq = (Block) api.getField("sBlockMachines").get(null);
        FakePlayer fp = FakePlayerFactory.getMinecraft(w); int vistos = 0;
        for (int id = 0; id < todos.length; id++) { if (todos[id] == null || !todos[id].getClass().getName().matches(".*(SuperChest|QuantumChest|DigitalChest|MTEChestBuffer|MTEFilter)$")) continue;
            String n = todos[id].getClass().getSimpleName() + " " + id; try {
                w.setBlock(x + 1, y - 1, z, Blocks.stone, 0, 2); ItemStack it = new ItemStack(maq, 1, id); fp.inventory.mainInventory[0] = it; fp.setPosition(x + 1, y + 3, z);
                ((ItemBlock) it.getItem()).placeBlockAt(it, fp, w, x + 1, y, z, 1, 0.5F, 1F, 0.5F, id); TileEntity te = w.getTileEntity(x + 1, y, z); if (te == null) { diz("nao colocou " + n); continue; } vistos++;
                if (rede(x + 1) == null) { diz("SEM ACESSO gregtech " + n); continue; }
                ItemStack p = new ItemStack(Blocks.stone); long foi = 0; for (int i = 0; i < 400; i++) { ItemStack q = new ItemStack(Blocks.stone, 64); ItemStack so = rede(x + 1).insert(q, false); foi += 64 - (so == null ? 0 : so.stackSize); }
                long tem = conta(rede(x + 1), p); long saiu = 0; for (int i = 0; i < 500; i++) { ItemStack a = rede(x + 1).extract(p, 64, false); if (a == null) break; saiu += a.stackSize; }
                ok("gregtech " + n + " guardou, contou e devolveu", foi + " " + foi + " " + foi, foi + " " + tem + " " + saiu);
            } catch (Throwable t) { falhas++; diz("EXCECAO gregtech " + n + ": " + t + " em " + t.getStackTrace()[0]); } finally { w.setBlock(x + 1, y, z, Blocks.air, 0, 2); } }
        diz("gregtech testados " + vistos);
    }

    static void infinito() {
        Block b = Block.getBlockFromName("avaritiaddons:InfinityChest"); w.setBlock(x + 1, y, z, b, 0, 2); IInventory c = (IInventory) w.getTileEntity(x + 1, y, z); int max = Integer.MAX_VALUE; ItemStack d = new ItemStack(Items.diamond);
        c.setInventorySlotContents(0, new ItemStack(Items.diamond, max - 10)); ItemStack so = rede(x + 1).insert(new ItemStack(Items.diamond, 64), false);
        ok("infinito: passar do maximo de um espaco", (long) max - 10 + 64, conta(rede(x + 1), d) + (so == null ? 0 : so.stackSize));
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, new ItemStack(Items.diamond, max));
        ok("infinito: cheio", 243L * max, conta(rede(x + 1), d)); so = rede(x + 1).insert(new ItemStack(Items.diamond, 64), false); ok("infinito: cheio devolve tudo", 64, so == null ? 0 : so.stackSize);
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, null); w.setBlock(x + 1, y, z, Blocks.air, 0, 2);
    }

    static void tanques() {
        int certos = 0; net.minecraftforge.fluids.FluidStack agua = new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 1000); io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey k = io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey.of(agua.getFluid(), null);
        for (Object o : Block.blockRegistry.getKeys()) { String n = (String) o; if (!n.matches("(?i).*(tank|reservoir|vat).*") || n.matches("(?i).*(minecart|valve|gauge|wall).*")) continue;
            try { w.setBlock(x + 1, y, z, Block.getBlockFromName(n), 0, 2); TileEntity te = w.getTileEntity(x + 1, y, z); if (!(te instanceof net.minecraftforge.fluids.IFluidHandler)) continue; rede(x + 1); NetworkView v = NetworkCache.view(w, x, y, z);
                io.github.miguelsilvaporto.sccport.fluid.NetworkFluids f = new io.github.miguelsilvaporto.sccport.fluid.NetworkFluids(v); long foi = f.fill(k, 3000, false); Long tem = new io.github.miguelsilvaporto.sccport.fluid.NetworkFluids(v).list().get(k); long saiu = new io.github.miguelsilvaporto.sccport.fluid.NetworkFluids(v).drain(k, 99999, false);
                if (foi == 0) { diz("tanque nao aceitou " + n); continue; } boolean infinito = tem != null && tem == Integer.MAX_VALUE; if (tem == null && saiu == 0) diz("tanque so de entrada, fora da lista: " + n); else if (infinito ? saiu > 0 : tem != null && tem == foi && saiu == foi) certos++; else { falhas++; diz("ERRADO tanque " + n + " entrou " + foi + " tem " + tem + " saiu " + saiu); }
            } catch (Throwable t) { falhas++; diz("EXCECAO tanque " + n + ": " + t); } finally { w.setBlock(x + 1, y, z, Blocks.air, 0, 2); } }
        diz("RESUMO tanques certos " + certos);
    }

    /** Real recipes of the pack, each with just its ingredients in a chest: plan, craft through the network, count. */
    static void receitas() {
        io.github.miguelsilvaporto.sccport.craft.RecipePreparer p = io.github.miguelsilvaporto.sccport.craft.RecipePreparer.current(); w.setBlock(x + 1, y, z, Blocks.chest, 2, 3); IInventory b = (IInventory) w.getTileEntity(x + 1, y, z);
        List<Object> todas = new ArrayList<Object>(net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()); Collections.shuffle(todas, new Random(11)); int feitas = 0, vistas = 0, impossiveis = 0; long pior = 0, soma = 0; Map<String, Integer> motivos = new TreeMap<String, Integer>();
        for (Object o : todas) { if (vistas >= 1500) break; ItemStack out; try { out = ((net.minecraft.item.crafting.IRecipe) o).getRecipeOutput(); } catch (Throwable t) { continue; } if (out == null || out.getItem() == null) continue; List<io.github.miguelsilvaporto.sccport.craft.CraftRecipe> l = p.recipesFor(ItemKey.of(out)); if (l.isEmpty()) continue; vistas++;
            for (int i = 0; i < 27; i++) b.setInventorySlotContents(i, null); int n = 0; boolean cabe = true; for (io.github.miguelsilvaporto.sccport.craft.Ingredient i : l.get(0).getIngredients()) { ItemStack q = i.getAccepted().get(0).copy(); if (q.getItemDamage() == 32767) q.setItemDamage(0); if (n >= 26) { cabe = false; break; } b.setInventorySlotContents(n++, q); } if (!cabe) continue;
            try { NetworkView v = rede(x + 1); ItemStack alvo = l.get(0).getOutput(); Map<ItemKey, Long> tem = v.list(); long antes = conta(v, alvo); long t = System.nanoTime(); io.github.miguelsilvaporto.sccport.craft.CraftPlan plano = io.github.miguelsilvaporto.sccport.craft.CraftPlanner.plan(alvo, antes + l.get(0).getOutputCount(), tem, p.getCache() == null ? null : fonte(p)); long d = System.nanoTime() - t; pior = Math.max(pior, d); soma += d;
                if (!plano.isPossible()) { impossiveis++; String m = String.valueOf(plano.getProblem()); motivos.put(m, motivos.containsKey(m) ? motivos.get(m) + 1 : 1); if (impossiveis <= 6) diz("nao planejou " + alvo + " com " + tem.keySet()); continue; }
                io.github.miguelsilvaporto.sccport.craft.ExecutionResult e = io.github.miguelsilvaporto.sccport.craft.CraftExecutor.execute(plano, v, io.github.miguelsilvaporto.sccport.craft.FluidStore.empty()); if (e.isSuccess() && conta(v, alvo) >= antes + l.get(0).getOutputCount()) feitas++; else { falhas++; diz("ERRADO " + alvo + ": " + e + " ficou " + conta(v, alvo)); }
            } catch (Throwable t) { falhas++; diz("EXCECAO receita " + out + ": " + t + " em " + t.getStackTrace()[0]); } }
        diz("RESUMO receitas vistas " + vistas + ", feitas pela rede " + feitas + ", sem plano " + impossiveis + " " + motivos + ", plano medio " + soma / Math.max(1, vistas) / 1000 + " us, pior " + pior / 1000 + " us"); for (int i = 0; i < 27; i++) b.setInventorySlotContents(i, null); w.setBlock(x + 1, y, z, Blocks.air, 0, 2);
    }
    static io.github.miguelsilvaporto.sccport.craft.RecipeSource fonte(final io.github.miguelsilvaporto.sccport.craft.RecipePreparer p) { return new io.github.miguelsilvaporto.sccport.craft.RecipeSource() { public List<io.github.miguelsilvaporto.sccport.craft.CraftRecipe> recipesFor(ItemKey k) { return p.recipesFor(k); } }; }

    interface Parte { void roda() throws Throwable; }
    static void parte(String n, Parte p) { long t = System.nanoTime(); try { p.roda(); } catch (Throwable e) { falhas++; diz("EXCECAO na parte " + n + ": " + e); e.printStackTrace(); } diz("parte " + n + " " + (System.nanoTime() - t) / 1000000 + " ms"); }

    @SubscribeEvent
    public void tique(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++; io.github.miguelsilvaporto.sccport.craft.RecipePreparer rp = io.github.miguelsilvaporto.sccport.craft.RecipePreparer.current(); if (tick < 60 || feito || tick < 6000 && (rp == null || !rp.isReady())) return; feito = true;
        w = MinecraftServer.getServer().worldServerForDimension(0); x = (w.getSpawnPoint().posX & ~15) + 3; z = (w.getSpawnPoint().posZ & ~15) + 7;
        parte("guardado", new Parte() { public void roda() { guardado(); } }); parte("baus", new Parte() { public void roda() { blocos(); } }); parte("ender", new Parte() { public void roda() { ender(); } });
        parte("gavetas", new Parte() { public void roda() throws Throwable { gavetas(); } }); parte("gregtech", new Parte() { public void roda() throws Throwable { gregtech(); } }); parte("infinito", new Parte() { public void roda() { infinito(); } });
        parte("tanques", new Parte() { public void roda() { tanques(); } }); parte("receitas", new Parte() { public void roda() { receitas(); } });
        diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown();
    }
}