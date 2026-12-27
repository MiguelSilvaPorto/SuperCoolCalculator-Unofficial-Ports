package io.github.miguelsilvaporto.sccport.prova;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.*;
import net.minecraft.item.*;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;

import net.minecraftforge.common.util.FakePlayerFactory;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.*;

/** Reviewer's proof in a real world. Never committed. */
@Mod(modid = "scc_prova", name = "SCC prova", version = "1", dependencies = "after:*", acceptableRemoteVersions = "*")
public class Prova {

    private static int falhas;

    private static void ok(String nome, Object esperado, Object veio) {
        boolean certo = esperado.equals(veio);
        if (!certo) falhas++;
        System.out.println("[PROVA] " + (certo ? "CERTO " : "ERRADO ") + nome + ": esperado " + esperado + ", veio " + veio);
    }

    private static final int[][] LUGARES = { { 0, 1, 0 }, { 1, 0, 0 }, { 2, 0, 0 }, { 3, 0, 0 }, { 0, 0, 1 }, { 0, -1, 0 } };

    private static TreeMap<String, Long> contar(WorldServer w, int x, int y, int z) {
        TreeMap<String, Long> r = new TreeMap<>();
        for (int[] l : LUGARES) {
            IInventory i = (IInventory) w.getTileEntity(x + l[0], y + l[1], z + l[2]);
            for (int s = 0; s < i.getSizeInventory(); s++) {
                ItemStack st = i.getStackInSlot(s);
                if (st != null) somar(r, st, st.stackSize);
            }
        }
        return r;
    }

    private static void somar(Map<String, Long> m, ItemStack st, long n) {
        String k = Item.itemRegistry.getNameForObject(st.getItem()) + "/" + st.getItemDamage() + "/" + st.getTagCompound();
        long v = (m.containsKey(k) ? m.get(k) : 0L) + n;
        if (v == 0) m.remove(k);
        else m.put(k, v);
    }

    @Mod.EventHandler
    public void pronto(FMLServerStartedEvent e) {
        MinecraftServer server = MinecraftServer.getServer();
        try {
            rodar(server);
        } catch (Throwable t) {
            falhas++;
            System.out.println("[PROVA] ERRADO excecao: " + t);
            t.printStackTrace();
        }
        System.out.println("[PROVA] FIM falhas=" + falhas);
        server.initiateShutdown();
    }

