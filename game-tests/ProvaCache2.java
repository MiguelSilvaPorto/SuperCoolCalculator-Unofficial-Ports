package io.github.miguelsilvaporto.sccport.craft;

import java.util.*;

import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.*;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Review probe, never committed: watches the mod's own preparation, as a player would get it. */
@Mod(modid = "scc_prova_cache", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaCache2 {

    static int tick, prontoEm = -1, prontos; static long inicio, t0, scc, piorScc, somaScc, piorTique; static int acima5, acima50; static String antes = "";
    static final List<Long> depois = new ArrayList<Long>();
    static void diz(String t) { System.out.println("[PROVA] " + t); }

    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { inicio = System.nanoTime(); FMLCommonHandler.instance().bus().register(this); diz("servidor ligado, " + CraftingManager.getInstance().getRecipeList().size() + " receitas"); }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public void a(TickEvent.ServerTickEvent e) { if (e.phase == TickEvent.Phase.START) t0 = System.nanoTime(); scc = System.nanoTime(); }

    @SubscribeEvent(priority = EventPriority.LOWEST) public void b(TickEvent.ServerTickEvent e) {
        long d = System.nanoTime() - scc;
        if (prontoEm < 0) { piorScc = Math.max(piorScc, d); somaScc += d; if (d > 5000000L) acima5++; if (d > 50000000L) acima50++; }
        if (e.phase != TickEvent.Phase.END) return;
        tick++; if (prontoEm < 0) piorTique = Math.max(piorTique, System.nanoTime() - t0); else depois.add(d);
        RecipePreparer p = RecipePreparer.current(); String st = p == null ? "nenhum" : p.getState() + "";
        if (!st.equals(antes)) { antes = st; diz("tique " + tick + ", " + (System.nanoTime() - inicio) / 1000000L + " ms: " + st + ", lista com " + CraftingManager.getInstance().getRecipeList().size() + (p == null ? "" : "; aviso ao jogador: " + p.getStatusMessage()));
            if (p != null && p.isReady()) { prontos++; prontoEm = tick; diz(String.format("PRONTO %d: soma no fio principal %.0f ms, pior tique do mod %.1f ms, acima de 5 ms %d, acima de 50 ms %d, pior tique do servidor %.0f ms", prontos, somaScc / 1e6, piorScc / 1e6, acima5, acima50, piorTique / 1e6)); diz(p.getReport()); }
            else prontoEm = -1; }
        if (prontoEm > 0 && tick > prontoEm + 300 || tick > 6000) { fim(p); diz("FIM"); MinecraftServer.getServer().initiateShutdown(); FMLCommonHandler.instance().bus().unregister(this); }
    }

    static void fim(RecipePreparer p) {
        try {
            if (p == null || p.getCache() == null) { diz("ERRADO sem receitas: " + (p == null ? "" : p.getNotReadyReason() + " " + p.getLastFailure())); return; }
            RecipeCache c = p.getCache(); long s = 0, pior = 0; for (long d : depois) { s += d; pior = Math.max(pior, d); }
            diz("lista final " + CraftingManager.getInstance().getRecipeList().size() + "; no cache " + c.getRecipeCount() + ", usaveis " + c.getUsableRecipeCount() + ", fora " + c.getLeftOutCount() + ", tipo desconhecido " + c.getUnknownCount() + ", recusadas " + c.getRefusedCount() + ", com erro " + c.getFailedCount() + ", primeira falha " + c.getFirstFailure());
            diz(String.format("depois de pronto: media %.3f ms por tique, pior %.2f ms", s / 1e6 / Math.max(1, depois.size()), pior / 1e6));
            Map<String, Integer> k = c.getUnknownKinds(); k.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(8).forEach(x -> diz("   " + x.getValue() + " " + x.getKey()));
        } catch (Throwable x) { diz("ERRADO " + x); x.printStackTrace(); }
    }
}