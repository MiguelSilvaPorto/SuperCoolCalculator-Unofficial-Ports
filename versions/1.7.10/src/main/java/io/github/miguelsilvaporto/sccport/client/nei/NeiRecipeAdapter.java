/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reflective Not Enough Items adapter for the Star Forge, Star Anvil and Sky Harvester pages.
 * Loaded only after Loader.isModLoaded("NotEnoughItems") returns true; all NEI types stay as
 * strings so the mod builds and runs without NEI and a dedicated server never loads this class.
 * Page data and layout adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/jei/StarForgingCategory.java, compat/jei/StarAnvilCategory.java and
 * compat/emi/StarForgingEmi.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.nei;

import java.awt.Point;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.ForgeText;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.nei.NeiPage;
import io.github.miguelsilvaporto.sccport.nei.NeiRecipePages;
import io.github.miguelsilvaporto.sccport.sky.SkyText;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;

@SideOnly(Side.CLIENT)
public final class NeiRecipeAdapter {

    private static Class<?> craftingInterface;
    private static Class<?> usageInterface;
    private static boolean warned;

    private NeiRecipeAdapter() {}

    public static boolean install() throws Exception {
        craftingInterface = Class.forName("codechicken.nei.recipe.ICraftingHandler");
        usageInterface = Class.forName("codechicken.nei.recipe.IUsageHandler");
        Class<?> recipeHandlerInterface = Class.forName("codechicken.nei.recipe.IRecipeHandler");
        Class<?> api = Class.forName("codechicken.nei.api.API");
        Method registerCrafting = api.getMethod("registerRecipeHandler", craftingInterface);
        Method registerUsage = api.getMethod("registerUsageHandler", usageInterface);

        NeiRecipePages pages = NeiRecipePages.shared();
        for (NeiPage.Kind kind : NeiPage.Kind.values()) {
            Handler template = new Handler(kind, null, pages);
            Object proxy = Proxy.newProxyInstance(
                NeiRecipeAdapter.class.getClassLoader(),
                new Class<?>[] { craftingInterface, usageInterface },
                template);
            registerCrafting.invoke(null, proxy);
            registerUsage.invoke(null, proxy);
            ItemStack catalyst = pages.catalyst(kind);
            registerHandlerInfo(kind, pages.handlerId(kind), template.width(), template.height(), catalyst);
            if (catalyst != null) {
                try {
                    api.getMethod("addRecipeCatalyst", ItemStack.class, recipeHandlerInterface)
                        .invoke(null, catalyst, proxy);
                } catch (NoSuchMethodException missingOverload) {
                    api.getMethod("addRecipeCatalyst", ItemStack.class, String.class)
                        .invoke(null, catalyst, pages.handlerId(kind));
                }
            }
        }
        return true;
    }

    private static void warnOnce(String message, Throwable error) {
        if (!warned) {
            warned = true;
            SccPort.LOG.warn(message + ": {}", error == null ? "unknown error" : error.toString());
        }
    }

    @SuppressWarnings("unchecked")
    private static void registerHandlerInfo(NeiPage.Kind kind, String handlerId, int width, int height,
        ItemStack icon) {
        try {
            Class<?> tab = Class.forName("codechicken.nei.recipe.GuiRecipeTab");
            Field mapField = tab.getDeclaredField("handlerMap");
            mapField.setAccessible(true);
            Object map = mapField.get(null);
            if (!(map instanceof Map)) {
                return;
            }
            Class<?> infoClass = Class.forName("codechicken.nei.recipe.HandlerInfo");
            Constructor<?> constructor = infoClass
                .getConstructor(String.class, String.class, String.class, boolean.class, String.class);
            Object info = constructor.newInstance(handlerId, "Super Cool Calculator", SccPort.MODID, Boolean.FALSE, "");
            infoClass.getMethod("setHandlerDimensions", int.class, int.class)
                .invoke(info, Integer.valueOf(width), Integer.valueOf(height));
            String iconName = icon == null ? null : Item.itemRegistry.getNameForObject(icon.getItem());
            if (iconName != null) {
                // Without an item the tab shows the first two letters of the page name.
                infoClass.getMethod("setItem", String.class, String.class)
                    .invoke(info, iconName + ":" + icon.getItemDamage(), "");
            }
            ((Map<Object, Object>) map).put(handlerId, info);
            // NEI empties the first map when it reads its own list and then adds this second one again.
            Object kept = tab.getField("handlerAdderFromIMC")
                .get(null);
            if (kept instanceof Map) {
                ((Map<Object, Object>) kept).put(handlerId, info);
            }
        } catch (Throwable error) {
            warnOnce("Could not register NEI handler info for " + kind, error);
        }
    }

