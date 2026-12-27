/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting recipes of the network parts translated from Super Cool Calculator 1.7.3 recipe
 * JSONs (MIT, XxRonaldxX): interface, requester, redstone_emitter, wall_redstone_emitter,
 * toggle_bus, wrench, network_tool, settings_card, item_collector, constructor, destructor.
 * Kept in its own table because SccRecipes/SccPort are reserved for other tasks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Data-driven recipe table of the network parts; {@link #register()} adds it to the game. */
public final class PartsRecipes {

    public enum Kind {
        SHAPED,
        SHAPELESS
    }

    public enum Token {
        IRON_INGOT,
        REDSTONE,
        PAPER,
        HOPPER,
        COMPARATOR,
        LEVER,
        PISTON,
        IRON_PICKAXE,
        CABLE,
        STORAGE_CONNECTOR,
        STORAGE_TERMINAL,
        INTERFACE,
        REQUESTER,
        REDSTONE_EMITTER,
        WALL_REDSTONE_EMITTER,
        TOGGLE_BUS,
        WRENCH,
        NETWORK_TOOL,
        SETTINGS_CARD,
        ITEM_COLLECTOR,
        CONSTRUCTOR,
        DESTRUCTOR
    }

    public static final class Definition {

        private final String id;
        private final Kind kind;
        private final List<String> pattern;
        private final Map<Character, Token> key;
        private final List<Token> shapeless;
        private final Token output;

        Definition(String id, Kind kind, List<String> pattern, Map<Character, Token> key, List<Token> shapeless,
            Token output) {
            this.id = id;
            this.kind = kind;
            this.pattern = Collections.unmodifiableList(new ArrayList<String>(pattern));
            this.key = Collections.unmodifiableMap(new LinkedHashMap<Character, Token>(key));
            this.shapeless = Collections.unmodifiableList(new ArrayList<Token>(shapeless));
            this.output = output;
        }

        public String id() {
            return id;
        }

        public Kind kind() {
            return kind;
        }

        public List<String> pattern() {
            return pattern;
        }

        public Map<Character, Token> key() {
            return key;
        }

        public List<Token> shapeless() {
            return shapeless;
        }

        public Token output() {
            return output;
        }

        /** Returns the token at a shaped grid position, or null when that cell is blank. */
        public Token at(int row, int col) {
            if (row < 0 || row >= pattern.size()) {
                return null;
            }
            String line = pattern.get(row);
            if (col < 0 || col >= line.length()) {
                return null;
            }
            char symbol = line.charAt(col);
            return symbol == ' ' ? null : key.get(Character.valueOf(symbol));
        }

        public int outputCount() {
            return 1;
        }
    }

    private PartsRecipes() {}

    private static Definition shaped(String id, Token output, String... rows) {
        List<String> pattern = new ArrayList<String>();
        Map<Character, Token> key = new LinkedHashMap<Character, Token>();
        for (String row : rows) {
            pattern.add(row);
        }
        return new Definition(id, Kind.SHAPED, pattern, key, Collections.<Token>emptyList(), output);
    }

    private static Definition with(Definition definition, char symbol, Token token) {
        Map<Character, Token> key = new LinkedHashMap<Character, Token>(definition.key);
        key.put(Character.valueOf(symbol), token);
        return new Definition(
            definition.id,
            definition.kind,
            definition.pattern,
            key,
            definition.shapeless,
            definition.output);
    }

    private static Definition shapeless(String id, Token output, Token... ingredients) {
        List<Token> list = new ArrayList<Token>();
        Collections.addAll(list, ingredients);
        return new Definition(
            id,
            Kind.SHAPELESS,
            Collections.<String>emptyList(),
            Collections.<Character, Token>emptyMap(),
            list,
            output);
    }

    public static List<Definition> definitions() {
        List<Definition> list = new ArrayList<Definition>();
        list.add(
            with(
                with(
                    with(shaped("interface", Token.INTERFACE, "IHI", "HCH", "IHI"), 'I', Token.IRON_INGOT),
                    'H',
                    Token.HOPPER),
                'C',
                Token.STORAGE_CONNECTOR));
        list.add(
            with(
                with(
                    with(
                        with(shaped("requester", Token.REQUESTER, "IPI", "RTR", "III"), 'I', Token.IRON_INGOT),
                        'P',
                        Token.PAPER),
                    'R',
                    Token.REDSTONE),
                'T',
                Token.STORAGE_TERMINAL));
        list.add(
            with(
                with(
                    with(
                        with(
                            shaped("redstone_emitter", Token.REDSTONE_EMITTER, "IRI", "RCR", "ITI"),
                            'I',
                            Token.IRON_INGOT),
                        'R',
                        Token.REDSTONE),
                    'C',
                    Token.COMPARATOR),
                'T',
                Token.STORAGE_TERMINAL));
        list.add(shapeless("wall_redstone_emitter", Token.WALL_REDSTONE_EMITTER, Token.REDSTONE_EMITTER));
        list.add(
            with(
                with(
                    with(shaped("toggle_bus", Token.TOGGLE_BUS, " R ", "CLC", " R "), 'R', Token.REDSTONE),
                    'C',
                    Token.CABLE),
                'L',
                Token.LEVER));
        list.add(
            with(
                with(shaped("wrench", Token.WRENCH, "I I", " R ", " I "), 'I', Token.IRON_INGOT),
                'R',
                Token.REDSTONE));
        list.add(
            with(
                with(shaped("network_tool", Token.NETWORK_TOOL, " IR", " I ", " I "), 'I', Token.IRON_INGOT),
                'R',
                Token.REDSTONE));
        list.add(
            with(
                with(
                    with(shaped("settings_card", Token.SETTINGS_CARD, "PPP", "RCR", "PPP"), 'P', Token.PAPER),
                    'R',
                    Token.REDSTONE),
                'C',
                Token.COMPARATOR));
        list.add(
            with(
                with(
                    with(
                        with(
                            shaped("item_collector", Token.ITEM_COLLECTOR, "IHI", "RCR", "ICI"),
                            'I',
                            Token.IRON_INGOT),
                        'H',
                        Token.HOPPER),
                    'R',
                    Token.REDSTONE),
                'C',
                Token.CABLE));
        list.add(
            with(
                with(
                    with(shaped("constructor", Token.CONSTRUCTOR, "IPI", "PCP", "IPI"), 'I', Token.IRON_INGOT),
                    'P',
                    Token.PISTON),
                'C',
                Token.STORAGE_CONNECTOR));
        list.add(
            with(
                with(
                    with(
                        with(shaped("destructor", Token.DESTRUCTOR, "IPI", "KCK", "IPI"), 'I', Token.IRON_INGOT),
                        'P',
                        Token.PISTON),
                    'K',
                    Token.IRON_PICKAXE),
                'C',
                Token.STORAGE_CONNECTOR));
        return Collections.unmodifiableList(list);
    }

    private static Object resolve(Token token) {
        switch (token) {
            case IRON_INGOT:
                return Items.iron_ingot;
            case REDSTONE:
                return Items.redstone;
            case PAPER:
                return Items.paper;
            case HOPPER:
                return Item.getItemFromBlock(Blocks.hopper);
            case COMPARATOR:
                return Items.comparator;
            case LEVER:
                return Item.getItemFromBlock(Blocks.lever);
            case PISTON:
                return Item.getItemFromBlock(Blocks.piston);
            case IRON_PICKAXE:
                return Items.iron_pickaxe;
            case CABLE:
                return SccPort.cable == null ? null : Item.getItemFromBlock(SccPort.cable);
            case STORAGE_CONNECTOR:
                return SccPort.storageConnector == null ? null : Item.getItemFromBlock(SccPort.storageConnector);
            case STORAGE_TERMINAL:
                return SccPort.storageTerminal == null ? null : Item.getItemFromBlock(SccPort.storageTerminal);
            case INTERFACE:
                return itemOfBlock(PartsMod.blockInterface);
            case REQUESTER:
                return itemOfBlock(PartsMod.blockRequester);
            case REDSTONE_EMITTER:
                return itemOfBlock(PartsMod.blockRedstoneEmitter);
            case WALL_REDSTONE_EMITTER:
                return itemOfBlock(PartsMod.blockWallRedstoneEmitter);
            case TOGGLE_BUS:
                return itemOfBlock(PartsMod.blockToggleBus);
            case WRENCH:
                return PartsMod.itemWrench;
            case NETWORK_TOOL:
                return PartsMod.itemNetworkTool;
            case SETTINGS_CARD:
                return PartsMod.itemSettingsCard;
            case ITEM_COLLECTOR:
                return itemOfBlock(PartsMod.blockItemCollector);
            case CONSTRUCTOR:
                return itemOfBlock(PartsMod.blockConstructor);
            case DESTRUCTOR:
                return itemOfBlock(PartsMod.blockDestructor);
            default:
                return null;
        }
    }

    private static Item itemOfBlock(Block block) {
        return block == null ? null : Item.getItemFromBlock(block);
    }

    private static ItemStack outputStack(Token token) {
        Object value = resolve(token);
        if (value instanceof Item) {
            return new ItemStack((Item) value, 1, 0);
        }
        if (value instanceof Block) {
            return new ItemStack((Block) value, 1, 0);
        }
        return null;
    }

    /** Registers all eleven recipes; call once after blocks and items are registered. */
    public static void register() {
        for (Definition definition : definitions()) {
            ItemStack output = outputStack(definition.output());
            if (output == null) {
                continue;
            }
            if (definition.kind() == Kind.SHAPELESS) {
                Object[] args = new Object[definition.shapeless()
                    .size()];
                boolean ok = true;
                for (int i = 0; i < args.length; i++) {
                    args[i] = resolve(
                        definition.shapeless()
                            .get(i));
                    if (args[i] == null) {
                        ok = false;
                    }
                }
                if (ok) {
                    GameRegistry.addShapelessRecipe(output, args);
                }
            } else {
                List<Object> args = new ArrayList<Object>();
                for (String row : definition.pattern()) {
                    args.add(row);
                }
                boolean ok = true;
                for (Map.Entry<Character, Token> entry : definition.key()
                    .entrySet()) {
                    Object ingredient = resolve(entry.getValue());
                    if (ingredient == null) {
                        ok = false;
                        break;
                    }
                    args.add(entry.getKey());
                    args.add(ingredient);
                }
                if (ok) {
                    GameRegistry.addShapedRecipe(output, args.toArray());
                }
            }
        }
    }
}
