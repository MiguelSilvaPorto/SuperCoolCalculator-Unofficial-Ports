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
@Mod(modid = "scc_prova_baus", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaBaus {

    static int tick, falhas;
    static int x, y = 180, z;
    static WorldServer w;

    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object esperado, Object veio) { boolean c = esperado.equals(veio); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + esperado + ", veio " + veio); }

    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }

    static List<IInventory> rede(int px) { BulkStorage b = StorageAccess.at(w, px, y, z, 4); return b == null ? null : Collections.singletonList((IInventory) b); }
    static long conta(List<IInventory> r) { long n = 0; for (long v : StorageLogic.list(r).values()) n += v; return n; }
    static long conta(List<IInventory> r, ItemStack t) { Long v = StorageLogic.list(r).get(ItemKey.of(t)); return v == null ? 0 : v; }
    static void limpa(int px) { TileEntity te = w.getTileEntity(px, y, z); if (te instanceof IInventory && !te.getClass().getName().contains("Infinity")) try { for (int i = 0; i < ((IInventory) te).getSizeInventory(); i++) ((IInventory) te).setInventorySlotContents(i, null); } catch (Throwable t) { } w.setBlock(px, y, z, Blocks.air, 0, 2); }

    /** Random moves; the storage is asked again through a new access each time, so nothing remembered can hide a loss. */
    static String mexe(int px, int voltas) {
        ItemStack[] tipos = { new ItemStack(Blocks.stone), new ItemStack(Blocks.dirt), new ItemStack(Items.ender_pearl), new ItemStack(Items.iron_sword) };
        long antes = conta(rede(px)), esperado = antes; int erros = 0; Random r = new Random(7); long entrou = 0;
        for (int i = 0; i < voltas; i++) {
            ItemStack t = tipos[r.nextInt(4)].copy();
            if (r.nextInt(10) < 6) { t.stackSize = 1 + r.nextInt(t.getMaxStackSize()); int q = t.stackSize; ItemStack so = StorageLogic.insert(rede(px), t, false); int foi = q - (so == null ? 0 : so.stackSize); esperado += foi; entrou += foi; }
            else { ItemStack sai = StorageLogic.extract(rede(px), t, 1 + r.nextInt(64), false); esperado -= sai == null ? 0 : sai.stackSize; }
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
                if (r.endsWith("/0")) { soLeitura++; diz("NAO ACEITOU " + n + " " + te.getClass().getSimpleName() + " espacos " + ((BulkStorage) rede(x + 1).get(0)).getSlotCount()); }
                else if (r.startsWith("0/")) certos++;
                else { falhas++; diz("ERRADO " + n + " " + te.getClass().getSimpleName() + " passos errados/entraram " + r); }
            } catch (Throwable t) { falhas++; diz("EXCECAO " + n + ": " + t + " em " + t.getStackTrace()[0]); }
            finally { try { limpa(x + 1); } catch (Throwable t) { diz("limpeza " + n + ": " + t); } }
        }
        diz("RESUMO baus: certos " + certos + ", nao aceitaram " + soLeitura + ", sem acesso " + nada);
    }

    static void ender() {
        Block b = Block.getBlockFromName("EnderStorage:enderChest");
        w.setBlock(x + 1, y, z, b, 0, 2); w.setBlock(x + 3, y, z, b, 0, 2);
        StorageLogic.insert(rede(x + 1), new ItemStack(Blocks.stone, 10), false);
        ok("ender: o segundo bau ve os 10 do primeiro", 10L, conta(rede(x + 3)));
        ok("ender: os dois tem a mesma identidade", true, StorageAccess.at(w, x + 1, y, z, 4).getStorageIdentity() == StorageAccess.at(w, x + 3, y, z, 4).getStorageIdentity());
        StorageLogic.extract(rede(x + 3), new ItemStack(Blocks.stone), 10, false); ok("ender: vazio de novo", 0L, conta(rede(x + 1)));
        w.setBlock(x + 1, y, z, Blocks.air, 0, 2); w.setBlock(x + 3, y, z, Blocks.air, 0, 2);
    }

    static void gavetas() throws Exception {
        Block g = Block.getBlockFromName("StorageDrawers:fullDrawers1"), c = Block.getBlockFromName("StorageDrawers:controller");
        int n = 0; for (int dx = 2; dx <= 10; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) { w.setBlock(x + dx, y + dy, z + dz, g, 0, 2); n++; }
        w.setBlock(x + 1, y, z, c, 0, 2); TileEntity te = w.getTileEntity(x + 1, y, z);
        long t = System.nanoTime(); Method m = te.getClass().getMethod("updateCache"); m.invoke(te); diz("gavetas " + n + ", o controlador delas levou " + (System.nanoTime() - t) / 1000 + " us para achar todas");
        List<ItemStack> itens = new ArrayList<ItemStack>(); for (Object o : Item.itemRegistry) { Item i = (Item) o; if (i != null && !i.getHasSubtypes() && i.getItemStackLimit() == 64 && itens.size() < 600) itens.add(new ItemStack(i, 64)); }
        t = System.nanoTime(); long pos = 0; long pior = 0; for (ItemStack i : itens) { long u = System.nanoTime(); ItemStack so = StorageLogic.insert(rede(x + 1), i.copy(), false); pior = Math.max(pior, System.nanoTime() - u); pos += 64 - (so == null ? 0 : so.stackSize); }
        diz("guardar " + itens.size() + " tipos novos: media " + (System.nanoTime() - t) / 1000 / itens.size() + " us, pior " + pior / 1000 + " us");
        ok("gavetas: total guardado", pos, conta(rede(x + 1)));
        t = System.nanoTime(); for (int i = 0; i < 50; i++) conta(rede(x + 1)); diz("ler tudo: " + (System.nanoTime() - t) / 50000 + " us");
        t = System.nanoTime(); for (int i = 0; i < 300; i++) { ItemStack k = itens.get((i * 37) % itens.size()); ItemStack a = StorageLogic.extract(rede(x + 1), k, 64, false); if (a != null) StorageLogic.insert(rede(x + 1), a, false); } diz("tirar e devolver 64: " + (System.nanoTime() - t) / 300000 + " us");
        ok("gavetas: nada mudou depois", pos, conta(rede(x + 1)));
        w.setBlock(x + 1, y, z, Blocks.air, 0, 2); for (int dx = 2; dx <= 10; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) w.setBlock(x + dx, y + dy, z + dz, Blocks.air, 0, 2);
    }

    static void gregtech() throws Exception {
        Class<?> api = Class.forName("gregtech.api.GregTechAPI"); Object[] todos = (Object[]) api.getField("METATILEENTITIES").get(null); Block maq = (Block) api.getField("sBlockMachines").get(null);
        FakePlayer fp = FakePlayerFactory.getMinecraft(w); int vistos = 0;
        for (int id = 0; id < todos.length; id++) { if (todos[id] == null || !todos[id].getClass().getName().matches(".*(SuperChest|QuantumChest|DigitalChest|MTEChestBuffer|MTEFilter)$")) continue;
            String n = todos[id].getClass().getSimpleName() + " " + id; try {
                w.setBlock(x + 1, y - 1, z, Blocks.stone, 0, 2); ItemStack it = new ItemStack(maq, 1, id); fp.inventory.mainInventory[0] = it; fp.setPosition(x + 1, y + 3, z);
                it.getItem().onItemUse(it, fp, w, x + 1, y - 1, z, 1, 0.5F, 1F, 0.5F); TileEntity te = w.getTileEntity(x + 1, y, z); if (te == null) { diz("nao colocou " + n); continue; } vistos++;
                if (rede(x + 1) == null) { diz("SEM ACESSO gregtech " + n); continue; }
                ItemStack p = new ItemStack(Blocks.stone); long foi = 0; for (int i = 0; i < 400; i++) { ItemStack q = new ItemStack(Blocks.stone, 64); ItemStack so = StorageLogic.insert(rede(x + 1), q, false); foi += 64 - (so == null ? 0 : so.stackSize); }
                long tem = conta(rede(x + 1), p); long saiu = 0; for (int i = 0; i < 500; i++) { ItemStack a = StorageLogic.extract(rede(x + 1), p, 64, false); if (a == null) break; saiu += a.stackSize; }
                ok("gregtech " + n + " guardou, contou e devolveu", foi + " " + foi + " " + foi, foi + " " + tem + " " + saiu);
            } catch (Throwable t) { falhas++; diz("EXCECAO gregtech " + n + ": " + t + " em " + t.getStackTrace()[0]); } finally { w.setBlock(x + 1, y, z, Blocks.air, 0, 2); } }
        diz("gregtech testados " + vistos);
    }

    static void infinito() {
        Block b = Block.getBlockFromName("avaritiaddons:InfinityChest"); w.setBlock(x + 1, y, z, b, 0, 2); IInventory c = (IInventory) w.getTileEntity(x + 1, y, z); int max = Integer.MAX_VALUE; ItemStack d = new ItemStack(Items.diamond);
        c.setInventorySlotContents(0, new ItemStack(Items.diamond, max - 10)); ItemStack so = StorageLogic.insert(rede(x + 1), new ItemStack(Items.diamond, 64), false);
        ok("infinito: passar do maximo de um espaco", (long) max - 10 + 64, conta(rede(x + 1), d) + (so == null ? 0 : so.stackSize));
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, new ItemStack(Items.diamond, max));
        ok("infinito: cheio", 243L * max, conta(rede(x + 1), d)); so = StorageLogic.insert(rede(x + 1), new ItemStack(Items.diamond, 64), false); ok("infinito: cheio devolve tudo", 64, so == null ? 0 : so.stackSize);
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, null); w.setBlock(x + 1, y, z, Blocks.air, 0, 2);
    }

    interface Parte { void roda() throws Throwable; }
    static void parte(String n, Parte p) { long t = System.nanoTime(); try { p.roda(); } catch (Throwable e) { falhas++; diz("EXCECAO na parte " + n + ": " + e); e.printStackTrace(); } diz("parte " + n + " " + (System.nanoTime() - t) / 1000000 + " ms"); }

    @SubscribeEvent
    public void tique(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++tick != 60) return;
        w = MinecraftServer.getServer().worldServerForDimension(0); x = (w.getSpawnPoint().posX & ~15) + 3; z = (w.getSpawnPoint().posZ & ~15) + 7;
        parte("baus", new Parte() { public void roda() { blocos(); } }); parte("ender", new Parte() { public void roda() { ender(); } });
        parte("gavetas", new Parte() { public void roda() throws Throwable { gavetas(); } }); parte("gregtech", new Parte() { public void roda() throws Throwable { gregtech(); } }); parte("infinito", new Parte() { public void roda() { infinito(); } });
        diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown();
    }
}