    private static boolean isFacadeCross(NeiPage page) {
        return page != null && page.id()
            .contains(":cross:");
    }

    static int slotX(NeiPage.Kind kind, NeiPage page, int slot) {
        if (kind == NeiPage.Kind.STAR_FORGING) {
            return 5;
        }
        if (kind == NeiPage.Kind.STAR_ANVIL) {
            if (page != null && page.slots()
                .size() >= 3) {
                return slot == 0 ? 5 : slot == 1 ? 27 : slot == 2 ? 49 : 100;
            }
            return slot == 0 ? 5 : slot == 1 ? 33 : 100;
        }
        if (kind == NeiPage.Kind.FACADE) {
            if (isFacadeCross(page)) {
                if (slot == 0) {
                    return 27;
                }
                if (slot == 1) {
                    return 5;
                }
                if (slot == 2) {
                    return 49;
                }
                if (slot == 3) {
                    return 27;
                }
                return 27;
            }
            return slot == 0 ? 5 : 27;
        }
        return slot == 0 ? 5 : 100;
    }

    static int slotY(NeiPage.Kind kind, NeiPage page, int slot) {
        if (kind == NeiPage.Kind.STAR_FORGING) {
            return slot == 0 ? 4 : 24;
        }
        if (kind == NeiPage.Kind.STAR_ANVIL) {
            return 12;
        }
        if (kind == NeiPage.Kind.FACADE) {
            if (isFacadeCross(page)) {
                if (slot == 0) {
                    return 4;
                }
                if (slot == 1 || slot == 2 || slot == 4) {
                    return 24;
                }
                return 44;
            }
            return 20;
        }
        return kind == NeiPage.Kind.CRADLE ? 8 : 12;
    }

    static int resultX(NeiPage.Kind kind) {
        return kind == NeiPage.Kind.STAR_FORGING ? 70 : kind == NeiPage.Kind.FACADE ? 90 : 100;
    }

    static int resultY(NeiPage.Kind kind, NeiPage page) {
        if (kind == NeiPage.Kind.STAR_FORGING) {
            return 14;
        }
        if (kind == NeiPage.Kind.FACADE) {
            return isFacadeCross(page) ? 24 : 20;
        }
        return kind == NeiPage.Kind.CRADLE ? 8 : 12;
    }

    private static final class Handler implements InvocationHandler {

        private final NeiPage.Kind kind;
        private final List<NeiPage> loadedPages;
        private final NeiRecipePages index;
        private final Map<Integer, List<Object>> ingredientCache = new ConcurrentHashMap<Integer, List<Object>>();
        private final Map<Integer, Object> resultCache = new ConcurrentHashMap<Integer, Object>();

        Handler(NeiPage.Kind kind, List<NeiPage> loadedPages, NeiRecipePages index) {
            this.kind = kind;
            this.loadedPages = loadedPages;
            this.index = index;
        }

        private List<NeiPage> pages() {
            return loadedPages == null ? Collections.<NeiPage>emptyList() : loadedPages;
        }

        private NeiPage pageAt(int recipeIndex) {
            List<NeiPage> pages = pages();
            return recipeIndex >= 0 && recipeIndex < pages.size() ? pages.get(recipeIndex) : null;
        }

        private Object handlerFor(List<NeiPage> pages) {
            Handler loaded = new Handler(kind, pages, index);
            return Proxy.newProxyInstance(
                NeiRecipeAdapter.class.getClassLoader(),
                new Class<?>[] { craftingInterface, usageInterface },
                loaded);
        }

        private Object lookup(String inputId, Object[] args, boolean usage) {
            List<NeiPage> selected = resolve(inputId, args, usage);
            return handlerFor(selected);
        }

