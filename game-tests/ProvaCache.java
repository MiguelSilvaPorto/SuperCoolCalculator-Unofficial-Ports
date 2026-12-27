package io.github.miguelsilvaporto.sccport.craft;

import java.io.File;
import java.util.*;

import net.minecraft.item.crafting.*;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Review probe, never committed. */
@Mod(modid = "scc_prova_cache", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaCache {

    static Set<Object> antes;
    static int tick;

    static void diz(String t) { System.out.println("[PROVA] " + t); }

    static Set<Object> lista() {
        Set<Object> r = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        r.addAll(CraftingManager.getInstance().getRecipeList());
        return r;
    }

    static void compara(String quando) {
        Set<Object> agora = lista();
        if (antes == null) antes = agora;
        int novas = 0, sumiram = 0;
        for (Object o : agora) if (!antes.contains(o)) novas++;
        for (Object o : antes) if (!agora.contains(o)) sumiram++;
        diz(quando + ": " + agora.size() + " receitas; desde o postInit do SCC entraram " + novas + " e sairam " + sumiram);
    }

    @Mod.EventHandler public void post(FMLPostInitializationEvent e) { compara("postInit"); }
    @Mod.EventHandler public void fim(FMLLoadCompleteEvent e) { compara("loadComplete"); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { compara("servidor ligado"); FMLCommonHandler.instance().bus().register(this); }

    static long ms(long t) { return (System.nanoTime() - t) / 1000000L; }

    @SubscribeEvent
    public void tique(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++tick != 100) return;
        try {
            RecipePreparer p = RecipePreparer.current();
            diz("do mod: " + p.getState() + " " + p.getReport());
            ItemNames nomes = ItemNames.registry();
            long t = System.nanoTime();
            RecipeSnapshot foto = RecipeSnapshot.readCraftingManager(nomes, OreEntries.oreDictionary());
            diz("ler no fio principal: " + ms(t) + " ms");
            diz("mensagem escondida: " + p.getStatusMessage());
            File f = new File("prova_receitas.cache"); f.delete();
            Map<String, Integer> quebras = new TreeMap<String, Integer>(); long tc = System.nanoTime(); int boas = 0;
            for (RawRecipe r : foto.recipes) { try { if (!RecipeConverter.prepare(r).isSkipped()) boas++; } catch (Throwable x) { StackTraceElement[] st = x.getStackTrace(); quebras.merge(x + " em " + (st.length > 0 ? st[0] : "?") + " receita " + r.recipeClass, 1, Integer::sum); } }
            diz("converter: boas " + boas + ", quebradas " + quebras.values().stream().mapToInt(i -> i).sum() + ", " + ms(tc) + " ms");
            quebras.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(8).forEach(x -> diz("   " + x.getValue() + " " + x.getKey()));
            RecipeCache a = null; try { a = RecipeCache.prepare(foto, f, nomes, null); } catch (Throwable x) { diz("ERRADO preparar tudo: " + x); StackTraceElement[] st = x.getStackTrace(); for (int i = 0; i < Math.min(14, st.length); i++) diz("      " + st[i]); }
            if (a != null) diz("1a vez " + a.getReport() + " arquivo " + f.length() / 1024 + " KB");
            if (a != null) { RecipeCache b = RecipeCache.prepare(foto, f, nomes, null); diz("2a vez " + b.getReport()); }
            Map<String, Integer> tipos = new TreeMap<String, Integer>(); int fora = 0;
            for (RawRecipe r : foto.recipes) if (r.kind == RawRecipe.Kind.UNSUPPORTED) { fora++; tipos.merge(r.recipe.getClass().getName(), 1, Integer::sum); }
            diz("tipos nao entendidos: " + fora + " de " + foto.recipes.size());
            tipos.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12).forEach(x -> diz("   " + x.getValue() + " " + x.getKey()));
            int pulou = 0; for (RawRecipe r : foto.recipes) if (r.kind != RawRecipe.Kind.UNSUPPORTED && RecipeConverter.prepare(r).isSkipped()) pulou++;
            diz("entendidas mas recusadas: " + pulou);
        } catch (Throwable x) { diz("ERRADO " + x); x.printStackTrace(); }
        diz("FIM"); MinecraftServer.getServer().initiateShutdown();
    }
}