package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.*;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.*;
import net.minecraftforge.common.util.*;
import net.minecraftforge.oredict.OreDictionary;
import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Review probe, never committed: a real GregTech cable next to our blocks. */
@Mod(modid = "scc_prova_energia", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ProvaEnergia {
    static int tick, falhas, x, y = 200, z; static WorldServer w; static TileEntity[] cabo = new TileEntity[3], alvo = new TileEntity[3]; static int[] antes = new int[3];
    static final String[] NOMES = { "scc_unofficial:calculator_controller", "scc_unofficial:energy_storage", "scc_unofficial:star_quarry" };
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    static void ok(String n, Object e, Object v) { boolean c = e.equals(v); if (!c) falhas++; diz((c ? "CERTO " : "ERRADO ") + n + ": esperado " + e + ", veio " + v); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }
    static Object chama(Object o, String n, Object... a) throws Exception { for (Method m : o.getClass().getMethods()) if (m.getName().equals(n) && m.getParameterTypes().length == a.length) { m.setAccessible(true); return m.invoke(o, a); } throw new NoSuchMethodException(n); }
    static int tem(TileEntity t) { return ((cofh.api.energy.IEnergyReceiver) t).getEnergyStored(ForgeDirection.WEST); }
    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return; tick++;
        try {
            if (tick == 60) { w = MinecraftServer.getServer().worldServerForDimension(0); ChunkCoordinates p = w.getSpawnPoint(); x = p.posX; z = p.posZ; EntityPlayer f = FakePlayerFactory.getMinecraft(w); ItemStack fio = OreDictionary.getOres("cableGt01Tin").get(0).copy(); diz("cabo " + fio.getDisplayName());
                for (int i = 0; i < 3; i++) { int zz = z + i * 4; for (int k = -1; k < 3; k++) w.setBlock(x + k, y, zz, Blocks.air, 0, 3); w.setBlock(x + 1, y, zz, Block.getBlockFromName(NOMES[i]), 0, 3); alvo[i] = w.getTileEntity(x + 1, y, zz); ok(NOMES[i] + " se declara para outros mods", true, alvo[i] instanceof cofh.api.energy.IEnergyReceiver);
                    ((ItemBlock) fio.getItem()).placeBlockAt(fio.copy(), f, w, x, y, zz, 5, 0.5F, 0.5F, 0.5F, 0); cabo[i] = w.getTileEntity(x, y, zz); } }
            if (tick == 90) for (int i = 0; i < 3; i++) { Object mte = chama(cabo[i], "getMetaTileEntity"); ok("cabo aceita ligar em " + NOMES[i], true, chama(mte, "canConnect", ForgeDirection.EAST, alvo[i])); Object veio = chama(mte, "connect", ForgeDirection.EAST); diz("ligou " + veio + ", lados " + chama(cabo[i], "getConnections")); chama(mte, "connect", ForgeDirection.WEST); antes[i] = tem(alvo[i]); }
            if (tick > 120 && tick <= 220) for (int i = 0; i < 3; i++) chama(cabo[i], "injectEnergyUnits", ForgeDirection.WEST, 32L, 1L);
            if (tick == 240) { for (int i = 0; i < 3; i++) { int g = tem(alvo[i]) - antes[i]; diz(NOMES[i] + " recebeu " + g + " FE de 3200 EU pelo cabo"); ok(NOMES[i] + " recebeu energia", true, g > 1000); } diz("FIM falhas=" + falhas); for (int i = 0; i < 3; i++) for (int k = -1; k < 3; k++) w.setBlock(x + k, y, z + i * 4, Blocks.air, 0, 3); MinecraftServer.getServer().initiateShutdown(); }
        } catch (Throwable t) { falhas++; diz("ERRADO excecao no tique " + tick + " " + t + " " + t.getCause()); t.printStackTrace(); if (tick < 239) tick = 239; else MinecraftServer.getServer().initiateShutdown(); }
    }
}