        private List<NeiPage> resolve(String inputId, Object[] args, boolean usage) {
            if (inputId == null) {
                return Collections.emptyList();
            }
            String handlerId = index.handlerId(kind);
            if (handlerId.equals(inputId) || "all".equals(inputId)) {
                return index.pages(kind);
            }
            if ("item".equals(inputId)) {
                Object[] varargs = args != null && args.length > 1 && args[1] instanceof Object[] ? (Object[]) args[1]
                    : (args != null && args.length > 1 ? new Object[] { args[1] } : new Object[0]);
                ItemStack target = firstStack(varargs);
                if (target != null) {
                    return usage ? index.forUsage(kind, target) : index.forResult(kind, target);
                }
            }
            return Collections.emptyList();
        }

        private static ItemStack firstStack(Object[] values) {
            if (values == null) {
                return null;
            }
            for (Object value : values) {
                if (value instanceof ItemStack) {
                    return (ItemStack) value;
                }
                if (value instanceof Object[]) {
                    ItemStack nested = firstStack((Object[]) value);
                    if (nested != null) {
                        return nested;
                    }
                }
            }
            return null;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "SccNei" + kind + (loadedPages == null ? "Template" : "Page");
            }
            if ("hashCode".equals(name)) {
                return Integer.valueOf(System.identityHashCode(proxy));
            }
            if ("equals".equals(name)) {
                return Boolean.valueOf(args != null && args.length > 0 && proxy == args[0]);
            }
            try {
                if ("getHandlerId".equals(name)) {
                    return index.handlerId(kind);
                }
                if ("getRecipeName".equals(name) || "getRecipeTabName".equals(name)) {
                    return recipeName();
                }
                if ("getOverlayIdentifier".equals(name)) {
                    return null;
                }
                if ("getRecipeWidth".equals(name)) {
                    return Integer.valueOf(width());
                }
                if ("getRecipeHeight".equals(name)) {
                    return Integer.valueOf(height());
                }
                if ("numRecipes".equals(name)) {
                    return Integer.valueOf(pages().size());
                }
                if ("getRecipeHandler".equals(name)) {
                    return lookup(stringArg(args, 0), args, false);
                }
                if ("getUsageHandler".equals(name) || "getUsageAndCatalystHandler".equals(name)) {
                    return lookup(stringArg(args, 0), args, true);
                }
                if ("newInstance".equals(name)) {
                    return handlerFor(Collections.<NeiPage>emptyList());
                }
                if ("getIngredientStacks".equals(name)) {
                    return ingredientStacks(intArg(args, 0, -1));
                }
                if ("getResultStack".equals(name)) {
                    Object result = resultStack(intArg(args, 0, -1));
                    return result;
                }
                if ("getResultStacks".equals(name)) {
                    Object result = resultStack(intArg(args, 0, -1));
                    return result == null ? new ArrayList<Object>()
                        : new ArrayList<Object>(Collections.singletonList(result));
                }
                if ("getOtherStacks".equals(name) || "getAuxiliaryStacks".equals(name)) {
                    return new ArrayList<Object>();
                }
                if ("getSearchStacks".equals(name)) {
                    return searchStacks(args);
                }
                if ("getSearchText".equals(name)) {
                    NeiPage page = pageAt(intArg(args, 0, -1));
                    List<String> text = new ArrayList<String>();
                    if (page != null) {
                        text.add(page.id());
                        text.add(page.resultName());
                    }
                    return text;
                }
                if ("recipiesPerPage".equals(name)) {
                    return Integer.valueOf(1);
                }
                if ("drawBackground".equals(name)) {
                    drawBackground(intArg(args, 0, -1));
                    return null;
                }
                if ("drawForeground".equals(name)) {
                    drawForeground(intArg(args, 0, -1));
                    return null;
                }
                if ("mouseClicked".equals(name)) {
                    return Boolean.valueOf(
                        mouseClicked(
                            args == null || args.length == 0 ? null : args[0],
                            intArg(args, 1, 0),
                            intArg(args, 2, -1)));
                }
                if ("handleTooltip".equals(name)) {
                    return handleTooltip(
                        args == null || args.length == 0 ? null : args[0],
                        listArg(args, 1),
                        intArg(args, 2, -1));
                }
                if ("handleItemTooltip".equals(name)) {
                    return handleItemTooltip(
                        args != null && args.length > 1 && args[1] instanceof ItemStack ? (ItemStack) args[1] : null,
                        listArg(args, 2),
                        intArg(args, 3, -1));
                }
                if ("onUpdate".equals(name)) {
                    return null;
                }
                if ("hasOverlay".equals(name) || "keyTyped".equals(name) || "mouseScrolled".equals(name)) {
                    return Boolean.FALSE;
                }
                if ("getOverlayRenderer".equals(name) || "getOverlayHandler".equals(name)) {
                    return null;
                }
            } catch (Throwable error) {
                warnOnce("NEI recipe page failed for " + kind + " (" + name + ")", error);
            }
            return fallback(method.getReturnType());
        }

