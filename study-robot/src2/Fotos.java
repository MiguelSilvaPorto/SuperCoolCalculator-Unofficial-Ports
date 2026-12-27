package sccfotos;

import java.io.File;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

import com.mojang.blaze3d.platform.NativeImage;
import de.scc.calculator.client.screen.SccButton;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.items.*;

/** Study robot: opens every screen of SCC 1.7.3 and waits until it is really drawn before each picture. */
@Mod("sccfotos")
public class Fotos {

    static final int Y = 0, CX = 6, CZ = 8, MAX_BOTOES = 40;
    static final BlockPos NUCLEO = new BlockPos(CX, Y, CZ), ANTENA = new BlockPos(3, Y, 15), BAU = new BlockPos(2, Y, 13);
    static void clicaEm(BlockPos q) { mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(q).add(0, 0, -0.5), Direction.NORTH, q, false)); }
    record Passo(String nome, Runnable acao, BooleanSupplier pronto, int quadros, int msMin, int msMax) {}
    record Alvo(String nome, Block bloco, Item item, Runnable montar, List<Object[]> espera, int raio) {}
    static final Deque<Passo> fila = new ArrayDeque<>();
    static final Deque<Alvo> alvos = new ArrayDeque<>();
    static final Set<String> semTela = new TreeSet<>();
    static Passo atual; static int quadros; static long inicio, comeco; static boolean criado, estourou, montado; static int fotos;
    static boolean cenasFeitas; static int[] base; static String baseTela;

    public Fotos(IEventBus bus) { NeoForge.EVENT_BUS.addListener(Fotos::tick); NeoForge.EVENT_BUS.addListener(Fotos::quadro); NeoForge.EVENT_BUS.addListener(Fotos::semMouse); }
    static Field mx, my;
    /** Keeps the pointer in the corner so that no slot shows its hint. */
    static void semMouse(RenderFrameEvent.Pre e) { try { if (mx == null) { mx = MouseHandler.class.getDeclaredField("xpos"); my = MouseHandler.class.getDeclaredField("ypos"); mx.setAccessible(true); my.setAccessible(true); } if (mc().screen != null) { mx.setDouble(mc().mouseHandler, 1); my.setDouble(mc().mouseHandler, 1); } } catch (Exception x) { diz("mouse " + x); } }
    static final Set<String> vistos = new HashSet<>();
    /** One button of each kind is enough: equal slots, plus and minus, numbers and tiers open the same thing. */
    static boolean repetido(Screen s, SccButton k) {
        String r = rotulo(k).trim();
        if (r.equals("sem_nome")) return !vistos.add("slot " + k.w + "x" + k.h);
        if (r.matches("[-+=xX\u2212\u00d7<>]*\\s*\\d*\\s*[-+=%]?")) return true;
        if (r.matches("(Verm|Amar|Azul|N\u00eaut|Singul).{0,6}")) return !vistos.add("nivel");
        String c = r.replaceAll("\\d+", "#");
        return !vistos.add(k.tabStyle && !(s instanceof de.scc.calculator.client.screen.TerminalScreen) ? s.getClass().getSimpleName() + c : c + " " + k.glyph + " " + k.icon);
    }

    static Minecraft mc() { return Minecraft.getInstance(); }
    static ServerLevel mundo() { return mc().getSingleplayerServer().overworld(); }
    static ServerPlayer jogador() { return mc().getSingleplayerServer().getPlayerList().getPlayers().get(0); }
    static void servidor(Runnable r) { mc().getSingleplayerServer().execute(() -> { try { r.run(); } catch (Throwable t) { diz("erro servidor " + t); } }); }
    static void comando(String c) { MinecraftServer s = mc().getSingleplayerServer(); s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c); }
    static void diz(String t) { System.out.println("[FOTOS] " + t); }
    static Block b(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id.contains(":") ? id : "scc:" + id)); }
    static Item it(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse("scc:" + id)); }
    static void por(int x, int y, int z, Block k) { mundo().setBlockAndUpdate(new BlockPos(x, y, z), k.defaultBlockState()); }
    static boolean nivel(String p) { return p.matches(".*(blue_giant|neutron_star|red_dwarf|singularity|yellow_star).*"); }

    static void escreve(String t) { try { Files.write(new File(mc().gameDirectory, "telas.txt").toPath(), t.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (Exception x) { diz("erro escrita " + x); } }

    static void tick(ClientTickEvent.Post e) {
        Minecraft mc = mc();
        if (criado || !(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        criado = true; comeco = System.currentTimeMillis();
        LevelSettings s = new LevelSettings("estudo", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("estudo" + comeco, s, new WorldOptions(7L, false, false),
            r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
    }

    /** After each drawn frame. A step ends only when its condition holds and enough frames were drawn since. */
    static void quadro(RenderFrameEvent.Post e) {
        if (!criado || mc().level == null || mc().player == null || mc().getSingleplayerServer() == null || mc().getOverlay() != null) return;
        mc().getToasts().clear(); mc().gui.getChat().clearMessages(false);
        if (System.currentTimeMillis() - comeco > 1000L * 60 * 28) fim("tempo");
        try {
            if (!montado) { montado = true; preparar(); if (!MODO) listar(); }
            if (atual == null) {
                if (fila.isEmpty()) { if (alvos.isEmpty()) { if (MODO && !cenasFeitas) { cenasFeitas = true; cenas(); } else fim("completo"); } else abrirAlvo(alvos.poll()); }
                atual = fila.poll(); if (atual == null) return;
                quadros = 0; inicio = System.currentTimeMillis(); atual.acao.run(); return;
            }
            long ms = System.currentTimeMillis() - inicio;
            if (atual.pronto.getAsBoolean()) quadros++;
            if (quadros >= atual.quadros && ms >= atual.msMin) { estourou = false; atual = null; }
            else if (ms > atual.msMax) { estourou = true; if (!atual.nome.isEmpty()) diz("nao ficou pronto: " + atual.nome); atual = null; }
        } catch (Throwable t) { diz("erro passo " + t); t.printStackTrace(); atual = null; }
    }

    static void fim(String como) {
        escreve("\nSEM TELA: " + String.join(", ", semTela) + "\nFIM " + como + "\n");
        diz("FIM " + como + " fotos=" + fotos + " faltavam=" + alvos.size() + " segundos=" + (System.currentTimeMillis() - comeco) / 1000);
        Runtime.getRuntime().halt(0);
    }

    static Passo faz(Runnable r) { return new Passo("", r, () -> true, 1, 0, 1000); }

    static void preparar() {
        fila.add(new Passo("mundo pronto", () -> { mc().options.renderDistance().set(12); servidor(() -> { jogador().getAbilities().flying = true; jogador().onUpdateAbilities(); jogador().teleportTo(mundo(), 6.5, 2, 2, 0F, 0F); }); }, () -> mc().level.isLoaded(NUCLEO) && mc().screen == null, 20, 1500, 60000));
        fila.add(new Passo("rede pronta", () -> servidor(() -> {
            comando("gamerule sendCommandFeedback false"); comando("scc power off"); comando("fill -8 -20 -10 22 -1 18 minecraft:stone"); comando("setworldspawn 6 0 2"); comando("time set 6000"); comando("gamerule doDaylightCycle false"); comando("gamerule doMobSpawning false"); comando("gamerule announceAdvancements false");
            for (int i = 0; i <= 12; i++) por(i, Y, 14, b("cable"));
            por(1, Y, 15, b("calculator_controller")); por(3, Y, 15, b("network_antenna")); por(5, Y, 15, b("calculation_crafter")); por(7, Y, 15, b("fluid_storage"));
            mundo().setBlockAndUpdate(new BlockPos(-1, Y, 14), b("storage_connector").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
            por(-2, Y, 14, Blocks.CHEST);
            encher((Container) mundo().getBlockEntity(new BlockPos(-2, Y, 14)));
        }), () -> mc().level.getBlockState(new BlockPos(-2, Y, 14)).is(Blocks.CHEST), 10, 1000, 20000));
    }
    static void encher(Container c) {
        Item[] v = { Items.COBBLESTONE, Items.OAK_LOG, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.REDSTONE, Items.COAL, Items.GLASS, Items.CHEST, Items.EMERALD, Items.LAPIS_LAZULI, Items.OBSIDIAN, Items.SAND, Items.STRING, Items.BREAD, Items.ENDER_PEARL, Items.QUARTZ, Items.COPPER_INGOT };
        for (int i = 0; i < v.length; i++) c.setItem(i, new ItemStack(v[i], Math.min(v[i].getDefaultMaxStackSize(), 64 - i)));
    }

    static final Map<String, String[]> MODULOS = new LinkedHashMap<>();
    static final boolean MODO = !System.getProperty("fotos.modulos", "").isEmpty();
    static {
        MODULOS.put("processing_calculator", new String[] { "routing_module", "supply_module", "pattern_module" });
        MODULOS.put("stellar_distributor", new String[] { "charging_module", "fe_module", "source_module", "range_upgrade" });
        MODULOS.put("star_forge", new String[] { "forge_overclock", "forge_regulator" });
        MODULOS.put("star_quarry_singularity", new String[] { "quarry_card_filter", "quarry_card_fill", "quarry_card_fluids", "quarry_card_fortune", "quarry_card_ores", "quarry_card_void" });
        MODULOS.put("star_quarry_neutron_star", new String[] { "quarry_card_orbital", "quarry_card_silk" });
        MODULOS.put("network_antenna", new String[] { "range_upgrade", "infinite_range_upgrade", "dimensional_upgrade" });
        MODULOS.put("wireless_transmitter", new String[] { "range_upgrade", "infinite_range_upgrade", "dimensional_upgrade" });
        MODULOS.put("star_anvil", new String[] { "stellar_drill", "stellar_module_speed", "stellar_module_fortune", "stellar_module_efficiency" });
        MODULOS.put("constellation_pedestal", new String[] { "stellar_pocket", "constellation_expansion_i", "constellation_expansion_ii" });
    }
    /** Puts each module into the first free slot of the open machine that takes it, never into the player inventory. */
    static void encaixar(String[] ids) {
        var m = jogador().containerMenu;
        for (String id : ids) {
            ItemStack s = new ItemStack(it(id)); boolean ok = false;
            for (var v : m.slots) if (v.container != jogador().getInventory() && !v.hasItem() && v.mayPlace(s)) { v.set(s.copy()); ok = true; break; }
            diz("modulo " + id + (ok ? " encaixado" : " NAO coube em " + m.getClass().getSimpleName()));
        }
        m.broadcastChanges();
    }
    static void vira(Vec3 olho, Vec3 alvo) { Vec3 d = alvo.subtract(olho); mc().player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z))); mc().player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))); mc().player.yRotO = mc().player.getYRot(); mc().player.xRotO = mc().player.getXRot(); }
    static void voar(Vec3 p) { servidor(() -> { jogador().getAbilities().flying = true; jogador().onUpdateAbilities(); jogador().teleportTo(mundo(), p.x, p.y, p.z, 0F, 0F); }); }
    /** Several pictures without any window: the bent beam and the quarry at work. */
    static void cenas() {
        fila.add(fechar()); fila.add(faz(() -> { mc().options.hideGui = true; servidor(() -> comando("time set 18000")); }));
        Alvo h = alvoPor("sky_harvester"); fila.add(new Passo("feixe", () -> servidor(h.montar), () -> chegou(h), 10, 3000, 15000));
        double turno = 18000 / 24000.0; Vec3 dir = de.scc.calculator.star.SkyObject.SINGULARITY.direction(turno), lente = new Vec3(CX + 0.5, Y + 3.15, CZ + 0.5), lado = dir.cross(new Vec3(0, 1, 0)).normalize();
        filme("cena-feixe-perto", lente.add(dir.scale(12)).add(lado.scale(-4)).add(0, 2, 0), lente.add(dir.scale(110)).add(lado.scale(2)), 14, 450);
        filme("cena-feixe-lado", lente.add(dir.scale(45)).add(lado.scale(-22)), lente.add(dir.scale(95)), 8, 750);
        filme("cena-feixe-cima", lente.add(dir.scale(20)).add(0, 22, 0), lente.add(dir.scale(70)), 8, 750);
        fila.add(faz(() -> servidor(() -> comando("time set 6000"))));
        for (String n : new String[] { "star_quarry_yellow_star", "star_quarry_singularity" }) {
            Alvo q = alvoPor(n); fila.add(new Passo("pedreira " + n, () -> servidor(q.montar), () -> chegou(q), 8, 900, 15000)); fila.add(abrir(q));
            fila.add(new Passo("", () -> { for (SccButton k : botoes(mc().screen)) if (rotulo(k).startsWith("Iniciar")) { k.click(k.x + 2, k.y + 2); break; } }, () -> true, 5, 700, 3000)); fila.add(fechar());
            fila.add(faz(() -> { var be = mc().level.getBlockEntity(NUCLEO); if (be instanceof de.scc.calculator.network.StarQuarryBlockEntity s) { Vec3 c = de.scc.calculator.client.star.StarQuarryRenderer.starPos(s).add(Vec3.atLowerCornerOf(NUCLEO)); Deque<Passo> resto = new ArrayDeque<>(fila); fila.clear(); filme("cena-" + n, c.add(-8, 2, -5), c.add(0, -3, 0), 24, 60); fila.addAll(resto); } else diz("pedreira sem dados: " + be); }));
        }
    }
    static void filme(String nome, Vec3 olho, Vec3 alvo, int n, int ms) {
        fila.add(new Passo("ir " + nome, () -> voar(olho), () -> mc().player.position().distanceTo(olho) < 3, 10, 1500, 20000));
        for (int i = 0; i < n; i++) { int q = i; fila.add(new Passo("", () -> vira(mc().player.getEyePosition(), alvo), () -> true, 2, ms, 5000)); fila.add(faz(() -> imagem(nome + "-" + (q < 10 ? "0" : "") + q, false))); }
    }
    static Alvo alvoPor(String n) { List<Alvo> antes = new ArrayList<>(alvos); alvos.clear(); so = n; listar(); Alvo a = alvos.poll(); alvos.clear(); alvos.addAll(antes); return a; }
    static String so = System.getProperty("fotos.so", "");

    static void listar() {
        Map<String, Block> frente = new HashMap<>();
        for (String s : new String[] { "storage_connector", "transfer_calculator", "interface" }) frente.put(s, Blocks.CHEST);
        for (String s : new String[] { "processing_calculator", "advanced_processing_calculator", "custom_processing_calculator" }) frente.put(s, Blocks.FURNACE);
        frente.put("breaking_calculator", Blocks.STONE); frente.put("destructor", Blocks.STONE);
        List<String> ordem = new ArrayList<>(List.of("terminal", "crafting_terminal", "calculator_controller", "storage_connector", "custom_processing_calculator", "transfer_calculator", "item_storage", "interface", "requester"));
        for (Block k : BuiltInRegistries.BLOCK) { ResourceLocation r = BuiltInRegistries.BLOCK.getKey(k); if (r.getNamespace().equals("scc") && !nivel(r.getPath()) && !r.getPath().startsWith("wall_") && !ordem.contains(r.getPath())) ordem.add(r.getPath()); }
        if (MODO && !so.isEmpty()) { ordem.clear(); ordem.addAll(Arrays.asList(so.split(","))); }
        for (String n : ordem) {
            if (!so.isEmpty() && !Arrays.asList(so.split(",")).contains(n)) continue;
            Block k = b(n), f = frente.get(n);
            List<int[]> pecas = new ArrayList<>(); List<Block> tipos = new ArrayList<>(); int raio = 0;
            Object[][] m = switch (n) {
                case "star_forge" -> new Object[][] { { 1, "star_forge_frame", "focus_pylon", 1, 0, "" } };
                case "stellar_cradle" -> new Object[][] { { 1, "star_forge_frame", "confinement_coil", 1, 0, "" } };
                case "big_stellar_cradle" -> new Object[][] { { 2, "cradle_deck", "cradle_obelisk", 2, 0, "" } };
                case "huge_stellar_cradle" -> new Object[][] { { 3, "cradle_deck", "cradle_obelisk", 2, 0, "" } };
                case "big_calculation_crafter" -> new Object[][] { { 1, "crafter_lattice", "crafter_spire", 1, 0, "" } };
                case "huge_calculation_crafter" -> new Object[][] { { 2, "crafter_lattice", "crafter_spire", 2, 0, "" } };
                case "sky_harvester" -> new Object[][] { { 0, "", "", 0, 2, "harvester_mast" } };
                case "big_sky_harvester" -> new Object[][] { { 1, "harvester_mirror", "", 0, 3, "harvester_mast" } };
                case "huge_sky_harvester" -> new Object[][] { { 2, "harvester_mirror", "", 0, 5, "harvester_mast" } };
                default -> null;
            };
            if (m != null) {
                raio = (Integer) m[0][0];
                for (int dx = -raio; dx <= raio; dx++) for (int dz = -raio; dz <= raio; dz++) if (dx != 0 || dz != 0) { pecas.add(new int[] { dx, 0, dz }); tipos.add(b((String) m[0][1])); }
                for (int h = 1; h <= (Integer) m[0][3]; h++) for (int sx = -1; sx < 2; sx += 2) for (int sz = -1; sz < 2; sz += 2) { pecas.add(new int[] { sx * raio, h, sz * raio }); tipos.add(b((String) m[0][2])); }
                for (int h = 1; h <= (Integer) m[0][4]; h++) { pecas.add(new int[] { 0, h, 0 }); tipos.add(b((String) m[0][5])); }
            }
            if (f != null) { pecas.add(new int[] { 0, 0, -1 }); tipos.add(f); }
            List<Object[]> esp = new ArrayList<>();
            for (int i = 0; i < pecas.size(); i++) esp.add(new Object[] { NUCLEO.offset(pecas.get(i)[0], pecas.get(i)[1], pecas.get(i)[2]), tipos.get(i) });
            final int rr = raio;
            alvos.add(new Alvo("bloco-" + n, k, null, () -> {
                for (int x = CX - 5; x <= CX + 5; x++) for (int z = CZ - 5; z <= CZ + 5; z++) for (int y = 0; y < 8; y++) { BlockPos q = new BlockPos(x, Y + y, z); if (!mundo().getBlockState(q).isAir()) mundo().setBlock(q, Blocks.AIR.defaultBlockState(), 2); }
                for (ItemEntity i : mundo().getEntitiesOfClass(ItemEntity.class, new AABB(NUCLEO).inflate(30))) i.discard();
                jogador().getInventory().clearContent();
                for (int z = CZ + rr + 1; z < 14; z++) por(CX, Y, z, b("cable"));
                mundo().setBlockAndUpdate(NUCLEO, k.defaultBlockState());
                for (Object[] o : esp) { mundo().setBlockAndUpdate((BlockPos) o[0], ((Block) o[1]).defaultBlockState()); if (o[1] == Blocks.CHEST) encher((Container) mundo().getBlockEntity((BlockPos) o[0])); }
                jogador().teleportTo(mundo(), CX + 0.5, Y, CZ - rr - (f != null ? 2.6 : 1.8), 0F, 35F);
                IItemHandler h = mundo().getCapability(Capabilities.ItemHandler.BLOCK, NUCLEO, null);
                if (n.contains("sky_harvester") && h != null) ItemHandlerHelper.insertItem(h, new ItemStack(it("lens_singularity")), false);
            }, esp, raio));
        }
        for (Item k : BuiltInRegistries.ITEM) { ResourceLocation r = BuiltInRegistries.ITEM.getKey(k); if (r.getNamespace().equals("scc") && !(k instanceof BlockItem) && !nivel(r.getPath()) && (so.isEmpty() || Arrays.asList(so.split(",")).contains(r.getPath())))
            alvos.add(new Alvo("item-" + r.getPath(), null, k, () -> { jogador().getInventory().clearContent(); jogador().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(k)); por(2, Y, 13, Blocks.CHEST); encher((Container) mundo().getBlockEntity(BAU)); jogador().teleportTo(mundo(), 3.5, Y, 12.2, 0F, -20F); }, List.of(), 0)); }
        for (String n : new String[] { "wireless_terminal", "wireless_crafting_terminal", "settings_card", "stellar_pocket", "network_tool" }) if (so.isEmpty()) alvos.add(new Alvo("item-" + n + "+agachado", null, it(n), () -> { jogador().getInventory().clearContent(); jogador().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(it(n))); }, List.of(), 0));
        diz("alvos " + alvos.size());
    }

    static boolean chegou(Alvo a) {
        if (a.item != null) return mc().player.getMainHandItem().is(a.item);
        Block k = mc().level.getBlockState(NUCLEO).getBlock();
        boolean velho = a.nome.contains("processing_calculator") && BuiltInRegistries.BLOCK.getKey(k).getPath().contains("processing_calculator");
        if (k != a.bloco && !velho) return false;
        for (Object[] o : a.espera) if (!mc().level.getBlockState((BlockPos) o[0]).is((Block) o[1])) return false;
        return mc().player.distanceToSqr(CX + 0.5, Y, CZ) < 40;
    }
    static void zeraAbas() { for (String[] q : new String[][] { { "CalculatorControllerScreen", "tab" }, { "ProcessorConfigScreen", "rememberedTab" } }) try { Field f = Class.forName("de.scc.calculator.client.screen." + q[0]).getDeclaredField(q[1]); f.setAccessible(true); f.setInt(null, 0); } catch (Exception x) { diz("aba " + x); } }

    static void usar(Alvo a) {
        zeraAbas();
        if (a.nome.equals("item-portable_scanner")) clicaEm(BAU);
        else if (a.nome.equals("item-network_tool")) clicaEm(ANTENA);
        else if (a.item != null) mc().gameMode.useItem(mc().player, InteractionHand.MAIN_HAND);
        else mc().gameMode.useItemOn(mc().player, InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(CX + 0.5, Y + 0.5, CZ), Direction.NORTH, NUCLEO, false));
    }
    static Passo fechar() { return new Passo("fechar", () -> { if (mc().screen != null) mc().player.closeContainer(); mc().setScreen(null); }, () -> mc().screen == null, 2, 100, 3000); }
    static Passo abrir(Alvo a) { return new Passo("", () -> usar(a), () -> mc().screen != null, 5, 350, a.item != null ? 1500 : 4000); }

    static void abrirAlvo(Alvo a) {
        fila.add(fechar());
        fila.add(new Passo("montar " + a.nome, () -> servidor(a.montar), () -> chegou(a), 6, a.raio > 0 ? 1600 : 500, 15000));
        if (a.nome.matches("item-(wireless|wormhole_remote).*")) { fila.add(new Passo("", () -> clicaEm(ANTENA), () -> true, 6, 700, 3000)); fila.add(fechar()); }
        if (a.nome.endsWith("+agachado")) fila.add(new Passo("", () -> mc().options.keyShift.setDown(true), () -> mc().player.isShiftKeyDown(), 5, 400, 2000));
        fila.add(abrir(a));
        fila.add(new Passo("", () -> {}, () -> true, 6, mc().screen == null ? 700 : 700, 3000));
        fila.add(faz(() -> {
            mc().options.keyShift.setDown(false);
            Screen s = mc().screen;
            if (s == null) { semTela.add(a.nome); imagem(a.nome + "__sem-tela", false); return; }
            base = null; imagem(a.nome, false); baseTela = s.getClass().getName(); relata(a.nome, s);
            if (MODO) {
                for (SccButton k : botoes(s)) repetido(s, k);
                String[] ids = MODULOS.get(a.nome.substring(6)); Deque<Passo> resto = new ArrayDeque<>(fila); fila.clear();
                fila.add(new Passo("", () -> servidor(() -> encaixar(ids)), () -> true, 6, 900, 4000)); fila.add(fechar()); fila.add(abrir(a));
                fila.add(faz(() -> { base = null; imagem(a.nome + "+modulos", false); relata(a.nome + "+modulos", mc().screen); botoesDe(a, mc().screen); })); fila.addAll(resto); return;
            }
            botoesDe(a, s);
        }));
    }
    static void botoesDe(Alvo a, Screen s) {
            if (s == null) return;
            List<SccButton> l = botoes(s); int n = Math.min(l.size(), MAX_BOTOES);
            if (a.nome.endsWith("+agachado")) return;
            if (s.getClass().getSimpleName().equals("ProcessorConfigScreen")) for (int t = 1; t <= 3; t++) { int q = t; testa(a, a.nome + "__aba" + q, () -> { Method m = s.getClass().getDeclaredMethod("selectTab", int.class); m.setAccessible(true); m.invoke(mc().screen, q); return null; }); }
            for (int i = 0; i < n; i++) { SccButton k = l.get(i); if (!k.active || k.hidden || k.w <= 0 || repetido(s, k)) continue; int q = i; String r = rotulo(k);
                testa(a, a.nome + "__b" + (i < 10 ? "0" : "") + i + "-" + r.replaceAll("[^\\p{L}\\p{N}]+", "_").replaceAll("^(.{0,32}).*$", "$1"), () -> { List<SccButton> z = botoes(mc().screen); if (q < z.size()) { SccButton w = z.get(q); w.click(w.x + w.w / 2.0, w.y + w.h / 2.0); } return null; }); }
    }
    static void testa(Alvo a, String nome, java.util.concurrent.Callable<Object> clique) {
        fila.add(fechar()); fila.add(abrir(a));
        fila.add(new Passo("", () -> { if (mc().screen != null) try { clique.call(); } catch (Exception x) { diz("clique " + nome + " " + x); } }, () -> true, 6, 350, 3000));
        fila.add(faz(() -> { if (mc().screen != null && imagem(nome, true)) relata(nome, mc().screen); }));
    }

    static String rotulo(SccButton k) {
        if (k.label != null && !k.label.isBlank()) return k.label;
        if (k.tooltip != null && !k.tooltip.isBlank()) return k.tooltip;
        if (k.tipLines != null && !k.tipLines.isEmpty()) return k.tipLines.get(0).getString();
        return k.glyph != null ? k.glyph : k.icon != null ? k.icon : "sem_nome";
    }
    static List<SccButton> botoes(Object tela) { List<SccButton> r = new ArrayList<>(); if (tela != null) junta(tela, r, Collections.newSetFromMap(new IdentityHashMap<>()), 0); return r; }
    static void junta(Object o, List<SccButton> r, Set<Object> visto, int fundo) {
        if (o == null || !visto.add(o)) return;
        if (o instanceof SccButton k) { r.add(k); return; }
        if (o instanceof Collection<?> c) { if (c.size() < 300) for (Object x : new ArrayList<>(c)) if (x instanceof SccButton || x != null && x.getClass().getName().matches("de\\.scc\\..*Panel.*")) junta(x, r, visto, fundo); return; }
        if (fundo > 2) return;
        for (Class<?> c = o.getClass(); c != null && c.getName().startsWith("de.scc."); c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            try { f.setAccessible(true); Object v = f.get(o); if (v instanceof SccButton || v instanceof Collection<?> || v != null && v.getClass().getName().matches("de\\.scc\\.calculator\\.client\\..*(Panel|Bar|Rail).*")) junta(v, r, visto, fundo + 1); } catch (Exception x) { }
        }
    }

    /** Saves the frame just drawn. With so = true only if it differs from the first picture of the screen. */
    static boolean imagem(String nome, boolean so) {
        NativeImage n = Screenshot.takeScreenshot(mc().getMainRenderTarget());
        int[] a = new int[160 * 90]; for (int y = 0; y < 90; y++) for (int x = 0; x < 160; x++) a[y * 160 + x] = n.getPixelRGBA(x * n.getWidth() / 160, y * n.getHeight() / 90);
        if (so && base != null && mc().screen != null && mc().screen.getClass().getName().equals(baseTela)) { int d = 0; for (int i = 0; i < a.length; i++) if (a[i] != base[i]) d++; if (d < a.length * 0.004) { n.close(); return false; } }
        if (!so) base = a;
        fotos++; File f = new File(mc().gameDirectory, "screenshots"); f.mkdirs();
        try { n.writeToFile(new File(f, nome + ".png")); } catch (Exception x) { diz("foto " + x); } finally { n.close(); }
        return true;
    }
    static void relata(String nome, Screen s) {
        StringBuilder t = new StringBuilder("\n## " + nome + " | " + s.getClass().getSimpleName() + " | " + s.getTitle().getString() + " | " + s.width + "x" + s.height + "\n");
        if (s instanceof AbstractContainerScreen<?> a) t.append("janela ").append(a.getGuiLeft()).append(",").append(a.getGuiTop()).append(" ").append(a.getXSize()).append("x").append(a.getYSize()).append(" slots ").append(a.getMenu().slots.size()).append("\n");
        for (SccButton k : botoes(s)) if (!k.hidden && k.w > 0) t.append("- ").append(k.tabStyle ? "ABA " : "").append(k.x).append(",").append(k.y).append(" ").append(k.w).append("x").append(k.h).append(" \"").append(rotulo(k).replace('\n', ' ')).append("\"").append(k.active ? "" : " (desligado)").append("\n");
        escreve(t.toString());
    }
}