    private void rodar(MinecraftServer server) throws Exception {
        WorldServer w = server.worldServerForDimension(0);
        int x = (w.getSpawnPoint().posX & ~15) + 4, y = 200, z = (w.getSpawnPoint().posZ & ~15) + 4;
        if (cpw.mods.fml.common.Loader.isModLoaded("StorageDrawers")) { ProvaInfinity.rodar(w); return; }
        File f = new File("prova-esperado.txt");
        if (f.exists()) {
            String antes = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            ok("itens depois de reiniciar o servidor", antes, contar(w, x, y, z).toString());
            StorageSummary s = StorageLogic.summarize(StorageNetworkFinder.find(w, x, y, z));
            ok("rede depois de reiniciar", "5 baus, 122 espacos", s.getInventoryCount() + " baus, " + s.getSlotsTotal() + " espacos");
            Files.delete(f.toPath());
            return;
        }
        w.setBlock(x, y, z, SccPort.storageHub, 0, 3);
        w.setBlock(x, y + 1, z, Blocks.chest, 0, 3);
        w.setBlock(x + 1, y, z, Blocks.chest, 0, 3);
        w.setBlock(x + 2, y, z, Blocks.chest, 0, 3);
        w.setBlock(x + 3, y, z, Blocks.trapped_chest, 0, 3);
        w.setBlock(x, y, z + 1, Blocks.hopper, 0, 3);
        w.setBlock(x, y - 1, z, Blocks.dispenser, 0, 3);
        w.setBlock(x - 1, y, z, Blocks.furnace, 0, 3);
        w.setBlock(x - 2, y, z, Blocks.chest, 0, 3);
        List<IInventory> rede = StorageNetworkFinder.find(w, x, y, z);
        StorageSummary s = StorageLogic.summarize(rede);
        ok("rede (bau, bau duplo, armadilha, funil, ejetor; sem a fornalha)", "5 baus, 122 espacos", s.getInventoryCount() + " baus, " + s.getSlotsTotal() + " espacos");

        ItemStack livro = new ItemStack(Items.golden_apple, 1, 1);
        livro.setTagCompound(new NBTTagCompound());
        livro.getTagCompound().setString("nome", "teste");
        ItemStack[] tipos = { new ItemStack(Blocks.stone), new ItemStack(Items.dye, 1, 4), new ItemStack(Items.dye, 1, 5),
            new ItemStack(Items.ender_pearl), new ItemStack(Items.diamond_sword, 1, 7), livro, new ItemStack(Items.golden_apple, 1, 1) };
        TreeMap<String, Long> esperado = new TreeMap<>();
        Random r = new Random(1710);
        int guardou = 0, tirou = 0, recusou = 0;
        for (int i = 0; i < 4000; i++) {
            ItemStack t = tipos[r.nextInt(tipos.length)].copy();
            rede = StorageNetworkFinder.find(w, x, y, z);
            boolean simular = r.nextInt(5) == 0;
            if (r.nextInt(10) < 6) {
                t.stackSize = 1 + r.nextInt(t.getMaxStackSize());
                ItemStack sobra = StorageLogic.insert(rede, t, simular);
                int entrou = t.stackSize - (sobra == null ? 0 : sobra.stackSize);
                if (sobra != null) recusou++;
                if (!simular) { somar(esperado, t, entrou); guardou += entrou; }
            } else {
                ItemStack saiu = StorageLogic.extract(rede, t, 1 + r.nextInt(64), simular);
                if (saiu != null && !simular) { somar(esperado, saiu, -saiu.stackSize); tirou += saiu.stackSize; }
            }
            if (!esperado.equals(contar(w, x, y, z))) {
                ok("itens no passo " + i, esperado, contar(w, x, y, z));
                break;
            }
        }
        ok("4000 operacoes sem perder nem duplicar (guardou " + guardou + ", tirou " + tirou + ", sem espaco " + recusou + "x)", esperado, contar(w, x, y, z));
        ok("bau atras da fornalha continua vazio", 0L, StorageLogic.summarize(Collections.singletonList((IInventory) w.getTileEntity(x - 2, y, z))).getItemCount());

        InventoryCrafting mesa = new InventoryCrafting(new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer p) { return true; }

            @Override
            public void onCraftMatrixChanged(IInventory i) {}
        }, 3, 3);
        for (int i = 0; i < 9; i++) mesa.setInventorySlotContents(i, new ItemStack(i == 4 ? Blocks.chest : Blocks.cobblestone));
        ItemStack feito = CraftingManager.getInstance().findMatchingRecipe(mesa, w);
        ok("receita na mesa", "1x Hub", feito != null && feito.getItem() == Item.getItemFromBlock(SccPort.storageHub) ? feito.stackSize + "x Hub" : "" + feito);

        EntityPlayer p = FakePlayerFactory.getMinecraft(w); final List<String> chat = new ArrayList<>(); EntityPlayer ouvinte = new net.minecraftforge.common.util.FakePlayer(w, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ouvinte")) { @Override public void addChatComponentMessage(net.minecraft.util.IChatComponent c) { chat.add(c.getUnformattedText()); } };
        p.inventory.setInventorySlotContents(p.inventory.currentItem, null);
        ok("clique com a mao vazia", true, SccPort.storageHub.onBlockActivated(w, x, y, z, p, 1, 0, 0, 0));
        SccPort.storageHub.onBlockActivated(w, x, y, z, ouvinte, 1, 0, 0, 0); StorageSummary agora = StorageLogic.summarize(StorageNetworkFinder.find(w, x, y, z)); long total = 0; for (long v : contar(w, x, y, z).values()) total += v; ok("mensagem do clique", "[Storage Hub: 5 inventories, " + agora.getSlotsUsed() + " / 122 slots used, " + total + " items]", chat.toString());
        p.inventory.setInventorySlotContents(p.inventory.currentItem, new ItemStack(Blocks.stone));
        ok("clique com bloco na mao deixa construir", false, SccPort.storageHub.onBlockActivated(w, x, y, z, p, 1, 0, 0, 0));

        int cx = (x >> 4) + 60, cz = z >> 4;
        w.theChunkProviderServer.loadChunk(cx, cz);
        w.setBlock(cx * 16 + 15, 200, cz * 16 + 4, SccPort.storageHub, 0, 2);
        w.theChunkProviderServer.unloadChunksIfNotNearSpawn(cx + 1, cz); w.theChunkProviderServer.unloadQueuedChunks(); ok("vizinho comeca descarregado", false, w.theChunkProviderServer.chunkExists(cx + 1, cz));
        StorageNetworkFinder.find(w, cx * 16 + 15, 200, cz * 16 + 4);
        ok("busca na borda nao carrega o vizinho", false, w.theChunkProviderServer.chunkExists(cx + 1, cz)); w.getBlock(cx * 16 + 16, 200, cz * 16 + 4); ok("controle: olhar sem cuidado carrega", true, w.theChunkProviderServer.chunkExists(cx + 1, cz));

        int gx = (x >> 4) * 16 + 32, gz = (z >> 4) * 16;
        for (int a = 0; a < 16; a++) for (int b = 0; b < 16; b++) for (int c = 0; c < 20; c++) w.setBlock(gx + a, 210 + c, gz + b, SccPort.storageHub, 0, 2);
        long t0 = System.nanoTime();
        for (int i = 0; i < 20; i++) StorageNetworkFinder.find(w, gx, 210, gz);
        System.out.println("[PROVA] tempo com 5120 hubs (para em 4096): " + (System.nanoTime() - t0) / 20000L + " microssegundos por busca");
        for (int a = 0; a < 16; a++) for (int b = 0; b < 16; b++) for (int c = 0; c < 20; c++) w.setBlock(gx + a, 210 + c, gz + b, Blocks.air, 0, 2);

        w.setBlock(x, y, z + 5, SccPort.storageHub, 0, 3);
        w.func_147480_a(x, y, z + 5, true);
        int caiu = 0;
        for (Object o : w.getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(x - 2, y - 3, z + 3, x + 3, y + 3, z + 8))) {
            ItemStack st = ((EntityItem) o).getEntityItem();
            if (st.getItem() == Item.getItemFromBlock(SccPort.storageHub)) caiu += st.stackSize;
        }
        ok("hub quebrado derruba 1 hub", 1, caiu);
        Files.write(f.toPath(), contar(w, x, y, z).toString().getBytes(StandardCharsets.UTF_8));
    }
}