        private String recipeName() {
            if (kind == NeiPage.Kind.STAR_FORGING) {
                return ForgeText.tr("scc.jei.star_forging", "Star Forge");
            }
            if (kind == NeiPage.Kind.STAR_ANVIL) {
                return ForgeText.tr("scc.jei.star_anvil", "Star Anvil");
            }
            if (kind == NeiPage.Kind.FACADE) {
                return ForgeText.tr("item.facade.name", "Facade");
            }
            if (kind == NeiPage.Kind.CRADLE) {
                return ForgeText.tr("scc.gui.cradle.title", "Stellar Cradle");
            }
            return ForgeText.tr("scc.nei.harvester", "Sky Harvester");
        }

        private int width() {
            if (kind == NeiPage.Kind.STAR_FORGING) {
                return 132;
            }
            if (kind == NeiPage.Kind.STAR_ANVIL) {
                return 136;
            }
            return 132;
        }

        private int height() {
            if (kind == NeiPage.Kind.STAR_FORGING) {
                return 52;
            }
            if (kind == NeiPage.Kind.STAR_ANVIL) {
                return 48;
            }
            if (kind == NeiPage.Kind.FACADE) {
                return 68;
            }
            if (kind == NeiPage.Kind.CRADLE) {
                return 40;
            }
            return 50;
        }

        private List<Object> ingredientStacks(int recipeIndex) {
            NeiPage page = pageAt(recipeIndex);
            if (page == null) {
                return new ArrayList<Object>();
            }
            Integer key = Integer.valueOf(recipeIndex);
            List<Object> cached = ingredientCache.get(key);
            if (cached == null) {
                synchronized (ingredientCache) {
                    cached = ingredientCache.get(key);
                    if (cached == null) {
                        List<Object> created = new ArrayList<Object>();
                        List<NeiPage.Slot> slots = page.slots();
                        for (int i = 0; i < slots.size(); i++) {
                            Object positioned = positioned(
                                slots.get(i)
                                    .stacks(),
                                slotX(kind, page, i),
                                slotY(kind, page, i));
                            if (positioned != null) {
                                created.add(positioned);
                            }
                        }
                        cached = Collections.unmodifiableList(created);
                        ingredientCache.put(key, cached);
                    }
                }
            }
            return new ArrayList<Object>(cached);
        }

        private Object resultStack(int recipeIndex) {
            NeiPage page = pageAt(recipeIndex);
            if (page == null) {
                return null;
            }
            Integer key = Integer.valueOf(recipeIndex);
            Object cached = resultCache.get(key);
            if (cached == null) {
                synchronized (resultCache) {
                    cached = resultCache.get(key);
                    if (cached == null) {
                        cached = positioned(
                            Collections.singletonList(page.result()),
                            resultX(kind),
                            resultY(kind, page));
                        if (cached != null) {
                            resultCache.put(key, cached);
                        }
                    }
                }
            }
            return cached;
        }

