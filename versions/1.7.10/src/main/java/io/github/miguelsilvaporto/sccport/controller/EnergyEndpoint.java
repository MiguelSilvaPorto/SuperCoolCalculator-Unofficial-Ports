package io.github.miguelsilvaporto.sccport.controller;

/**
 * A block or cable part that can hold or receive energy. Machines have their own internal
 * buffer for their work; they are consumers, not batteries.
 */
public interface EnergyEndpoint {

    enum Kind {
        BATTERY,
        MACHINE
    }

    String id();

    Kind kind();

    long stored();

    long capacity();

    /** Inserts up to {@code amount}; returns how much was accepted. Must obey {@code simulate}. */
    long insert(long amount, boolean simulate);

    /** Extracts up to {@code amount}; returns how much was taken. Must obey {@code simulate}. */
    long extract(long amount, boolean simulate);
}
