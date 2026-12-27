package io.github.miguelsilvaporto.sccport.craft;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;

import net.minecraft.item.*;
import net.minecraft.item.crafting.*;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Review probe, never committed: writes every recipe we leave out. */
@Mod(modid = "scc_prova_receitas", name = "prova", version = "1", dependencies = "after:scc_unofficial")
public class ProvaReceitas {

    static int tick;
    static void diz(String t) { System.out.println("[PROVA] " + t); }
    @Mod.EventHandler public void ligou(FMLServerStartedEvent e) { FMLCommonHandler.instance().bus().register(this); }

    static String item(ItemStack s) {
        if (s == null) return "-"; if (s.getItem() == null) return "BROKEN-ITEM"; String n; try { n = s.getDisplayName(); } catch (Throwable t) { n = "?"; }
        return s.stackSize + "x " + Item.itemRegistry.getNameForObject(s.getItem()) + ":" + s.getItemDamage() + " (" + n + ")" + (s.stackTagCompound == null ? "" : " NBT " + s.stackTagCompound);
    }

    static String valor(Object o, int d) {
        if (o == null) return "-"; if (o instanceof ItemStack) return item((ItemStack) o); if (o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Item) return String.valueOf(o instanceof Item ? Item.itemRegistry.getNameForObject(o) : o);
        if (d > 3) return "..."; List<Object> l = new ArrayList<Object>();
        if (o instanceof Collection) l.addAll((Collection<?>) o); else if (o instanceof Object[]) l.addAll(Arrays.asList((Object[]) o)); else return o.getClass().getName();
        StringBuilder b = new StringBuilder("["); int i = 0; for (Object k : l) { if (i++ > 0) b.append(" | "); if (i > 10) { b.append("... ").append(l.size()).append(" in all"); break; } b.append(valor(k, d + 1)); } return b.append("]").toString();
    }

    static String campos(Object r) {
        StringBuilder b = new StringBuilder(); for (Class<?> c = r.getClass(); c != null && c != Object.class; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) { if (Modifier.isStatic(f.getModifiers())) continue; try { f.setAccessible(true); b.append(f.getName()).append("=").append(valor(f.get(r), 0)).append("; "); } catch (Throwable t) { b.append(f.getName()).append("=?; "); } }
        String s = b.toString().replace('\n', ' ').replace('\t', ' ').replace('\r', ' '); return s.length() > 3000 ? s.substring(0, 3000) + "..." : s;
    }

    @SubscribeEvent
    public void tique(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++tick != 200) return;
        try {
            RecipeSnapshot foto = RecipeSnapshot.readCraftingManager(ItemNames.registry(), OreEntries.oreDictionary()); Set<String> alcanca = new HashSet<String>(); List<RawRecipe> fora = new ArrayList<RawRecipe>(); Map<RawRecipe, String> por = new IdentityHashMap<RawRecipe, String>();
            for (RawRecipe r : foto.recipes) { if (r.kind == RawRecipe.Kind.UNSUPPORTED) { fora.add(r); por.put(r, "UNKNOWN_KIND"); } else { PreparedRecipe p = RecipeConverter.prepare(r); if (p.isSkipped()) { fora.add(r); por.put(r, "REFUSED"); } else { ItemStack o = p.recipe.getOutput(); alcanca.add(Item.itemRegistry.getNameForObject(o.getItem()) + ":" + o.getItemDamage()); } } }
            PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream("receitas-fora.tsv"), "UTF-8")); w.println("why\tclass\tresult\tsame item also made by an understood recipe\tfields");
            for (RawRecipe r : fora) { ItemStack o = null; String x; try { o = r.recipe.getRecipeOutput(); x = item(o); } catch (Throwable t) { x = "ERROR " + t; } boolean outro = o != null && o.getItem() != null && alcanca.contains(Item.itemRegistry.getNameForObject(o.getItem()) + ":" + o.getItemDamage()); w.println(por.get(r) + "\t" + r.recipeClass + "\t" + x.replace('\t', ' ').replace('\n', ' ') + "\t" + outro + "\t" + campos(r.recipe)); }
            w.close(); diz("todas " + foto.recipes.size() + ", fora " + fora.size());
        } catch (Throwable x) { diz("ERRADO " + x); x.printStackTrace(); }
        diz("FIM"); MinecraftServer.getServer().initiateShutdown();
    }
}