        private static Object positioned(List<ItemStack> stacks, int x, int y) {
            if (stacks == null || stacks.isEmpty()) {
                return null;
            }
            ItemStack[] copies = new ItemStack[stacks.size()];
            for (int i = 0; i < copies.length; i++) {
                copies[i] = stacks.get(i)
                    .copy();
            }
            Object value = copies.length == 1 ? copies[0] : copies;
            try {
                Class<?> type = Class.forName("codechicken.nei.PositionedStack");
                Constructor<?> constructor = type.getConstructor(Object.class, int.class, int.class);
                return constructor.newInstance(value, Integer.valueOf(x), Integer.valueOf(y));
            } catch (Throwable error) {
                warnOnce("Could not create an NEI positioned stack", error);
                return null;
            }
        }

        private List<Object> searchStacks(Object[] args) {
            if (args == null || args.length < 2) {
                return new ArrayList<Object>();
            }
            String role = String.valueOf(args[1]);
            int recipeIndex = intArg(args, 0, -1);
            if ("INPUT".equals(role)) {
                return ingredientStacks(recipeIndex);
            }
            if ("OUTPUT".equals(role)) {
                Object result = resultStack(recipeIndex);
                List<Object> list = new ArrayList<Object>();
                if (result != null) {
                    list.add(result);
                }
                return list;
            }
            return new ArrayList<Object>();
        }

        private void drawBackground(int recipeIndex) {
            NeiPage page = pageAt(recipeIndex);
            if (page == null) {
                return;
            }
            try {
                beginGl();
                if (kind == NeiPage.Kind.STAR_FORGING) {
                    drawSlot(5, 4);
                    drawSlot(5, 24);
                    drawSlot(70, 14);
                    drawArrow(
                        31,
                        16,
                        59,
                        27,
                        0xFF000000 | page.tier()
                            .color());
                } else if (kind == NeiPage.Kind.STAR_ANVIL) {
                    if (page.slots()
                        .size() >= 3) {
                        drawSlot(5, 12);
                        drawSlot(27, 12);
                        drawSlot(49, 12);
                        drawSlot(100, 12);
                        drawArrow(
                            69,
                            15,
                            91,
                            26,
                            0xFF000000 | page.tier()
                                .color());
                    } else {
                        drawSlot(5, 12);
                        drawSlot(33, 12);
                        drawSlot(100, 12);
                        drawArrow(
                            57,
                            15,
                            91,
                            26,
                            0xFF000000 | page.tier()
                                .color());
                    }
                } else if (kind == NeiPage.Kind.CRADLE) {
                    drawSlot(5, 8);
                    drawSlot(100, 8);
                    drawArrow(
                        34,
                        8,
                        65,
                        26,
                        0xFF000000 | (page.result()
                            .getItem() == io.github.miguelsilvaporto.sccport.forge.ForgeMaterials.CHRONON ? 0x5FF0F0
                                : 0xF0C040));
                } else if (kind == NeiPage.Kind.FACADE) {
                    if (isFacadeCross(page)) {
                        int[] xs = { 5, 27, 49 };
                        int[] ys = { 4, 24, 44 };
                        for (int yi = 0; yi < ys.length; yi++) {
                            for (int xi = 0; xi < xs.length; xi++) {
                                drawSlot(xs[xi], ys[yi]);
                            }
                        }
                        drawSlot(90, 24);
                        drawArrow(68, 16, 86, 29, 0xFF404040);
                    } else {
                        drawSlot(5, 20);
                        drawSlot(27, 20);
                        drawSlot(90, 20);
                        drawArrow(48, 16, 86, 29, 0xFF404040);
                    }
                } else {
                    drawSlot(5, 12);
                    drawSlot(100, 12);
                    int color = page.skyObject() == null ? 0xFFFFFF : page.skyObject().color;
                    drawArrow(38, 16, 93, 27, 0xFF000000 | color);
                }
            } catch (Throwable error) {
                warnOnce("Could not draw an NEI recipe background", error);
            } finally {
                endGl();
            }
        }

