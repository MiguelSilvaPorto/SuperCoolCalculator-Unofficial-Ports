package io.github.miguelsilvaporto.sccport.controller;

import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * {@link Autocrafting} that asks {@link ControllerHooks} for the joined autocrafting adapter
 * each call and falls back to "no planner" until it is connected.
 */
public final class ControllerCraftingAdapter implements Autocrafting {

    private final TileEntityCalculatorController controller;

    public ControllerCraftingAdapter(TileEntityCalculatorController controller) {
        this.controller = controller;
    }

    private Autocrafting delegate() {
        if (controller == null) {
            return ControllerHooks.NO_AUTOCRAFTING;
        }
        NetworkView view = controller.networkView();
        if (view == null) {
            return ControllerHooks.NO_AUTOCRAFTING;
        }
        return ControllerHooks.autocrafting(controller.getWorldObj(), view, controller);
    }

    @Override
    public boolean hasPlanner() {
        Autocrafting delegate = delegate();
        return delegate != null && delegate.hasPlanner();
    }

    @Override
    public CraftProbe plan(ItemKey item, long amount, Map<ItemKey, Long> stock) {
        Autocrafting delegate = delegate();
        return delegate == null ? CraftProbe.cannot("no autocrafting") : delegate.plan(item, amount, stock);
    }

    @Override
    public boolean order(ItemKey item, long amount) {
        Autocrafting delegate = delegate();
        return delegate != null && delegate.order(item, amount);
    }

    @Override
    public OrderState state(ItemKey item) {
        Autocrafting delegate = delegate();
        return delegate == null ? OrderState.NONE : delegate.state(item);
    }
}
