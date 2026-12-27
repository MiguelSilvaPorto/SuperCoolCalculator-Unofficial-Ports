package io.github.miguelsilvaporto.sccport.prova;

import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.*;

/** Reviewer's check of other mods' storages in the full modpack. Never committed. */
class ProvaMods {

    static void diz(String t) { System.out.println("[PROVA] " + t); }

    static void rodar(WorldServer w) {
        int x = (w.getSpawnPoint().posX & ~15) + 4, z = (w.getSpawnPoint().posZ & ~15) + 4, y = 180;
        List<String> nomes = new ArrayList<>();
        for (Object k : Block.blockRegistry.getKeys()) {
            String n = (String) k;
            if (n.matches("(?i).*(chest|drawer|barrel|crate|shulker|controller).*") && !n.matches("(?i).*(trim|door|stair|minecart|key|slab).*")) nomes.add(n);
        }
        Collections.sort(nomes);
        for (String n : nomes) {
            Block b = Block.getBlockFromName(n);
            try {
                w.setBlock(x, y, z, SccPort.storageHub, 0, 2);
                w.setBlock(x + 1, y, z, b, 0, 2);
                TileEntity te = w.getTileEntity(x + 1, y, z);
                if (te instanceof IInventory) um(w, n, (IInventory) te, x, y, z);
            } catch (Throwable t) {
                diz("EXCECAO " + n + ": " + t);
            }
            w.setBlock(x + 1, y, z, Blocks.air, 0, 2);
        }
        Block ender = Block.getBlockFromName("EnderStorage:enderChest");
        if (ender != null) {
            w.setBlock(x + 1, y, z, ender, 0, 2);
            w.setBlock(x - 1, y, z, ender, 0, 2);
            IInventory e = (IInventory) w.getTileEntity(x + 1, y, z);
            e.setInventorySlotContents(0, new ItemStack(Blocks.stone, 10));
            StorageSummary s = StorageLogic.summarize(StorageNetworkFinder.find(w, x, y, z));
            diz((s.getItemCount() == 10 ? "CERTO" : "ERRADO") + " dois baus ender da mesma cor com 10 pedras: o hub conta " + s.getItemCount());
            e.setInventorySlotContents(0, null);
        }
    }

    private static void um(WorldServer w, String n, IInventory te, int x, int y, int z) {
        List<IInventory> rede = StorageNetworkFinder.find(w, x, y, z);
        String tipo = te.getClass().getSimpleName() + (te instanceof ISidedInventory ? " (tipo fornalha)" : "");
        if (rede.isEmpty()) {
            diz("IGNORADO " + n + " " + tipo + " espacos " + te.getSizeInventory());
            return;
        }
        long esperado = 0, erros = 0;
        Random r = new Random(7);
        ItemStack[] tipos = { new ItemStack(Blocks.stone), new ItemStack(Blocks.dirt), new ItemStack(net.minecraft.init.Items.ender_pearl), new ItemStack(net.minecraft.init.Items.iron_sword) };
        for (int i = 0; i < 400; i++) {
            ItemStack t = tipos[r.nextInt(4)].copy();
            if (r.nextInt(10) < 6) {
                t.stackSize = 1 + r.nextInt(t.getMaxStackSize());
                ItemStack so = StorageLogic.insert(rede, t, false);
                esperado += t.stackSize - (so == null ? 0 : so.stackSize);
            } else {
                ItemStack sai = StorageLogic.extract(rede, t, 1 + r.nextInt(64), false);
                esperado -= sai == null ? 0 : sai.stackSize;
            }
            long real = 0;
            for (int s = 0; s < te.getSizeInventory(); s++) if (te.getStackInSlot(s) != null) real += te.getStackInSlot(s).stackSize;
            if (real != esperado) erros++;
        }
        diz((erros == 0 ? "CERTO " : "ERRADO ") + n + " " + tipo + " espacos " + te.getSizeInventory() + ", sobraram " + esperado + " itens, passos errados " + erros);
        for (int s = 0; s < te.getSizeInventory(); s++) te.setInventorySlotContents(s, null);
    }
}