        private void drawForeground(int recipeIndex) {
            NeiPage page = pageAt(recipeIndex);
            if (page == null) {
                return;
            }
            try {
                FontRenderer font = Minecraft.getMinecraft().fontRenderer;
                beginGl();
                if (kind == NeiPage.Kind.STAR_FORGING) {
                    String energy = TerminalNumbers.shortNumber(page.energy()) + " FE";
                    drawCentered(font, energy, 46, 5, 0x404040);
                    String tier = ForgeText.tr(
                        "scc.tier." + page.tier()
                            .id(),
                        page.tier()
                            .id());
                    drawCentered(
                        font,
                        tier,
                        66,
                        43,
                        page.tier()
                            .color() & 0xFFFFFF);
                    if (page.event() != io.github.miguelsilvaporto.sccport.forge.ForgeRecipe.Event.NORMAL) {
                        String event = ForgeText.tr(
                            "scc.gui.forge.event." + page.event()
                                .id(),
                            page.event()
                                .id());
                        drawText(font, event, Math.max(56, 79 - font.getStringWidth(event) / 2), 34, 0xC07020);
                    }
                } else if (kind == NeiPage.Kind.STAR_ANVIL) {
                    if (page.slots()
                        .size() >= 3) {
                        drawText(font, "+", 23, 15, 0x808080);
                        drawText(font, "+", 45, 15, 0x808080);
                    } else {
                        drawText(font, "+", 25, 15, 0x808080);
                    }
                    String label = anvilLabel(page);
                    label = font.trimStringToWidth(label, width() - 8);
                    drawCentered(
                        font,
                        label,
                        71,
                        32,
                        page.tier()
                            .color() & 0xFFFFFF);
                } else if (kind == NeiPage.Kind.FACADE) {
                    if (!isFacadeCross(page)) {
                        drawText(font, "+", 22, 23, 0x808080);
                    }
                } else if (kind == NeiPage.Kind.CRADLE) {
                    String label = page.resultName();
                    if ("chronon".equals(label)) {
                        drawCentered(font, "Chronon", 66, 29, 0x5FF0F0);
                    } else if ("stellar_cradle".equals(label)) {
                        drawCentered(font, "Stellar Cradle", 66, 29, 0xF0C040);
                    } else {
                        drawCentered(font, "Star life", 66, 29, 0xF0C040);
                    }
                } else {
                    if (page.skyObject() != null) {
                        String sky = SkyText.tr(
                            page.skyObject()
                                .nameKey(),
                            page.skyObject()
                                .id());
                        drawCentered(font, sky, 66, 2, page.skyObject().color & 0xFFFFFF);
                        String rate = ForgeText.trf(
                            "scc.nei.harvester.rate",
                            "%s ticks per item",
                            Integer.valueOf(
                                page.skyObject()
                                    .ticksPerItem()));
                        drawCentered(font, rate, 66, 37, 0x404040);
                    }
                }
            } catch (Throwable error) {
                warnOnce("Could not draw NEI recipe labels", error);
            } finally {
                endGl();
            }
        }

        private String anvilLabel(NeiPage page) {
            NeiPage.AnvilAction action = page.anvilAction();
            if (action == NeiPage.AnvilAction.POCKET) {
                return ForgeText.trf(
                    "scc.pocket.anvil.waiting",
                    "Ready for %s slots",
                    Integer.valueOf(io.github.miguelsilvaporto.sccport.tools.StellarPocket.size(page.result())));
            }
            if (action == NeiPage.AnvilAction.WINGS) {
                return ForgeText.tr("scc.gear.wings.name", "Star Wings");
            }
            if (action == NeiPage.AnvilAction.OMNI) {
                return ForgeText.tr("scc.gear.omni.name", "Omni Mining");
            }
            if (action == NeiPage.AnvilAction.MODULE && page.module() != null) {
                return ForgeText.tr("scc.module." + page.module().id, page.module().id);
            }
            return ForgeText.tr(
                "scc.gear.tier." + StellarGear.tierId(
                    page.tier()
                        .ordinal()),
                ForgeText.tr(
                    "scc.tier." + page.tier()
                        .id(),
                    page.tier()
                        .id()));
        }

