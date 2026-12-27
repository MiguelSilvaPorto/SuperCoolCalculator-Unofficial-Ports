package io.github.miguelsilvaporto.sccport.prova;

import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.init.*;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.*;

class ProvaInfinity {

    static long real(IInventory c, Item it) {
        long n = 0;
        for (int s = 0; s < 243; s++) { ItemStack st = c.getStackInSlot(s); if (st != null && st.getItem() == it) n += st.stackSize; }
        return n;
    }

    static void ok(String nome, Object esperado, Object veio) {
        ProvaMods.diz((esperado.equals(veio) ? "CERTO " : "ERRADO ") + nome + ": esperado " + esperado + ", veio " + veio);
    }

    static void rodar(WorldServer w) {
        int x = (w.getSpawnPoint().posX & ~15) + 4, z = (w.getSpawnPoint().posZ & ~15) + 4, y = 170;
        w.setBlock(x, y, z, SccPort.storageHub, 0, 2);
        w.setBlock(x + 1, y, z, Block.getBlockFromName("avaritiaddons:InfinityChest"), 0, 2);
        IInventory c = (IInventory) w.getTileEntity(x + 1, y, z);
        List<IInventory> rede = StorageNetworkFinder.find(w, x, y, z);
        List<ItemStack> itens = new ArrayList<>();
        for (Object o : Item.itemRegistry) { Item it = (Item) o; if (it != null && it != Items.diamond && it != Items.emerald && it.getItemStackLimit() == 64 && !it.getHasSubtypes() && itens.size() < 243) itens.add(new ItemStack(it, 1)); }
        for (ItemStack i : itens) StorageLogic.insert(rede, i, false);
        StorageSummary s = StorageLogic.summarize(rede);
        ok("243 tipos diferentes enchem o bau", "243 usados, 243 itens", s.getSlotsUsed() + " usados, " + s.getItemCount() + " itens");
        ItemStack so = StorageLogic.insert(rede, new ItemStack(Items.diamond, 5), false);
        ok("bau cheio devolve o item novo inteiro, sem cair", 5, so == null ? 0 : so.stackSize);
        so = StorageLogic.insert(rede, new ItemStack(itens.get(7).getItem(), 64), false);
        ok("bau cheio ainda soma um item que ja existe", "0 de sobra, 65 no bau", (so == null ? 0 : so.stackSize) + " de sobra, " + real(c, itens.get(7).getItem()) + " no bau");
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, null);

        int max = Integer.MAX_VALUE;
        c.setInventorySlotContents(0, new ItemStack(Items.diamond, max - 10));
        so = StorageLogic.insert(rede, new ItemStack(Items.diamond, 64), false);
        ok("passar do maximo de um espaco vai para outro", (long) max - 10 + 64, real(c, Items.diamond) + (so == null ? 0 : so.stackSize));
        ok("nenhum espaco ficou negativo", true, c.getStackInSlot(0).stackSize > 0 && (c.getStackInSlot(1) == null || c.getStackInSlot(1).stackSize > 0));
        for (int i = 0; i < 243; i++) c.setInventorySlotContents(i, null);
        // fill every slot to the top: write the stack objects directly, as the chest's own set would merge them
        c.setInventorySlotContents(0, new ItemStack(Items.diamond, max));
        for (int i = 1; i < 243; i++) c.setInventorySlotContents(i, new ItemStack(Items.diamond, max));
        long cheio = 243L * max;
        ok("bau todo cheio de diamante", cheio, StorageLogic.list(rede).get(ItemKey.of(new ItemStack(Items.diamond))));
        so = StorageLogic.insert(rede, new ItemStack(Items.diamond, 64), false);
        ok("no limite total devolve o que nao cabe", 64, so == null ? 0 : so.stackSize);
        ItemStack sai = StorageLogic.extract(rede, new ItemStack(Items.diamond), 64, false);
        ok("tirar 64 do bau cheio", cheio - 64, real(c, Items.diamond) + (sai == null ? 0 : sai.stackSize - 64));
        w.setBlock(x - 1, y, z, Block.getBlockFromName("avaritiaddons:InfinityChest"), 0, 2);
        IInventory c2 = (IInventory) w.getTileEntity(x - 1, y, z);
        for (int i = 0; i < 243; i++) c2.setInventorySlotContents(i, new ItemStack(Items.diamond, max));
        rede = StorageNetworkFinder.find(w, x, y, z);
        ok("dois baus passam de 1 trilhao", 2 * cheio - 64, StorageLogic.list(rede).get(ItemKey.of(new ItemStack(Items.diamond))));
        long t0 = System.nanoTime();
        for (int i = 0; i < 200; i++) { StorageLogic.extract(rede, new ItemStack(Items.diamond), 64, false); StorageLogic.insert(rede, new ItemStack(Items.diamond, 64), false); }
        ProvaMods.diz("tempo por tirar e devolver 64: " + (System.nanoTime() - t0) / 200000 + " microssegundos");
        for (int i = 0; i < 243; i++) { c.setInventorySlotContents(i, null); c2.setInventorySlotContents(i, null); }
    }
}