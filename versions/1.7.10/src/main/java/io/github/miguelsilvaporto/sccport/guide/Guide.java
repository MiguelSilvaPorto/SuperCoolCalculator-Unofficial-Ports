/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Contents, structure and page layout of the in-game manual adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/guide/Guide.java. Only chapters whose features exist in the
 * 1.7.10 port are built here; every statement is checked against this port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.AcceleratorBlocks;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.distributor.DistributorBlocks;
import io.github.miguelsilvaporto.sccport.distributor.DistributorItems;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.parts.PartsMod;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.ProcessingModules;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;
import io.github.miguelsilvaporto.sccport.wireless.WirelessItems;

/** The complete manual of the ported features; see docs/research/guide-book.md for the original. */
public final class Guide {

    public static final String TITLE_KEY = "scc.guide.title";
    public static final String PREV_KEY = "scc.guide.prev";
    public static final String NEXT_KEY = "scc.guide.next";

    public enum Kind {
        HEAD,
        TEXT,
        BULLET,
        NOTE,
        ITEM,
        HEADROW,
        ROW,
        GAP,
        RECIPE,
        LINK,
        IMAGE
    }

    public static final class Part {

        private final Kind kind;
        private final String key;
        private final ItemStack icon;
        private final List<String> cells;
        private final int imageWidth;
        private final int imageHeight;

        private Part(Kind kind, String key, ItemStack icon, List<String> cells, int imageWidth, int imageHeight) {
            this.kind = kind;
            this.key = key == null ? "" : key;
            this.icon = icon == null ? null : icon.copy();
            this.cells = cells == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(cells));
            this.imageWidth = imageWidth;
            this.imageHeight = imageHeight;
        }

        public Kind kind() {
            return kind;
        }

        public String key() {
            return key;
        }

        public ItemStack icon() {
            return icon == null ? null : icon.copy();
        }

        public List<String> cells() {
            return cells;
        }

        public int imageWidth() {
            return imageWidth;
        }

