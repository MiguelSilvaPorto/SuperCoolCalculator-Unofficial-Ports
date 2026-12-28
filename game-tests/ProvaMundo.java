package io.github.miguelsilvaporto.sccport.craft;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.storage.*;
import io.github.miguelsilvaporto.sccport.vault.*;

/** Review tool, never committed: a world written by the installed version is read by the new one. */
@Mod(modid = "scc_prova_mundo", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ProvaMundo {
    static WorldServer w; static int tick, falhas, linhas; static boolean primeira;
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static File arq() { return new File(w.getSaveHandler().getWorldDirectory(), "prova-antes.txt"); }
    static void carrega() { ChunkProviderServer c = (ChunkProviderServer) w.getChunkProvider(); for (int a = -1; a <= 4; a++) for (int b = -1; b <= linhas * 3 / 16 + 6; b++) c.loadChunk(a, b); }
    static boolean nosso(Object n) { return String.valueOf(n).startsWith("scc_") && !String.valueOf(n).startsWith("scc_prova"); }
    static List<String> nomes(Iterable<?> r) { List<String> l = new ArrayList<String>(); for (Object n : r) if (nosso(n)) l.add(String.valueOf(n)); Collections.sort(l); return l; }

    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) {
        w = MinecraftServer.getServer().worldServers[0]; primeira = !arq().exists(); linhas = 400; FMLCommonHandler.instance().bus().register(this);
        try { if (primeira) monta(); else { carrega(); compara(); } } catch (Throwable t) { falhas++; diz("ERRADO " + t); t.printStackTrace(); }
    }
    static void monta() throws Exception {
        List<String> bs = nomes(Block.blockRegistry.getKeys()), is = nomes(Item.itemRegistry.getKeys()); carrega(); int z = 0, postos = 0, cheios = 0;
        for (String n : bs) { for (int m = 0; m < 16; m++) try { if (w.setBlock(m * 3, 4, z, (Block) Block.blockRegistry.getObject(n), m, 2)) postos++; TileEntity t = w.getTileEntity(m * 3, 4, z);
            if (t instanceof TileEntityItemVault) { TileEntityItemVault v = (TileEntityItemVault) t; long a = v.insert(0, new ItemStack(Blocks.cobblestone), 5000000000L, false); ItemStack q = new ItemStack(net.minecraft.init.Items.diamond_sword); q.setStackDisplayName("Prova " + m); v.insert(1, q, 3, false); if (a > 0) cheios++; }
            else if (t instanceof IInventory) { IInventory i = (IInventory) t; for (int s = 0; s < i.getSizeInventory(); s++) if (i.getStackInSlot(s) == null && i.isItemValidForSlot(s, new ItemStack(Blocks.sand))) { i.setInventorySlotContents(s, new ItemStack(Blocks.sand, 1 + s % 20)); cheios++; } i.markDirty(); }
        } catch (Throwable x) { diz("nao coube " + n + " " + m + " " + x); } z += 3; }
        int c = 0; TileEntityChest b = null; for (String n : is) for (int d = 0; d < 6; d++) { if (c % 27 == 0) { w.setBlock(c / 27 % 16 * 3, 4, z + c / 27 / 16 * 3, Blocks.chest, 2, 2); b = (TileEntityChest) w.getTileEntity(c / 27 % 16 * 3, 4, z + c / 27 / 16 * 3); } b.setInventorySlotContents(c++ % 27, new ItemStack((Item) Item.itemRegistry.getObject(n), 1, d)); }
        diz("primeira vez: " + bs.size() + " blocos, " + is.size() + " itens, postos " + postos + ", cheios " + cheios + ", itens em baus " + c);
    }
    static String nome(ItemStack q) { return q == null ? "-" : Item.itemRegistry.getNameForObject(q.getItem()) + "/" + q.getItemDamage() + "x" + q.stackSize + (q.hasTagCompound() ? q.getTagCompound().toString() : ""); }
    static List<String> retrato() {
        List<String> l = new ArrayList<String>(); carrega();
        for (int z = 0; z < linhas * 3; z++) for (int x = 0; x < 48; x += 3) { Block b = w.getBlock(x, 4, z); if (b == Blocks.air) continue; TileEntity t = w.getTileEntity(x, 4, z); StringBuilder s = new StringBuilder(x + " " + z + "\t" + Block.blockRegistry.getNameForObject(b) + "/" + w.getBlockMetadata(x, 4, z) + "\t" + (t == null ? "-" : t.getClass().getSimpleName()) + "\t");
            if (t instanceof TileEntityItemVault) { TileEntityItemVault v = (TileEntityItemVault) t; for (int i = 0; i < v.getSlotCount(); i++) if (v.getCount(i) > 0) s.append(nome(v.getPrototype(i))).append('*').append(v.getCount(i)).append(' '); }
            else if (t instanceof IInventory) { IInventory v = (IInventory) t; for (int i = 0; i < v.getSizeInventory(); i++) if (v.getStackInSlot(i) != null) s.append(i).append('=').append(nome(v.getStackInSlot(i))).append(' '); }
            l.add(s.toString()); }
        return l;
    }
    static void compara() throws Exception {
        List<String> a = Files.readAllLines(arq().toPath(), StandardCharsets.UTF_8), b = retrato(); Set<String> tem = new HashSet<String>(b); int certo = 0; for (String s : a) if (tem.contains(s)) certo++; else if (falhas++ < 25) { diz("ERRADO antes  " + s); String q = s.substring(0, s.indexOf('\t') + 1); for (String k : b) if (k.startsWith(q)) diz("       agora " + k); }
        long cofres = 0; for (String s : b) if (s.contains("TileEntityItemVault") && s.contains("*")) cofres++; diz("segunda vez: linhas antes " + a.size() + " agora " + b.size() + " iguais " + certo + ", cofres com itens " + cofres);
    }
    @SubscribeEvent public void t(TickEvent.ServerTickEvent e) { if (e.phase != TickEvent.Phase.END) return; if (++tick % 20 == 0) carrega(); if (tick == 300) { diz("300 tiques sem cair"); if (!primeira) diz("FIM falhas=" + falhas); MinecraftServer.getServer().initiateShutdown(); } }
    @Mod.EventHandler public void para(FMLServerStoppingEvent e) { if (primeira) try { List<String> l = retrato(); Files.write(arq().toPath(), l, StandardCharsets.UTF_8); diz("retrato gravado " + l.size()); } catch (Throwable x) { diz("ERRADO " + x); } }
}
