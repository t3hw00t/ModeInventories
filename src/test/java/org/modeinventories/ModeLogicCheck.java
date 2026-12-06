package org.modeinventories;

import java.util.List;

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
        final ModeData data = new ModeData();
        data.active = "CREATIVE";
        data.inventories.put("SURVIVAL", "abc");
        final ModeData copy = data.copy();
        copy.inventories.put("ADVENTURE", "x");
        check(data.inventories.size() == 1 && copy.inventories.size() == 2, "copy is deep");

        check(ModeLogic.resolve(true, false, "SURVIVAL").equals("SURVIVAL"), "game mode key");
        check(ModeLogic.resolve(false, false, "SURVIVAL").equals("DEFAULT"), "single default key");
        check(ModeLogic.resolve(true, true, "SPECTATOR").equals("ARCADE"), "arcade wins over game mode");
        check(ModeLogic.resolve(false, true, "ADVENTURE").equals("ARCADE"), "arcade wins without game modes");

        check(ModeLogic.globMatches("*_active_*", "aether_skies_active_1796589142635"), "match world glob");
        check(!ModeLogic.globMatches("*_active_*", "oneblock_world"), "island world is not a match");
        check(!ModeLogic.globMatches("*_active_*", "world"), "lobby is not a match");
        check(ModeLogic.globMatches("world", "World"), "exact glob is case-insensitive");
        check(!ModeLogic.globMatches("world", "world_nether"), "exact glob is exact");
        check(ModeLogic.globMatches("a*b*c", "aXXbYYc") && !ModeLogic.globMatches("a*b*c", "aXXcYYb"), "ordered wildcards");
        check(!ModeLogic.anyGlobMatches(List.of(), "world"), "empty glob list matches nothing");

        final List<String> commands = List.of("swp join", "skywarsplus games");
        check(ModeLogic.commandMatches(commands, "/swp join Solo"), "join with argument");
        check(ModeLogic.commandMatches(commands, "swp join"), "join without slash or argument");
        check(ModeLogic.commandMatches(commands, "/SWP   JOIN".replaceAll("\\s+", " ")), "case is ignored");
        check(ModeLogic.commandMatches(commands, "/skywarsplus:skywarsplus games"), "plugin prefix is ignored");
        check(!ModeLogic.commandMatches(commands, "/swp leave"), "leave is not an enter command");
        check(!ModeLogic.commandMatches(commands, "/swp joinx"), "prefix must end at a word");
        check(!ModeLogic.commandMatches(commands, "/swp"), "bare command is not an enter command");
        final float[] xp = ModeLogic.decodeExperience(ModeLogic.encodeExperience(12, 0.5f));
        check(xp != null && (int) xp[0] == 12 && xp[1] == 0.5f, "experience round trip");
        check(ModeLogic.decodeExperience(null) == null && ModeLogic.decodeExperience("x") == null, "bad experience is ignored");
        System.out.println("ModeLogicCheck ok");
    }
}
