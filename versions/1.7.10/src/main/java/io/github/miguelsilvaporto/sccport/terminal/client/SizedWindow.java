package io.github.miguelsilvaporto.sccport.terminal.client;

/** A window with the resize corner of the original that is not one of the {@link SccContainerScreen}s. */
public interface SizedWindow extends ScaledWindow {

    /** Left, top, width and height of the window on the screen. */
    int[] windowBounds();

    SizeGrip sizeGrip();

    /** Under this name the chosen size is remembered. */
    default String windowKey() {
        return getClass().getSimpleName();
    }

    /** The size the player chose by dragging the corner, 0 when never. */
    default int chosenGuiScale() {
        return TerminalClientConfig.get()
            .getWindowGuiScale(windowKey());
    }

    @Override
    default int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), 0, 0);
    }
}
