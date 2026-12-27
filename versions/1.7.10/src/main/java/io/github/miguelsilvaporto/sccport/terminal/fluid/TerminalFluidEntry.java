package io.github.miguelsilvaporto.sccport.terminal.fluid;

/** One fluid line in the terminal view: key, amount, localized name and mod namespace. */
public final class TerminalFluidEntry {

    private final TerminalFluidKey key;
    private final long amount;
    private final String name;
    private final String modId;

    public TerminalFluidEntry(TerminalFluidKey key, long amount, String name, String modId) {
        if (key == null) {
            throw new IllegalArgumentException("key");
        }
        this.key = key;
        this.amount = amount;
        this.name = name == null ? key.getName() : name;
        this.modId = modId == null ? "" : modId;
    }

    public TerminalFluidKey getKey() {
        return key;
    }

    public long getAmount() {
        return amount;
    }

    public String getName() {
        return name;
    }

    public String getModId() {
        return modId;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof TerminalFluidEntry)) {
            return false;
        }
        TerminalFluidEntry other = (TerminalFluidEntry) obj;
        return amount == other.amount && key.equals(other.key) && name.equals(other.name) && modId.equals(other.modId);
    }

    @Override
    public int hashCode() {
        int result = key.hashCode();
        result = 31 * result + Long.valueOf(amount)
            .hashCode();
        result = 31 * result + name.hashCode();
        result = 31 * result + modId.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return amount + " mB " + name + " (" + modId + ")";
    }
}