        private boolean mouseClicked(Object gui, int button, int recipeIndex) {
            if (gui == null || (button != 0 && button != 1)) {
                return false;
            }
            NeiPage page = pageAt(recipeIndex);
            if (page == null) {
                return false;
            }
            int[] arrow = arrowRect(page);
            Point mouse = recipeMouse(gui, recipeIndex);
            if (mouse == null || !inside(mouse, arrow)) {
                return false;
            }
            try {
                String screen = button == 1 ? "codechicken.nei.recipe.GuiUsageRecipe"
                    : "codechicken.nei.recipe.GuiCraftingRecipe";
                Class<?> type = Class.forName(screen);
                Method open = type.getMethod("openRecipeGui", String.class, Object[].class);
                Object opened = open.invoke(null, index.handlerId(kind), new Object[0]);
                return opened == null || !(opened instanceof Boolean) || ((Boolean) opened).booleanValue();
            } catch (Throwable error) {
                warnOnce("Could not open all NEI recipes of this kind", error);
                return false;
            }
        }

        private List<String> handleTooltip(Object gui, List<String> tooltip, int recipeIndex) {
            if (tooltip == null) {
                tooltip = new ArrayList<String>();
            }
            NeiPage page = pageAt(recipeIndex);
            if (page == null || gui == null) {
                return tooltip;
            }
            Point mouse = recipeMouse(gui, recipeIndex);
            if (mouse == null || !inside(mouse, arrowRect(page))) {
                return tooltip;
            }
            if (kind == NeiPage.Kind.STAR_FORGING) {
                tooltip.add(ForgeText.tr("scc.jei.star_forging.tip", "Star Forge recipe"));
            } else if (kind == NeiPage.Kind.STAR_ANVIL) {
                tooltip.add(ForgeText.tr("scc.gear.anvil.upgrade.tip", "Star Anvil upgrade"));
            } else if (kind == NeiPage.Kind.FACADE) {
                tooltip.add(ForgeText.tr("item.facade.name", "Facade"));
            } else if (kind == NeiPage.Kind.CRADLE) {
                tooltip.add(ForgeText.tr("scc.jei.cradle_build", "Stellar Cradle recipe"));
            } else {
                tooltip.add(ForgeText.tr("scc.jei.harvester_build", "Sky Harvester recipe"));
            }
            tooltip.add(ForgeText.tr("scc.nei.open_all", "Click: show all recipes of this kind"));
            return tooltip;
        }

        private List<String> handleItemTooltip(ItemStack stack, List<String> tooltip, int recipeIndex) {
            if (tooltip == null) {
                tooltip = new ArrayList<String>();
            }
            NeiPage page = pageAt(recipeIndex);
            if (page == null || stack == null) {
                return tooltip;
            }
            if (kind == NeiPage.Kind.HARVESTER && page.matchesResult(stack)) {
                tooltip.add(ForgeText.tr("scc.jei.matter", "Star matter from the sky"));
            } else if (kind == NeiPage.Kind.CRADLE && page.matchesResult(stack)) {
                String key = stack.getItem() == io.github.miguelsilvaporto.sccport.forge.ForgeMaterials.CHRONON
                    ? "scc.jei.chronon"
                    : (page.resultName()
                        .equals("stellar_cradle") ? "scc.jei.cradle_build" : "scc.jei.star_life");
                for (String line : wrapText(ForgeText.tr(key, ""), 44)) {
                    tooltip.add(line);
                }
            } else if (kind == NeiPage.Kind.STAR_FORGING && page.slot(1) != null
                && page.slot(1)
                    .matches(stack)) {
                        tooltip.add(ForgeText.tr("scc.jei.matter", "Star matter from the sky"));
                    } else
                if (kind == NeiPage.Kind.FACADE && page.matchesResult(stack)) {
                    for (String line : wrapText(ForgeText.tr("scc.jei.facade", "Facade"), 44)) {
                        tooltip.add(line);
                    }
                }
            return tooltip;
        }

