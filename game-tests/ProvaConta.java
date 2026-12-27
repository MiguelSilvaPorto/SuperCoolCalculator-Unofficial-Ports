package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.*;
import java.util.*;

import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.processing.*;

/** Review tool, never committed: counts what GregTech has and what our reader takes, list by list. */
@Mod(modid = "scc_prova_conta", name = "prova", version = "1", dependencies = "after:scc_unofficial;after:gregtech")
public class ProvaConta {

    int tick;
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }
    static Object f(Object o, String n) { for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try { Field k = c.getDeclaredField(n); k.setAccessible(true); return k.get(o); } catch (NoSuchFieldException x) { } catch (Throwable x) { return null; } return null; }
    static boolean liga(Object o, String n) { return Boolean.TRUE.equals(f(o, n)); }
    @SubscribeEvent public void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++tick != 100) return;
        try { conta(); } catch (Throwable t) { diz("ERRADO " + t); t.printStackTrace(); }
        MinecraftServer.getServer().initiateShutdown();
    }
    static void conta() throws Exception {
        Set<Object> vistas = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (Field c : Class.forName("gregtech.api.recipe.RecipeMaps").getFields()) if (Modifier.isStatic(c.getModifiers()) && c.getType().getName().equals("gregtech.api.recipe.RecipeMap")) vistas.add(c.get(null));
        Map<?, ?> mapas = (Map<?, ?>) Class.forName("gregtech.api.recipe.RecipeMap").getField("ALL_RECIPE_MAPS").get(null);
        long[] s = new long[12]; int foraMapas = 0; List<String> linhas = new ArrayList<String>();
        for (Map.Entry<?, ?> m : mapas.entrySet()) {
            Object mapa = m.getValue(); Collection<?> todas = (Collection<?>) mapa.getClass().getMethod("getAllRecipes").invoke(mapa); boolean dentro = vistas.contains(mapa); if (!dentro) foraMapas++;
            long[] n = new long[12];
            for (Object r : todas) {
                n[0]++; TaughtRecipe t = GregTechRecipes.convert(r, "x", "x");
                ItemStack[] so = (ItemStack[]) f(r, "mOutputs"); FluidStack[] fo = (FluidStack[]) f(r, "mFluidOutputs"); int itens = 0; if (so != null) for (ItemStack a : so) if (a != null) itens++; int liq = 0; if (fo != null) for (FluidStack a : fo) if (a != null) liq++;
                if (t != null) { n[1]++; if (itens > 1) n[7]++; if (liq > 0) n[8]++; }
                else if (liga(r, "mFakeRecipe") || Boolean.FALSE.equals(f(r, "mEnabled"))) n[2]++;
                else if (liga(r, "mHidden")) n[3]++;
                else if (itens == 0 && liq > 0) n[4]++;
                else if (itens == 0) n[5]++;
                else n[6]++;
            }
            for (int i = 0; i < 9; i++) s[i] += n[i]; if (!dentro) { s[9] += n[0]; s[10] += n[1]; }
            if (n[0] > 0) linhas.add(String.format("%08d", n[0]) + " " + m.getKey() + (dentro ? "" : " [LISTA QUE NAO LEMOS]") + " total " + n[0] + " lidas " + n[1] + " enfeite " + n[2] + " escondidas " + n[3] + " so liquido " + n[4] + " sem saida " + n[5] + " outras " + n[6]);
        }
        diz("CONTA listas " + mapas.size() + ", fora da nossa busca " + foraMapas + "; receitas " + s[0] + ", convertidas " + s[1] + ", de enfeite " + s[2] + ", escondidas " + s[3] + ", so liquido " + s[4] + ", sem saida " + s[5] + ", outras recusadas " + s[6]);
        diz("CONTA nas listas que nao lemos: " + s[9] + " receitas, " + s[10] + " convertiveis; lidas com mais de uma saida " + s[7] + "; lidas que tambem dao liquido " + s[8]);
        try { Collection<?> al = (Collection<?>) f2(Class.forName("gregtech.api.util.GTRecipe$RecipeAssemblyLine"), "sAssemblylineRecipes"); diz("CONTA linha de montagem " + al.size()); } catch (Throwable t) { diz("linha de montagem " + t); }
        Collections.sort(linhas, Collections.reverseOrder()); for (String l : linhas) diz(l.substring(9));
        diz("FIM falhas=0");
    }
    static Object f2(Class<?> c, String n) throws Exception { Field k = c.getDeclaredField(n); k.setAccessible(true); return k.get(null); }
}
