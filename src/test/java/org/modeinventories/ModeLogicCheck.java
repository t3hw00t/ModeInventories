package org.modeinventories;

/** Dependency-free self-check of the pure logic; run by the build script, never shipped in the jar. */
public final class ModeLogicCheck {

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError(what);
        }
    }

    public static void main(String[] args) {
        check(ModeLogic.decide(null, "SURVIVAL") == ModeLogic.Action.ADOPT, "missing tag is adopted");
        check(ModeLogic.decide("SURVIVAL", "SURVIVAL") == ModeLogic.Action.NONE, "matching tag does nothing");
        check(ModeLogic.decide("SURVIVAL", "CREATIVE") == ModeLogic.Action.SWAP, "differing tag swaps");
        final byte[] bytes = {0, 1, 2, (byte) 255, 42};
        check(java.util.Arrays.equals(bytes, ModeLogic.decode(ModeLogic.encode(bytes))), "base64 round trip");
        final ModeInventories data = new ModeInventories();
        data.active = "CREATIVE";
        data.inventories.put("SURVIVAL", "abc");
        final ModeInventories copy = data.copy();
        copy.inventories.put("ADVENTURE", "x");
        check(data.inventories.size() == 1 && copy.inventories.size() == 2, "copy is deep");
        System.out.println("ModeLogicCheck ok");
    }
}