        private static List<String> wrapText(String text, int width) {
            List<String> lines = new ArrayList<String>();
            if (text == null || text.isEmpty()) {
                return lines;
            }
            StringBuilder line = new StringBuilder();
            for (String word : text.split(" ")) {
                if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) {
                    line.append(' ');
                }
                line.append(word);
            }
            if (line.length() > 0) {
                lines.add(line.toString());
            }
            return lines;
        }

        private int[] arrowRect(NeiPage page) {
            if (kind == NeiPage.Kind.STAR_FORGING) {
                return new int[] { 28, 12, 39, 20 };
            }
            if (kind == NeiPage.Kind.STAR_ANVIL) {
                if (page != null && page.slots()
                    .size() >= 3) {
                    return new int[] { 68, 10, 30, 22 };
                }
                return new int[] { 54, 10, 44, 22 };
            }
            if (kind == NeiPage.Kind.FACADE) {
                return isFacadeCross(page) ? new int[] { 68, 14, 20, 20 } : new int[] { 48, 14, 40, 20 };
            }
            return new int[] { 34, 10, 65, 24 };
        }

        private static boolean inside(Point point, int[] rect) {
            return point.x >= rect[0] && point.y >= rect[1]
                && point.x < rect[0] + rect[2]
                && point.y < rect[1] + rect[3];
        }

        private static Point recipeMouse(Object gui, int recipeIndex) {
            try {
                Class<?> type = Class.forName("codechicken.nei.recipe.GuiRecipe");
                Object result = type.getMethod("getRecipeMousePosition", int.class)
                    .invoke(gui, Integer.valueOf(recipeIndex));
                return result instanceof Point ? (Point) result : null;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static void beginGl() {
            GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                    | GL11.GL_CURRENT_BIT
                    | GL11.GL_TEXTURE_BIT
                    | GL11.GL_LIGHTING_BIT
                    | GL11.GL_DEPTH_BUFFER_BIT
                    | GL11.GL_LINE_BIT
                    | GL11.GL_POLYGON_BIT);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        private static void endGl() {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }

        private static void fill(int x1, int y1, int x2, int y2, int color) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            Gui.drawRect(x1, y1, x2, y2, color);
        }

        private static void drawSlot(int x, int y) {
            fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
            fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }

        private static void drawArrow(int x1, int yTop, int x2, int yBottom, int color) {
            fill(x1, yTop + 3, x2, yBottom - 3, color);
            fill(x2, yTop + 1, x2 + 1, yBottom - 1, color);
            fill(x2 + 1, yTop + 2, x2 + 2, yBottom - 2, color);
            fill(x2 + 2, yTop + 4, x2 + 3, yBottom - 4, color);
            fill(x2 + 3, yTop + 5, x2 + 4, yBottom - 5, color);
        }

        private static void drawText(FontRenderer font, String text, int x, int y, int color) {
            if (text == null || text.isEmpty()) {
                return;
            }
            font.drawString(text, x, y, color);
        }

        private static void drawCentered(FontRenderer font, String text, int centerX, int y, int color) {
            if (text == null || text.isEmpty()) {
                return;
            }
            int x = centerX - font.getStringWidth(text) / 2;
            font.drawString(text, x, y, color);
        }

        private static String stringArg(Object[] args, int index) {
            if (args == null || index < 0 || index >= args.length || !(args[index] instanceof String)) {
                return null;
            }
            return (String) args[index];
        }

        private static int intArg(Object[] args, int index, int fallback) {
            if (args == null || index < 0 || index >= args.length || !(args[index] instanceof Number)) {
                return fallback;
            }
            return ((Number) args[index]).intValue();
        }

        @SuppressWarnings("unchecked")
        private static List<String> listArg(Object[] args, int index) {
            if (args == null || index < 0 || index >= args.length || !(args[index] instanceof List)) {
                return new ArrayList<String>();
            }
            return (List<String>) args[index];
        }

        private static Object fallback(Class<?> returnType) {
            if (returnType == null || returnType == Void.TYPE) {
                return null;
            }
            if (returnType == Boolean.TYPE) {
                return Boolean.FALSE;
            }
            if (returnType == Integer.TYPE) {
                return Integer.valueOf(0);
            }
            if (returnType == Long.TYPE) {
                return Long.valueOf(0L);
            }
            if (returnType == Float.TYPE) {
                return Float.valueOf(0.0F);
            }
            if (returnType == Double.TYPE) {
                return Double.valueOf(0.0D);
            }
            if (returnType == Short.TYPE) {
                return Short.valueOf((short) 0);
            }
            if (returnType == Byte.TYPE) {
                return Byte.valueOf((byte) 0);
            }
            if (returnType == Character.TYPE) {
                return Character.valueOf('\0');
            }
            if (List.class.isAssignableFrom(returnType)) {
                return new ArrayList<Object>();
            }
            return null;
        }
    }
}
