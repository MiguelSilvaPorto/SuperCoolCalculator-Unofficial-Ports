package io.github.miguelsilvaporto.sccport.craft;

import java.util.*;

import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.*;
import io.github.miguelsilvaporto.sccport.processing.*;
import io.github.miguelsilvaporto.sccport.sky.*;
import io.github.miguelsilvaporto.sccport.storage.*;
import io.github.miguelsilvaporto.sccport.vault.*;

/** Review tool, never committed: opens the finished map again and counts what survived. */
@Mod(modid = "scc_prova_mapa", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ConfereMapa {

    int tick;
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }
    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++; WorldServer w = MinecraftServer.getServer().worldServerForDimension(0);
        if (tick % 40 == 20) { net.minecraft.world.gen.ChunkProviderServer c = (net.minecraft.world.gen.ChunkProviderServer) w.getChunkProvider(); for (int a = -3; a <= 11; a++) for (int b = -3; b <= 13; b++) c.loadChunk(a, b); }
        w.resetUpdateEntityTick(); if (tick != 400) return;
        try {
            Map<String, Integer> k = new TreeMap<String, Integer>(); int maquina = 0, sem = 0, montadas = 0; Set<Object> redes = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
            List<Object> todos = new ArrayList<Object>(); for (int a = -3; a <= 11; a++) for (int b = -3; b <= 13; b++) todos.addAll(w.getChunkFromChunkCoords(a, b).chunkTileEntityMap.values());
            for (Object o : todos) { TileEntity t = (TileEntity) o; String c = t.getClass().getName(); if (!c.contains("sccport")) continue; String n = t.getClass().getSimpleName(); k.put(n, k.containsKey(n) ? k.get(n) + 1 : 1);
                if (t instanceof TileEntityProcessingCalculator) { if (((TileEntityProcessingCalculator) t).machineInFront() == null) sem++; else maquina++; }
                if (t instanceof TileEntityStarForge && ((TileEntityStarForge) t).isFormed()) montadas++; if (t instanceof TileEntitySkyHarvester && ((TileEntitySkyHarvester) t).core().formed()) montadas++;
                if (t instanceof TileEntityEnergyVault) { NetworkView v = NetworkCache.view(w, t.xCoord, t.yCoord - 1, t.zCoord); long total = 0; for (Long q : v.list().values()) total += q; diz("rede em " + t.xCoord + " " + t.zCoord + " nos " + v.nodeCount() + " tipos " + v.list().size() + " itens " + total + " energia " + ((TileEntityEnergyVault) t).fillUsed()); } }
            for (Map.Entry<String, Integer> q : k.entrySet()) diz("bloco " + q); diz("processing com maquina " + maquina + " sem " + sem + ", forja e colheita montadas " + montadas);
        } catch (Throwable t) { diz("ERRADO " + t); t.printStackTrace(); }
        diz("FIM"); MinecraftServer.getServer().initiateShutdown();
    }
}
