package io.github.miguelsilvaporto.sccport.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Storage adapter that always reads the controller's current network view. */
public final class ControllerDynamicStorage implements ControllerStorage {

    private final TileEntityCalculatorController controller;

    public ControllerDynamicStorage(TileEntityCalculatorController controller) {
        this.controller = controller;
    }

    @Override
    public Map<ItemKey, Long> snapshot() {
        Map<ItemKey, Long> result = NetworkStorage.snapshotOf(controller == null ? null : controller.networkView());
        return new LinkedHashMap<ItemKey, Long>(result);
    }

    @Override
    public long count(ItemKey key) {
        return NetworkStorage.countOf(controller == null ? null : controller.networkView(), key);
    }

    @Override
    public boolean take(ItemKey key, long amount) {
        return NetworkStorage.takeFrom(controller == null ? null : controller.networkView(), key, amount);
    }

    @Override
    public boolean give(ItemKey key, long amount) {
        return NetworkStorage.giveTo(controller == null ? null : controller.networkView(), key, amount);
    }
}
