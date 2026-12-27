package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.Item;

/**
 * Resolves stable item names for recipe fingerprints and cache files. The game uses registry names
 * such as {@code minecraft:stone}; numeric item ids are never used because they differ between
 * worlds and mod load orders.
 */
interface ItemNames {

    String nameOf(Item item);

    Item itemOf(String name);

    static ItemNames registry() {
        return RegistryItemNames.INSTANCE;
    }

    final class RegistryItemNames implements ItemNames {

        static final RegistryItemNames INSTANCE = new RegistryItemNames();

        private RegistryItemNames() {}

        @Override
        public String nameOf(Item item) {
            if (item == null) {
                return null;
            }
            try {
                String name = Item.itemRegistry.getNameForObject(item);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            } catch (RuntimeException e) {
                // Fall through to the delegate name and finally to a local marker.
            } catch (LinkageError e) {
                // Outside a game launch the registry may not be bootstrapped.
            }
            try {
                String delegateName = item.delegate.name();
                if (delegateName != null && !delegateName.isEmpty()) {
                    return delegateName;
                }
            } catch (RuntimeException e) {
                // Ignore and use the local marker below.
            } catch (LinkageError e) {
                // Ignore and use the local marker below.
            }
            String unlocalized = null;
            try {
                unlocalized = item.getUnlocalizedName();
            } catch (RuntimeException e) {
                // Ignore and use the class name below.
            }
            String base = unlocalized == null || unlocalized.isEmpty() ? item.getClass()
                .getName() : unlocalized;
            return "unregistered:" + base + "#" + Integer.toHexString(System.identityHashCode(item));
        }

        @Override
        public Item itemOf(String name) {
            if (name == null || name.isEmpty() || name.startsWith("unregistered:")) {
                return null;
            }
            try {
                Object value = Item.itemRegistry.getObject(name);
                return value instanceof Item ? (Item) value : null;
            } catch (RuntimeException e) {
                return null;
            } catch (LinkageError e) {
                return null;
            }
        }
    }
}