        public int imageHeight() {
            return imageHeight;
        }
    }

    public static final class Chapter {

        private final String id;
        private final ItemStack icon;
        private final List<Part> parts;

        private Chapter(String id, ItemStack icon, List<Part> parts) {
            this.id = id;
            this.icon = icon == null ? null : icon.copy();
            this.parts = Collections.unmodifiableList(new ArrayList<Part>(parts));
        }

        public String id() {
            return id;
        }

        public ItemStack icon() {
            return icon == null ? null : icon.copy();
        }

        public List<Part> parts() {
            return parts;
        }

        public String title() {
            return GuideText.chapterTitle(this);
        }
    }

    private static final class Page {

        private final String prefix;
        private final List<Part> parts = new ArrayList<Part>();

        private Page(String chapterId) {
            this.prefix = "scc.guide." + chapterId;
        }

        private String key(String suffix) {
            return prefix + "." + suffix;
        }

        private void add(Kind kind, String key, ItemStack icon, List<String> cells, int imageWidth, int imageHeight) {
            parts.add(new Part(kind, key, icon, cells, imageWidth, imageHeight));
        }

        void head(String suffix) {
            add(Kind.HEAD, key(suffix), null, null, 0, 0);
        }

        void text(String suffix) {
            add(Kind.TEXT, key(suffix), null, null, 0, 0);
        }

        void bullet(String suffix) {
            add(Kind.BULLET, key(suffix), null, null, 0, 0);
        }

        void note(String suffix) {
            add(Kind.NOTE, key(suffix), null, null, 0, 0);
        }

        void item(ItemStack stack, String suffix) {
            // The icon is indexed for item tooltip/NEI pages; explanations live in the chapter text.
            add(Kind.ITEM, "", GuideIcons.stack(stack), null, 0, 0);
        }

        void item(Block block, String suffix) {
            item(GuideIcons.block(block), suffix);
        }

        void item(Item item, String suffix) {
            item(GuideIcons.stack(item), suffix);
        }

        void recipe(ItemStack stack) {
            add(Kind.RECIPE, "", GuideIcons.stack(stack), null, 0, 0);
        }

        void recipe(Block block) {
            recipe(GuideIcons.block(block));
        }

        void recipe(Item item) {
            recipe(GuideIcons.stack(item));
        }

        void headRow(String... cells) {
            add(Kind.HEADROW, "", null, Arrays.asList(cells), 0, 0);
        }

        void row(String... cells) {
            add(Kind.ROW, "", null, Arrays.asList(cells), 0, 0);
        }

        void gap() {
            add(Kind.GAP, "", null, null, 0, 0);
        }

        void link(String chapterId) {
            add(Kind.LINK, chapterId, null, null, 0, 0);
        }

        void image(String path, int width, int height) {
            add(Kind.IMAGE, path, null, null, width, height);
        }
    }

    private static volatile List<Chapter> chapters;

    private Guide() {}

    /** Drops the cached chapter list; used after a test injects items or a resource reload. */
    public static void invalidate() {
        chapters = null;
    }

    public static List<Chapter> chapters() {
        List<Chapter> value = chapters;
        if (value == null) {
            synchronized (Guide.class) {
                value = chapters;
                if (value == null) {
                    value = Collections.unmodifiableList(build());
                    chapters = value;
                }
            }
        }
        return value;
    }

    public static List<String> chapterIds() {
        List<String> ids = new ArrayList<String>();
        for (Chapter chapter : chapters()) {
            ids.add(chapter.id());
        }
        return ids;
    }

    public static Chapter chapter(String id) {
        if (id != null) {
            for (Chapter chapter : chapters()) {
                if (chapter.id()
                    .equals(id)) {
                    return chapter;
                }
            }
        }
        return null;
    }

    public static int chapterIndex(String id) {
        if (id != null) {
            List<Chapter> all = chapters();
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i)
                    .id()
                    .equals(id)) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Names accepted as the third argument of {@code /scc guide <chapter> <head>}. */
    public static List<String> headNames(String chapterId) {
        Chapter chapter = chapter(chapterId);
        List<String> names = new ArrayList<String>();
        if (chapter == null) {
            return names;
        }
        for (Part part : chapter.parts()) {
            if (part.kind() == Kind.HEAD) {
                String key = part.key();
                int dot = key.lastIndexOf('.');
                String name = dot < 0 ? key : key.substring(dot + 1);
                if (!name.isEmpty() && !names.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    public static boolean hasHead(String chapterId, String head) {
        Chapter chapter = chapter(chapterId);
        if (chapter == null || head == null || head.isEmpty()) {
            return false;
        }
        for (Part part : chapter.parts()) {
            if (part.kind() == Kind.HEAD && matchesHead(part.key(), head)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesHead(String key, String head) {
        if (key == null || head == null || head.isEmpty()) {
            return false;
        }
        return key.equals(head) || key.endsWith("." + head);
    }

    private static List<Chapter> build() {
        List<Chapter> list = new ArrayList<Chapter>();
        list.add(buildFirst());
        list.add(buildTips());
        list.add(buildOverview());
        list.add(buildStart());
        list.add(buildEnergy());
        list.add(buildNetwork());
        list.add(buildDistributor());
        list.add(buildQuarry());
        list.add(buildSky());
        list.add(buildStellarGear());
        list.add(buildCabling());
        list.add(buildStorage());
        list.add(buildTerminals());
        list.add(buildOrderLists());
        list.add(buildAutocraft());
        list.add(buildProcessing());
        list.add(buildGregTech());
        list.add(buildSpecial());
        list.add(buildAutomation());
        list.add(buildTiers());
        list.add(buildForge());
        list.add(buildTools());
        list.add(buildPower());
        list.add(buildFailures());
        list.add(buildRecipes());
        return list;
    }

    private static Chapter chapter(String id, ItemStack icon, Page page) {
        return new Chapter(id, icon, page.parts);
    }

    private static ItemStack controller() {
        return GuideIcons.block(SccPort.calculatorController);
    }

    private static ItemStack cable() {
        return GuideIcons.block(SccPort.cable);
    }

    private static ItemStack connector() {
        return GuideIcons.block(SccPort.storageConnector);
    }

    private static ItemStack terminal() {
        return GuideIcons.block(SccPort.storageTerminal);
    }

    private static ItemStack transferBasic() {
        return GuideIcons.block(SccPort.transferCalculator);
    }

    private static ItemStack processingBasic() {
        return GuideIcons.block(SccPort.processingCalculator);
    }

    private static Block crafterBlock(SccTier tier) {
        Block block = CrafterBlocks.CALCULATION.get(tier);
        return block;
    }

    private static ItemStack crafterBasic() {
        return GuideIcons.block(crafterBlock(SccTier.BASIC));
    }

    private static ItemStack storage(StorageTier tier, VaultKind kind) {
        return GuideIcons.block(VaultStorage.block(kind, tier));
    }

    private static ItemStack starQuarry(SccTier tier) {
        return GuideIcons.stack(Sky.blockItem(Sky.STAR_QUARRIES[tier.ordinal()]));
    }

    private static ItemStack skyHarvester() {
        return GuideIcons.stack(Sky.blockItem(Sky.SKY_HARVESTER));
    }

    private static ItemStack lens(SccTier tier) {
        return GuideIcons.stack(Sky.lens(tier));
    }

    private static ItemStack module(StellarModule module) {
        Item item = GearModules.item(module);
        return GuideIcons.stack(item);
    }

    // -------------------------------------------------------------------------------------------
    // Chapters
    // -------------------------------------------------------------------------------------------

    private static Chapter buildFirst() {
        Page p = new Page("first");
        p.text("intro");
        p.note("clicks");
        p.gap();
        p.head("core");
        p.item(controller(), "controller");
        p.recipe(controller());
        p.item(cable(), "cable");
        p.recipe(cable());
        p.item(connector(), "storage");
        p.recipe(connector());
        p.item(storage(StorageTier.BASIC, VaultKind.ITEM), "storage_item");
        p.recipe(storage(StorageTier.BASIC, VaultKind.ITEM));
        p.item(terminal(), "terminal");
        p.recipe(terminal());
        p.note("touch");
        p.gap();
        p.head("power");
        p.item(storage(StorageTier.BASIC, VaultKind.ENERGY), "energy_storage");
        p.note("power2");
        p.link("energy");
        p.gap();
        p.head("store");
        p.text("store1");
        p.note("store2");
        p.gap();
        p.head("craft");
        p.item(crafterBasic(), "crafter");
        p.recipe(crafterBasic());
        p.text("order");
        p.link("autocraft");
        p.gap();
        p.head("machine");
        p.item(processingBasic(), "furnace");
        p.recipe(processingBasic());
        p.note("fuel");
        p.link("processing");
        p.gap();
        p.head("stock");
        p.item(GuideIcons.block(PartsMod.blockRequester), "requester");
        p.recipe(GuideIcons.block(PartsMod.blockRequester));
        p.link("automation");
        p.gap();
        p.head("wireless");
        p.item(GuideIcons.block(TerminalMod.networkAntenna), "antenna");
        p.recipe(GuideIcons.block(TerminalMod.networkAntenna));
        p.item(WirelessItems.WIRELESS_TERMINAL, "terminal2");
        p.recipe(WirelessItems.WIRELESS_TERMINAL);
        p.link("tools");
        p.gap();
        p.head("next");
        p.text("next0");
        p.item(skyHarvester(), "sky");
        p.link("sky");
        p.item(GuideIcons.block(ForgeBlocks.STAR_FORGE), "forge");
        p.link("forge");
        p.item(TierItems.UPGRADE_BASIC_TO_RED_DWARF, "tiers");
        p.link("tiers");
        p.bullet("next_modules");
        p.link("processing");
        p.bullet("next_gt");
        p.link("gt");
        return chapter("first", GuideIcons.stack(GuideMod.ITEM_GUIDE), p);
    }

    private static Chapter buildTips() {
        Page p = new Page("tips");
        p.text("intro");
        p.gap();
        p.head("search");
        p.bullet("search1");
        p.bullet("search2");
        p.bullet("search3");
        p.bullet("search4");
        p.gap();
        p.head("manual");
        p.bullet("manual1");
        p.bullet("manual2");
        p.bullet("manual3");
        p.bullet("manual4");
        p.bullet("manual5");
        p.gap();
        p.head("terminal");
        p.bullet("t1");
        p.bullet("t2");
        p.bullet("t3");
        p.bullet("t4");
        p.bullet("t5");
        p.gap();
        p.head("shortcuts");
        p.note("shortcut1");
        p.note("shortcut2");
        p.link("terminals");
        return chapter("tips", GuideIcons.stack(ForgeMaterials.PROTOSTAR_SHELL), p);
    }

    private static Chapter buildOverview() {
        Page p = new Page("overview");
        p.text("what");
        p.text("blocks");
        p.bullet("b1");
        p.bullet("b2");
        p.bullet("b3");
        p.bullet("b4");
        p.bullet("b5");
        p.bullet("b6");
        p.bullet("b7");
        p.note("tips");
        p.gap();
        p.head("newnet");
        p.text("newnet1");
        p.bullet("newnet2");
        p.bullet("newnet3");
        p.link("start");
        p.link("gt");
        return chapter("overview", cable(), p);
    }

    private static Chapter buildStart() {
        Page p = new Page("start");
        p.head("what");
        p.text("what1");
        p.item(controller(), "controller");
        p.recipe(controller());
        p.gap();
        p.head("need");
        p.text("need1");
        p.bullet("need2");
        p.bullet("need3");
        p.bullet("need4");
        p.bullet("need5");
        p.gap();
        p.head("steps");
        p.text("steps1");
        p.bullet("steps2");
        p.bullet("steps3");
        p.bullet("steps4");
        p.bullet("steps5");
        p.bullet("steps6");
        p.link("energy");
        p.link("storage");
        p.link("gt");
        p.gap();
        p.head("toolbar");
        p.text("toolbar1");
        p.text("toolbar2");
        return chapter("start", controller(), p);
    }

    private static Chapter buildEnergy() {
        Page p = new Page("energy");
        p.item(storage(StorageTier.BASIC, VaultKind.ENERGY), "storage");
        p.recipe(storage(StorageTier.BASIC, VaultKind.ENERGY));
        p.note("tiers");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.fe");
        p.row("scc.guide.cell.basic", "1,000,000");
        p.row("scc.guide.cell.red_dwarf", "4,000,000");
        p.row("scc.guide.cell.yellow_star", "16,000,000");
        p.row("scc.guide.cell.blue_giant", "64,000,000");
        p.row("scc.guide.cell.neutron_star", "256,000,000");
        p.row("scc.guide.cell.singularity", "scc.guide.cell.unlimited");
        p.gap();
        p.head("how");
        p.text("how1");
        p.bullet("how2");
        p.bullet("how3");
        p.bullet("how4");
        p.bullet("how5");
        p.gap();
        p.head("cost");
        p.text("cost1");
        p.text("cost2");
        p.link("power");
        p.gap();
        p.head("battery");
        p.text("battery1");
        p.note("battery2");
        p.link("gt");
        return chapter("energy", storage(StorageTier.BASIC, VaultKind.ENERGY), p);
    }

    private static Chapter buildNetwork() {
        Page p = new Page("network");
        p.item(cable(), "cable");
        p.recipe(cable());
        p.item(connector(), "connector");
        p.recipe(connector());
        p.item(controller(), "controller");
        p.recipe(controller());
        p.item(terminal(), "terminal");
        p.recipe(terminal());
        p.text("what");
        p.gap();
        p.head("join");
        p.bullet("join1");
        p.bullet("join2");
        p.bullet("join3");
        p.bullet("join4");
        p.bullet("join5");
        p.gap();
        p.head("controller");
        p.text("controller1");
        p.note("controller2");
        p.text("controller3");
        p.gap();
        p.head("panel");
        p.text("panel1");
        p.note("panel2");
        p.gap();
        p.head("cables");
        p.text("cables1");
        p.link("storage");
        p.link("terminals");
        p.link("gt");
        return chapter("network", cable(), p);
    }

    private static Chapter buildDistributor() {
        Page p = new Page("distributor");
        p.head("intro");
        p.item(DistributorBlocks.item(SccTier.BASIC), "block");
        p.recipe(DistributorBlocks.item(SccTier.BASIC));
        p.text("what");
        p.text("what2");
        p.gap();
        p.head("tiers");
        p.text("tiers2");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.fe_t", "scc.guide.cell.blocks");
        p.row("scc.guide.cell.basic", "2,000", "16");
        p.row("scc.guide.cell.red_dwarf", "8,000", "32");
        p.row("scc.guide.cell.yellow_star", "32,000", "64");
        p.row("scc.guide.cell.blue_giant", "128,000", "128");
        p.row("scc.guide.cell.neutron_star", "512,000", "256");
        p.row("scc.guide.cell.singularity", "scc.guide.cell.unlimited", "1,024");
        p.gap();
        p.head("modules");
        p.item(DistributorItems.FE_MODULE, "module_fe");
        p.item(DistributorItems.CHARGING_MODULE, "module_charge");
        p.text("fe");
        p.text("fe2");
        p.text("fe3");
        p.text("source");
        p.text("charge");
        p.gap();
        p.head("linked");
        p.text("linked1");
        p.bullet("linked2");
        p.bullet("linked3");
        p.bullet("linked4");
        p.gap();
        p.head("list");
        p.text("list1");
        p.text("list2");
        p.gap();
        p.head("range");
        p.text("range1");
        p.text("range2");
        p.text("range3");
        p.gap();
        p.head("cost");
        p.text("cost1");
        p.text("cost2");
        p.text("cost3");
        p.text("cost4");
        return chapter("distributor", GuideIcons.stack(DistributorBlocks.item(SccTier.BASIC)), p);
    }

    private static Chapter buildQuarry() {
        Page p = new Page("quarry");
        p.item(starQuarry(SccTier.BASIC), "block");
        p.recipe(starQuarry(SccTier.BASIC));
        p.text("what");
        p.text("how");
        p.gap();
        p.head("survey");
        p.item(Sky.QUARRY_SURVEY_TOOL, "survey_tool");
        p.recipe(Sky.QUARRY_SURVEY_TOOL);
        p.text("survey1");
        p.text("survey2");
        p.gap();
        p.head("cards");
        p.text("cards1");
        p.headRow("scc.guide.cell.card", "scc.guide.cell.surcharge");
        p.row("item.quarry_card_void.name", "+10%");
        p.row("item.quarry_card_silk.name", "+50%");
        p.row("item.quarry_card_fortune.name", "+100%");
        p.row("item.quarry_card_ores.name", "+10%");
        p.row("item.quarry_card_fluids.name", "+25%");
        p.row("item.quarry_card_fill.name", "+25%");
        p.row("item.quarry_card_orbital.name", "0%");
        p.row("item.quarry_card_filter.name", "+10%");
        p.bullet("card1");
        p.bullet("card2");
        p.note("cards2");
        p.gap();
        p.head("orbital");
        p.text("orbital1");
        p.text("orbital2");
        p.gap();
        p.head("power");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.fe_block", "scc.guide.cell.blocks_s", "scc.guide.cell.cards");
        p.row("scc.guide.cell.basic", "800", "2", "1");
        p.row("scc.guide.cell.red_dwarf", "1,000", "4", "2");
        p.row("scc.guide.cell.yellow_star", "1,200", "10", "3");
        p.row("scc.guide.cell.blue_giant", "1,500", "20", "4");
        p.row("scc.guide.cell.neutron_star", "2,000", "40", "5");
        p.row("scc.guide.cell.singularity", "2,500", "120", "6");
        p.text("power1");
        p.note("power2");
        p.gap();
        p.head("safety");
        p.bullet("safety1");
        p.bullet("safety2");
        p.bullet("safety3");
        p.note("redstone");
        p.link("forge");
        return chapter("quarry", starQuarry(SccTier.BASIC), p);
    }

    private static Chapter buildSky() {
        Page p = new Page("sky");
        p.item(skyHarvester(), "block");
        p.recipe(skyHarvester());
        p.text("what");
        p.note("build");
        p.gap();
        p.head("objects");
        p.text("objects1");
        p.headRow("scc.guide.cell.star", "scc.guide.cell.gives", "scc.guide.cell.bonus");
        p.row("scc.guide.cell.red_dwarf", "item.red_dwarf_ember.name", "-");
        p.row("scc.guide.cell.yellow_star", "item.sun_core.name", "scc.guide.cell.bonus_day");
        p.row("scc.guide.cell.blue_giant", "item.blue_plasma.name", "-");
        p.row("scc.guide.cell.neutron_star", "item.neutronium.name", "scc.guide.cell.bonus_full_moon");
        p.row("scc.guide.cell.singularity", "item.dark_matter.name", "scc.guide.cell.bonus_new_moon");
        p.gap();
        p.head("lenses");
        p.item(lens(SccTier.BASIC), "lens_basic");
        p.recipe(lens(SccTier.BASIC));
        p.bullet("lens1");
        p.bullet("lens2");
        p.headRow("scc.guide.cell.lens", "scc.guide.cell.objects", "scc.guide.cell.fe_t", "scc.guide.cell.photons");
        p.row("item.lens_basic.name", "1", "40", "50");
        p.row("item.lens_red_dwarf.name", "2", "160", "120");
        p.row("item.lens_yellow_star.name", "3", "500", "300");
        p.row("item.lens_blue_giant.name", "4", "1,500", "600");
        p.row("item.lens_neutron_star.name", "5", "4,000", "1,000");
        p.row("item.lens_singularity.name", "5", "12,000", "1,600");
        p.gap();
        p.head("photons");
        p.text("photons1");
        p.bullet("photons2");
        p.bullet("photons3");
        p.note("photons4");
        p.gap();
        p.head("conjunctions");
        p.text("conj1");
        p.bullet("conj2");
        p.bullet("conj3");
        p.gap();
        p.head("great");
        p.text("great1");
        p.image("textures/gui/guide/great_harvester.png", 320, 180);
        p.text("great2");
        p.note("great3");
        p.gap();
        p.head("power");
        p.item(Sky.STAR_CHART, "star_chart");
        p.recipe(Sky.STAR_CHART);
        p.text("chart1");
        p.text("power1");
        p.note("power2");
        p.link("energy");
        p.gap();
        p.head("decoration");
        p.text("deco1");
        p.item(GuideIcons.block(io.github.miguelsilvaporto.sccport.deco.DecoBlocks.lamp(SccTier.RED_DWARF)), "deco");
        p.text("deco2");
        p.note("deco3");
        return chapter("sky", skyHarvester(), p);
    }

    private static Chapter buildStellarGear() {
        Page p = new Page("stellar_gear");
        p.item(Gear.DRILL, "drill");
        p.recipe(Gear.DRILL);
        p.item(Gear.BLADE, "blade");
        p.recipe(Gear.BLADE);
        p.item(Gear.BOW, "bow");
        p.recipe(Gear.BOW);
        p.item(Gear.EXO_CHEST, "exo");
        p.recipe(Gear.EXO_CHEST);
        p.item(Gear.SHIELD, "shield");
        p.recipe(Gear.SHIELD);
        p.text("what");
        p.gap();
        p.head("power");
        p.text("power1");
        p.bullet("power2");
        p.bullet("power3");
        p.gap();
        p.head("tiers");
        p.headRow(
            "scc.guide.cell.tier",
            "scc.guide.cell.fe",
            "scc.guide.cell.drill_speed",
            "scc.guide.cell.blade_damage",
            "scc.guide.cell.hull");
        p.row("scc.guide.cell.base", "250,000", "9.0", "8", "15%");
        p.row("scc.guide.cell.red_dwarf", "500,000", "10.0", "10", "30%");
        p.row("scc.guide.cell.yellow_star", "1,000,000", "11.0", "13", "45%");
        p.row("scc.guide.cell.blue_giant", "2,000,000", "12.5", "17", "60%");
        p.row("scc.guide.cell.neutron_star", "4,000,000", "14.0", "22", "75%");
        p.row("scc.guide.cell.singularity", "8,000,000", "16.0", "30", "100%");
        p.gap();
        p.headRow(
            "scc.guide.cell.tier",
            "scc.guide.cell.bow_draw",
            "scc.guide.cell.bow_damage",
            "scc.guide.cell.exo_toughness",
            "scc.guide.cell.solar");
        p.row("scc.guide.cell.base", "16", "2.0", "3.0", "0");
        p.row("scc.guide.cell.red_dwarf", "15", "2.2", "3.5", "0");
        p.row("scc.guide.cell.yellow_star", "14", "2.4", "4.0", "20");
        p.row("scc.guide.cell.blue_giant", "13", "2.6", "4.5", "25");
        p.row("scc.guide.cell.neutron_star", "12", "2.8", "5.0", "30");
        p.row("scc.guide.cell.singularity", "11", "3.1", "5.5", "40");
        p.gap();
        p.head("drill");
        p.text("drill1");
        p.bullet("drill2");
        p.bullet("drill3");
        p.gap();
        p.head("blade");
        p.text("blade1");
        p.bullet("blade2");
        p.bullet("blade3");
        p.gap();
        p.head("bow");
        p.text("bow1");
        p.bullet("bow2");
        p.gap();
        p.head("exo");
        p.text("exo1");
        p.bullet("exo2");
        p.bullet("exo3");
        p.bullet("shield1");
        p.gap();
        p.head("modules");
        p.text("modules1");
        p.bullet("mod_helm");
        p.bullet("mod_chest");
        p.bullet("mod_legs");
        p.bullet("mod_boots");
        p.bullet("mod_blade");
        p.bullet("mod_drill");
        p.bullet("mod_bow");
        p.note("modules2");
        p.gap();
        p.head("anvil");
        p.item(GuideIcons.block(ForgeBlocks.STAR_ANVIL), "star_anvil");
        p.recipe(GuideIcons.block(ForgeBlocks.STAR_ANVIL));
        p.text("anvil1");
        p.bullet("anvil2");
        p.bullet("anvil3");
        p.note("anvil4");
        p.link("forge");
        p.link("tiers");
        return chapter("stellar_gear", GuideIcons.stack(Gear.DRILL), p);
    }

    private static Chapter buildCabling() {
        Page p = new Page("cabling");
        p.text("basics1");
        p.bullet("basics2");
        p.bullet("basics3");
        p.gap();
        p.head("panels");
        p.text("panels1");
        p.bullet("panels2");
        p.note("panels3");
        p.link("network");
        p.link("storage");
        p.gap();
        p.head("toggle");
        p.item(GuideIcons.block(PartsMod.blockToggleBus), "toggle");
        p.recipe(GuideIcons.block(PartsMod.blockToggleBus));
        p.text("toggle1");
        p.note("toggle2");
        p.link("automation");
        return chapter("cabling", cable(), p);
    }

    private static Chapter buildStorage() {
        Page p = new Page("storage");
        p.item(storage(StorageTier.BASIC, VaultKind.ITEM), "item_storage");
        p.recipe(storage(StorageTier.BASIC, VaultKind.ITEM));
        p.item(storage(StorageTier.BASIC, VaultKind.FLUID), "fluid_storage");
        p.recipe(storage(StorageTier.BASIC, VaultKind.FLUID));
        p.item(storage(StorageTier.BASIC, VaultKind.ENERGY), "energy_storage");
        p.recipe(storage(StorageTier.BASIC, VaultKind.ENERGY));
        p.text("what");
        p.note("tiers_note");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.items", "scc.guide.cell.fluid", "scc.guide.cell.fe");
        p.row("scc.guide.cell.basic", "4,000", "4 × 4,000 mB", "1,000,000");
        p.row("scc.guide.cell.red_dwarf", "16,000", "6 × 8,000 mB", "4,000,000");
        p.row("scc.guide.cell.yellow_star", "64,000", "8 × 16,000 mB", "16,000,000");
        p.row("scc.guide.cell.blue_giant", "256,000", "10 × 32,000 mB", "64,000,000");
        p.row("scc.guide.cell.neutron_star", "1,000,000", "12 × 64,000 mB", "256,000,000");
        p.row(
            "scc.guide.cell.singularity",
            "scc.guide.cell.unlimited",
            "scc.guide.cell.unlimited",
            "scc.guide.cell.unlimited");
        p.note("carry");
        p.gap();
        p.head("connector");
        p.item(connector(), "connector");
        p.recipe(connector());
        p.text("connector1");
        p.bullet("flow1");
        p.bullet("flow2");
        p.bullet("flow3");
        p.bullet("flow4");
        p.gap();
        p.head("interface");
        p.item(GuideIcons.block(PartsMod.blockInterface), "interface");
        p.recipe(GuideIcons.block(PartsMod.blockInterface));
        p.text("interface1");
        p.text("interface2");
        p.note("interface3");
        p.gap();
        p.head("monitor");
        p.item(GuideIcons.block(TerminalMod.storageMonitor), "monitor");
        p.recipe(GuideIcons.block(TerminalMod.storageMonitor));
        p.text("monitor1");
        p.text("monitor2");
        p.note("monitor3");
        p.gap();
        p.head("drain");
        p.note("drain1");
        p.link("terminals");
        return chapter("storage", storage(StorageTier.BASIC, VaultKind.ITEM), p);
    }

    private static Chapter buildTerminals() {
        Page p = new Page("terminals");
        p.item(terminal(), "terminal");
        p.recipe(terminal());
        p.item(GuideIcons.block(TerminalMod.craftingTerminal), "crafting");
        p.recipe(GuideIcons.block(TerminalMod.craftingTerminal));
        p.item(GuideIcons.block(TerminalMod.wallTerminal), "wall");
        p.item(GuideIcons.block(TerminalMod.wallCraftingTerminal), "wall_crafting");
        p.item(GuideIcons.block(TerminalMod.calculatorMonitor), "calculator_monitor");
        p.recipe(GuideIcons.block(TerminalMod.calculatorMonitor));
        p.item(GuideIcons.block(TerminalMod.craftingMonitor), "crafting_monitor");
        p.text("what");
        p.gap();
        p.head("search");
        p.bullet("search1");
        p.bullet("search2");
        p.bullet("search3");
        p.bullet("search4");
        p.bullet("search5");
        p.note("searchworld");
        p.note("searchfilter");
        p.gap();
        p.head("toolbar");
        p.bullet("toolbar1");
        p.bullet("toolbar2");
        p.bullet("toolbar3");
        p.bullet("toolbar4");
        p.bullet("toolbar5");
        p.bullet("toolbar6");
        p.bullet("toolbar7");
        p.note("toolbar8");
        p.gap();
        p.head("window");
        p.bullet("window1");
        p.bullet("window2");
        p.bullet("window3");
        p.note("window4");
        p.gap();
        p.head("hidden");
        p.text("hidden1");
        p.text("hole1");
        p.note("hole2");
        p.gap();
        p.head("crafting");
        p.text("crafting1");
        p.bullet("crafting2");
        p.bullet("crafting3");
        p.gap();
        p.head("orders");
        p.text("orders1");
        p.bullet("orders2");
        p.bullet("orders3");
        p.link("autocraft");
        p.gap();
        p.head("power");
        p.text("power1");
        p.link("energy");
        return chapter("terminals", GuideIcons.block(TerminalMod.craftingTerminal), p);
    }

    private static Chapter buildOrderLists() {
        Page p = new Page("orderlists");
        p.head("lists");
        p.text("lists1");
        p.bullet("lists2");
        p.bullet("lists3");
        p.bullet("lists4");
        p.bullet("lists5");
        p.note("lists6");
        p.gap();
        p.head("clipboard");
        p.text("clipboard1");
        p.bullet("clipboard2");
        p.bullet("clipboard3");
        p.bullet("clipboard4");
        p.bullet("clipboard5");
        p.gap();
        p.head("blueprint");
        p.text("blueprint1");
        p.bullet("blueprint2");
        p.bullet("blueprint3");
        p.note("blueprint4");
        p.gap();
        p.head("watch");
        p.text("watch1");
        p.bullet("watch2");
        p.bullet("watch3");
        p.bullet("watch4");
        p.bullet("watch5");
        p.link("terminals");
        p.link("autocraft");
        return chapter("orderlists", terminal(), p);
    }

    private static Chapter buildAutocraft() {
        Page p = new Page("autocraft");
        p.item(crafterBasic(), "block");
        p.recipe(crafterBasic());
        p.text("what");
        p.bullet("what2");
        p.bullet("what3");
        p.gap();
        p.head("great");
        p.text("great1");
        p.text("great2");
        p.item(GuideIcons.block(CrafterBlocks.BIG.get(SccTier.BASIC)), "big");
        p.item(GuideIcons.block(CrafterBlocks.HUGE.get(SccTier.BASIC)), "huge");
        p.item(GuideIcons.block(CrafterBlocks.LATTICE), "lattice");
        p.recipe(GuideIcons.block(CrafterBlocks.LATTICE));
        p.item(GuideIcons.block(CrafterBlocks.SPIRE), "spire");
        p.recipe(GuideIcons.block(CrafterBlocks.SPIRE));
        p.note("great3");
        p.gap();
        p.head("order");
        p.text("order1");
        p.bullet("order2");
        p.bullet("order3");
        p.bullet("order4");
        p.bullet("order5");
        p.bullet("order6");
        p.note("order7");
        p.gap();
        p.head("tree");
        p.text("tree1");
        p.bullet("tree2");
        p.bullet("tree3");
        p.bullet("tree4");
        p.note("tree5");
        p.gap();
        p.head("recent");
        p.text("recent1");
        p.note("recent2");
        p.gap();
        p.head("power");
        p.text("power1");
        p.link("power");
        p.link("processing");
        p.link("terminals");
        return chapter("autocraft", crafterBasic(), p);
    }

    private static Chapter buildProcessing() {
        Page p = new Page("processing");
        p.item(processingBasic(), "block");
        p.recipe(processingBasic());
        p.item(GuideIcons.block(BlockWallProcessingCalculator.forTier(SccTier.BASIC)), "wall");
        p.text("what");
        p.bullet("what2");
        p.bullet("what3");
        p.bullet("what4");
        p.gap();
        p.head("modules");
        p.item(ProcessingModules.ROUTING_MODULE, "routing");
        p.recipe(ProcessingModules.ROUTING_MODULE);
        p.text("routing1");
        p.bullet("routing2");
        p.bullet("routing3");
        p.item(ProcessingModules.SUPPLY_MODULE, "supply");
        p.recipe(ProcessingModules.SUPPLY_MODULE);
        p.text("supply1");
        p.bullet("supply2");
        p.item(ProcessingModules.PATTERN_MODULE, "pattern");
        p.recipe(ProcessingModules.PATTERN_MODULE);
        p.text("pattern1");
        p.gap();
        p.head("custom");
        p.text("custom1");
        p.bullet("custom2");
        p.bullet("custom3");
        p.bullet("custom4");
        p.note("custom5");
        p.gap();
        p.head("gt");
        p.text("gt1");
        p.link("gt");
        p.link("autocraft");
        p.link("energy");
        return chapter("processing", processingBasic(), p);
    }

    private static Chapter buildGregTech() {
        Page p = new Page("gt");
        p.text("intro");
        p.bullet("intro2");
        p.bullet("intro3");
        p.gap();
        p.head("machines");
        p.text("machines1");
        p.bullet("machines2");
        p.bullet("machines3");
        p.note("machines4");
        p.gap();
        p.head("multi");
        p.text("multi1");
        p.bullet("multi2");
        p.bullet("multi3");
        p.bullet("multi4");
        p.bullet("multi5");
        p.note("multi6");
        p.gap();
        p.head("power");
        p.text("power1");
        p.bullet("power2");
        p.bullet("power3");
        p.note("power4");
        p.gap();
        p.head("ae2");
        p.text("ae2_1");
        p.bullet("ae2_2");
        p.note("ae2_3");
        p.link("processing");
        p.link("energy");
        p.link("distributor");
        return chapter("gt", GuideIcons.block(ForgeBlocks.STAR_FORGE), p);
    }

    private static Chapter buildSpecial() {
        Page p = new Page("special");
        p.item(transferBasic(), "transfer");
        p.recipe(transferBasic());
        p.item(GuideIcons.block(SccPort.transferCalculators[SccTier.BASIC.ordinal()]), "wall_transfer");
        p.text("what");
        p.bullet("what2");
        p.bullet("what3");
        p.bullet("what4");
        p.gap();
        p.head("modes");
        p.text("mode1");
        p.text("mode2");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.items_pass", "scc.guide.cell.fe_t");
        p.row("scc.guide.cell.basic", "32", "1,000");
        p.row("scc.guide.cell.red_dwarf", "64", "8,000");
        p.row("scc.guide.cell.yellow_star", "128", "64,000");
        p.row("scc.guide.cell.blue_giant", "256", "512,000");
        p.row("scc.guide.cell.neutron_star", "512", "scc.guide.cell.unlimited");
        p.row("scc.guide.cell.singularity", "16,384", "scc.guide.cell.unlimited");
        p.note("mode3");
        p.gap();
        p.head("filters");
        p.text("filter1");
        p.text("filter2");
        p.bullet("filter3");
        p.bullet("filter4");
        p.bullet("filter5");
        p.bullet("filter6");
        p.bullet("filter7");
        p.gap();
        p.head("sides");
        p.text("sides1");
        p.note("sides2");
        p.gap();
        p.head("craft");
        p.text("craft1");
        p.bullet("craft2");
        p.note("craft3");
        p.link("autocraft");
        p.link("automation");
        p.link("power");
        return chapter("special", transferBasic(), p);
    }

    private static Chapter buildAutomation() {
        Page p = new Page("automation");
        p.item(GuideIcons.block(PartsMod.blockRequester), "requester");
        p.recipe(GuideIcons.block(PartsMod.blockRequester));
        p.text("req1");
        p.bullet("req2");
        p.bullet("req3");
        p.bullet("req4");
        p.gap();
        p.head("emitter");
        p.item(GuideIcons.block(PartsMod.blockRedstoneEmitter), "emitter");
        p.recipe(GuideIcons.block(PartsMod.blockRedstoneEmitter));
        p.item(GuideIcons.block(PartsMod.blockWallRedstoneEmitter), "wall_emitter");
        p.text("emitter1");
        p.bullet("emitter2");
        p.note("emitter3");
        p.gap();
        p.head("machines");
        p.item(
            GuideIcons.block(io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator.forTier(SccTier.BASIC)),
            "growth");
        p.recipe(
            GuideIcons.block(io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator.forTier(SccTier.BASIC)));
        p.text("growth1");
        p.bullet("growth2");
        p.item(GuideIcons.block(PartsMod.blockItemCollector), "collector");
        p.recipe(GuideIcons.block(PartsMod.blockItemCollector));
        p.text("collector1");
        p.bullet("collector2");
        p.item(GuideIcons.block(PartsMod.blockConstructor), "constructor");
        p.recipe(GuideIcons.block(PartsMod.blockConstructor));
        p.text("constructor1");
        p.bullet("constructor2");
        p.item(GuideIcons.block(PartsMod.blockDestructor), "destructor");
        p.recipe(GuideIcons.block(PartsMod.blockDestructor));
        p.text("destructor1");
        p.bullet("destructor2");
        p.bullet("destructor3");
        p.gap();
        p.head("monitors");
        p.item(GuideIcons.block(TerminalMod.storageMonitor), "storage_monitor");
        p.item(GuideIcons.block(TerminalMod.craftingMonitor), "crafting_monitor");
        p.item(GuideIcons.block(TerminalMod.calculatorMonitor), "calculator_monitor");
        p.text("monitor1");
        p.bullet("monitor2");
        p.bullet("monitor3");
        p.gap();
        p.head("tools");
        p.item(PartsMod.itemNetworkTool, "network_tool");
        p.recipe(PartsMod.itemNetworkTool);
        p.item(PartsMod.itemSettingsCard, "settings_card");
        p.recipe(PartsMod.itemSettingsCard);
        p.text("tool1");
        p.text("tool2");
        p.gap();
        p.item(GuideIcons.block(AcceleratorBlocks.block()), "accel");
        p.recipe(GuideIcons.block(AcceleratorBlocks.block()));
        p.text("accel");
        p.link("cabling");
        p.link("storage");
        p.link("terminals");
        return chapter("automation", GuideIcons.block(PartsMod.blockRequester), p);
    }

    private static Chapter buildTiers() {
        Page p = new Page("tiers");
        p.text("intro");
        p.bullet("intro2");
        p.bullet("intro3");
        p.gap();
        p.head("values");
        p.headRow("scc.guide.cell.tier", "scc.guide.cell.ticks", "scc.guide.cell.jobs", "scc.guide.cell.energy_rate");
        p.row("scc.guide.cell.basic", "40", "1", "1,000");
        p.row("scc.guide.cell.red_dwarf", "20", "2", "8,000");
        p.row("scc.guide.cell.yellow_star", "10", "4", "64,000");
        p.row("scc.guide.cell.blue_giant", "5", "8", "512,000");
        p.row("scc.guide.cell.neutron_star", "2", "16", "scc.guide.cell.unlimited");
        p.row("scc.guide.cell.singularity", "1", "64", "scc.guide.cell.unlimited");
        p.note("values1");
        p.gap();
        p.head("stones");
        p.item(TierItems.UPGRADE_BASIC_TO_RED_DWARF, "stone");
        p.recipe(TierItems.UPGRADE_BASIC_TO_RED_DWARF);
        p.text("stone1");
        p.bullet("stone2");
        p.bullet("stone3");
        p.bullet("stone4");
        p.note("stone5");
        p.gap();
        p.head("range");
        p.item(TierItems.RANGE_UPGRADE, "range_upgrade");
        p.recipe(TierItems.RANGE_UPGRADE);
        p.item(TierItems.INFINITE_RANGE_UPGRADE, "infinite_range");
        p.recipe(TierItems.INFINITE_RANGE_UPGRADE);
        p.item(TierItems.DIMENSIONAL_UPGRADE, "dimensional");
        p.recipe(TierItems.DIMENSIONAL_UPGRADE);
        p.text("range1");
        p.bullet("range2");
        p.bullet("range3");
        p.note("range4");
        p.link("tools");
        p.link("forge");
        return chapter("tiers", GuideIcons.stack(TierItems.UPGRADE_BASIC_TO_RED_DWARF), p);
    }

    private static Chapter buildForge() {
        Page p = new Page("forge");
        p.item(GuideIcons.block(ForgeBlocks.STAR_FORGE), "block");
        p.recipe(GuideIcons.block(ForgeBlocks.STAR_FORGE));
        p.text("what");
        p.gap();
        p.head("structure");
        p.item(GuideIcons.block(ForgeBlocks.STAR_FORGE_FRAME), "frame");
        p.recipe(GuideIcons.block(ForgeBlocks.STAR_FORGE_FRAME));
        p.item(GuideIcons.block(ForgeBlocks.FOCUS_PYLON), "pylon");
        p.recipe(GuideIcons.block(ForgeBlocks.FOCUS_PYLON));
        p.text("structure1");
        p.bullet("structure2");
        p.note("structure3");
        p.gap();
        p.head("slots");
        p.text("slots1");
        p.bullet("slots2");
        p.bullet("slots3");
        p.note("slots4");
        p.gap();
        p.head("upgrades");
        p.item(ForgeMaterials.FORGE_OVERCLOCK, "overclock");
        p.recipe(ForgeMaterials.FORGE_OVERCLOCK);
        p.item(ForgeMaterials.FORGE_REGULATOR, "regulator");
        p.recipe(ForgeMaterials.FORGE_REGULATOR);
        p.text("upgrades1");
        p.bullet("upgrades2");
        p.bullet("upgrades3");
        p.gap();
        p.head("materials");
        p.item(ForgeMaterials.STELLAR_STEEL_INGOT, "steel");
        p.recipe(ForgeMaterials.STELLAR_STEEL_INGOT);
        p.item(ForgeMaterials.STAR_CORE_RED_DWARF, "core");
        p.recipe(ForgeMaterials.STAR_CORE_RED_DWARF);
        p.text("materials1");
        p.note("materials2");
        p.gap();
        p.head("anvil");
        p.item(GuideIcons.block(ForgeBlocks.STAR_ANVIL), "star_anvil");
        p.recipe(GuideIcons.block(ForgeBlocks.STAR_ANVIL));
        p.text("anvil1");
        p.bullet("anvil2");
        p.bullet("anvil3");
        p.note("anvil4");
        p.link("stellar_gear");
        p.link("tiers");
        p.link("sky");
        return chapter("forge", GuideIcons.block(ForgeBlocks.STAR_FORGE), p);
    }

    private static Chapter buildTools() {
        Page p = new Page("tools");
        p.item(WirelessItems.WIRELESS_TERMINAL, "wireless_terminal");
        p.recipe(WirelessItems.WIRELESS_TERMINAL);
        p.item(WirelessItems.WIRELESS_CRAFTING_TERMINAL, "wireless_crafting_terminal");
        p.recipe(WirelessItems.WIRELESS_CRAFTING_TERMINAL);
        p.text("wireless1");
        p.item(GuideIcons.block(TerminalMod.networkAntenna), "antenna");
        p.recipe(GuideIcons.block(TerminalMod.networkAntenna));
        p.text("antenna1");
        p.bullet("antenna2");
        p.bullet("antenna3");
        p.gap();
        p.head("wireless_net");
        p.item(GuideIcons.block(TerminalMod.wirelessTransmitter), "transmitter");
        p.recipe(GuideIcons.block(TerminalMod.wirelessTransmitter));
        p.item(GuideIcons.block(TerminalMod.wirelessReceiver), "receiver");
        p.recipe(GuideIcons.block(TerminalMod.wirelessReceiver));
        p.text("wireless_net1");
        p.bullet("wireless_net2");
        p.note("wireless_net3");
        p.gap();
        p.head("tools");
        p.item(PartsMod.itemWrench, "wrench");
        p.recipe(PartsMod.itemWrench);
        p.text("wrench1");
        p.item(PartsMod.itemNetworkTool, "network_tool");
        p.recipe(PartsMod.itemNetworkTool);
        p.text("network_tool1");
        p.bullet("network_tool2");
        p.item(PartsMod.itemSettingsCard, "settings_card");
        p.recipe(PartsMod.itemSettingsCard);
        p.text("settings_card1");
        p.note("settings_card2");
        p.gap();
        p.head("guide");
        p.item(GuideMod.ITEM_GUIDE, "guide_item");
        p.recipe(GuideMod.ITEM_GUIDE);
        p.text("guide1");
        p.bullet("guide2");
        p.link("distributor");
        return chapter("tools", GuideIcons.stack(PartsMod.itemNetworkTool), p);
    }

    private static Chapter buildPower() {
        Page p = new Page("power");
        p.item(controller(), "controller");
        p.recipe(controller());
        p.text("what");
        p.bullet("what2");
        p.bullet("what3");
        p.gap();
        p.head("costs");
        p.headRow("scc.guide.cell.block", "scc.guide.cell.fe_t");
        p.row("scc.guide.cell.network_cable", "0.1");
        p.row("scc.guide.cell.storage_connector", "0.5");
        p.row("scc.guide.cell.network_terminal", "1.0");
        p.row("scc.guide.cell.crafting_terminal", "1.5");
        p.row("scc.guide.cell.storage_monitor", "0.5");
        p.row("scc.guide.cell.network_antenna", "2.0");
        p.row("scc.guide.cell.wireless_receiver", "2.0");
        p.row("scc.guide.cell.processing_calculator", "1.0 then tier");
        p.row("scc.guide.cell.transfer_calculator", "1.0 then tier");
        p.row("scc.guide.cell.calculation_crafter", "2.0 then tier × units");
        p.row("scc.guide.cell.stellar_distributor", "4.0 (+0.1)");
        p.row("scc.guide.cell.star_forge", "0");
        p.row("scc.guide.cell.calculator_controller", "0");
        p.text("costs1");
        p.bullet("costs2");
        p.bullet("costs3");
        p.bullet("costs4");
        p.gap();
        p.head("window");
        p.text("window1");
        p.bullet("window2");
        p.bullet("window3");
        p.gap();
        p.head("upgradeall");
        p.text("upgrade1");
        p.bullet("upgrade2");
        p.bullet("upgrade3");
        p.bullet("upgrade4");
        p.gap();
        p.head("settings");
        p.text("settings1");
        p.bullet("settings2");
        p.bullet("settings3");
        p.bullet("settings4");
        p.bullet("settings5");
        p.bullet("settings6");
        p.note("settings7");
        p.gap();
        p.head("cmd");
        p.text("cmd1");
        p.bullet("cmd2");
        p.bullet("cmd3");
        p.bullet("cmd4");
        p.bullet("cmd5");
        p.link("automation");
        p.link("gt");
        return chapter("power", controller(), p);
    }

    private static Chapter buildFailures() {
        Page p = new Page("failures");
        p.text("intro");
        p.gap();
        p.head("log");
        p.text("log");
        p.gap();
        p.head("what");
        p.text("what");
        p.bullet("repeat");
        p.gap();
        p.head("report");
        p.text("report");
        p.bullet("chat");
        p.note("silent");
        p.link("power");
        return chapter("failures", controller(), p);
    }

    private static Chapter buildRecipes() {
        Page p = new Page("recipes");
        p.text("intro");
        p.bullet("intro2");
        p.bullet("intro3");
        p.gap();
        p.head("nei");
        p.text("nei1");
        p.bullet("nei2");
        p.bullet("nei3");
        p.note("nei4");
        p.gap();
        p.head("prep");
        p.text("prep1");
        p.bullet("prep2");
        p.bullet("prep3");
        p.note("prep4");
        p.gap();
        p.head("tree");
        p.text("tree1");
        p.bullet("tree2");
        p.bullet("tree3");
        p.note("tree4");
        p.gap();
        p.head("guide");
        p.text("guide1");
        p.bullet("guide2");
        p.link("forge");
        p.link("stellar_gear");
        p.link("sky");
        return chapter("recipes", GuideIcons.block(TerminalMod.calculatorMonitor), p);
    }

}
