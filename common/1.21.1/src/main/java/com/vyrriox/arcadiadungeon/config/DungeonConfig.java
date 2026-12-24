package com.vyrriox.arcadiadungeon.config;

import java.util.ArrayList;
import java.util.List;

public class DungeonConfig {
    private static final String LEGACY_START_MESSAGE = "&6[Donjon] &e%player% &7lance &e%dungeon%&7! Rejoignez avec &f/arcadia_dungeon join %id%&7!";
    private static final String LEGACY_COMPLETION_MESSAGE = "&6[Donjon] &a%player% &7a vaincu &e%dungeon%&7!";
    private static final String LEGACY_FAIL_MESSAGE = "&6[Donjon] &c%player% &7a echoue dans &e%dungeon%&7!";
    private static final String LEGACY_AVAILABILITY_MESSAGE = "&6[Donjon] &e%dungeon% &7est de nouveau accessible! &fLancez avec &e/arcadia_dungeon start %id%";
    private static final String LEGACY_RECRUITMENT_MESSAGE = "&6[Donjon] &e%player% &7ouvre &e%dungeon%&7! &fRejoignez dans les %time%s &7avec &f/arcadia_dungeon join %id%";

    // The five announcements below are overrides: empty means "use the language files".
    public String id = "";
    public String name = "";
    public int cooldownSeconds = 3600;
    public boolean announceStart = true;
    public boolean announceCompletion = true;
    public String startMessage = "";
    public String completionMessage = "";
    public String failMessage = "";
    public boolean teleportBackOnComplete = true;
    public SpawnPointConfig spawnPoint = new SpawnPointConfig();
    public List<BossConfig> bosses = new ArrayList<>();
    public List<RewardConfig> completionRewards = new ArrayList<>();
    public DungeonSettings settings = new DungeonSettings();
    public boolean enabled = true;
    public int availableEverySeconds = 0;
    public boolean announceAvailability = true;
    public String availabilityMessage = "";
    public String requiredPermission = "";
    public int order = 0;
    public String requiredDungeon = "";
    public List<WaveConfig> waves = new ArrayList<>();

    // Recruitment / group system
    public int recruitmentDurationSeconds = 90;
    public String recruitmentMessage = "";

    // Dungeon area (cuboid) - containment + anti-parasites
    public AreaPos areaPos1 = null;
    public AreaPos areaPos2 = null;
    public List<ScriptedWallConfig> scriptedWalls = new ArrayList<>();

    public static class AreaPos {
        public String dimension = "minecraft:overworld";
        public int x = 0;
        public int y = 0;
        public int z = 0;

        public AreaPos() {}

        public AreaPos(String dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /**
     * Blanks a message still holding the French text every dungeon used to be saved with. Those
     * lines were never chosen by anyone, and left in place they would outrank the language files.
     * A message that was edited differs from these and stays.
     */
    public void clearLegacyDefaultMessages() {
        if (LEGACY_START_MESSAGE.equals(startMessage)) startMessage = "";
        if (LEGACY_COMPLETION_MESSAGE.equals(completionMessage)) completionMessage = "";
        if (LEGACY_FAIL_MESSAGE.equals(failMessage)) failMessage = "";
        if (LEGACY_AVAILABILITY_MESSAGE.equals(availabilityMessage)) availabilityMessage = "";
        if (LEGACY_RECRUITMENT_MESSAGE.equals(recruitmentMessage)) recruitmentMessage = "";
    }

    public boolean hasArea() {
        return areaPos1 != null && areaPos2 != null && areaPos1.dimension != null;
    }

    public static class ScriptedWallConfig {
        public String id = "";
        public List<AreaPos> blocks = new ArrayList<>();
        // TODO: condition system for activating/deactivating scripted walls.
        public String activationCondition = "";
        public String action = "TOGGLE";
    }

    public boolean isInArea(String dimension, double px, double py, double pz) {
        return isInsideArea(areaPos1, areaPos2, dimension, px, py, pz);
    }

    /** Like {@link #isInArea}, with this many blocks of tolerance on every side. */
    public boolean isNearArea(String dimension, double px, double py, double pz, int margin) {
        if (areaPos1 == null || areaPos2 == null || !areaPos1.dimension.equals(dimension)) return false;
        return px >= Math.min(areaPos1.x, areaPos2.x) - margin && px <= Math.max(areaPos1.x, areaPos2.x) + 1 + margin
                && py >= Math.min(areaPos1.y, areaPos2.y) - margin && py <= Math.max(areaPos1.y, areaPos2.y) + 1 + margin
                && pz >= Math.min(areaPos1.z, areaPos2.z) - margin && pz <= Math.max(areaPos1.z, areaPos2.z) + 1 + margin;
    }

    public static boolean isInsideArea(AreaPos areaPos1, AreaPos areaPos2, String dimension, double px, double py, double pz) {
        if (areaPos1 == null || areaPos2 == null) return false;
        if (!areaPos1.dimension.equals(dimension)) return false;

        int minX = Math.min(areaPos1.x, areaPos2.x);
        int maxX = Math.max(areaPos1.x, areaPos2.x);
        int minY = Math.min(areaPos1.y, areaPos2.y);
        int maxY = Math.max(areaPos1.y, areaPos2.y);
        int minZ = Math.min(areaPos1.z, areaPos2.z);
        int maxZ = Math.max(areaPos1.z, areaPos2.z);

        return px >= minX && px <= maxX + 1
                && py >= minY && py <= maxY + 1
                && pz >= minZ && pz <= maxZ + 1;
    }

    public static double clampInsideX(AreaPos areaPos1, AreaPos areaPos2, double x) {
        int minX = Math.min(areaPos1.x, areaPos2.x);
        int maxX = Math.max(areaPos1.x, areaPos2.x);
        return Math.max(minX + 0.5, Math.min(maxX + 0.5, x));
    }

    public static double clampInsideY(AreaPos areaPos1, AreaPos areaPos2, double y) {
        int minY = Math.min(areaPos1.y, areaPos2.y);
        int maxY = Math.max(areaPos1.y, areaPos2.y);
        return Math.max(minY, Math.min(maxY, y));
    }

    public static double clampInsideZ(AreaPos areaPos1, AreaPos areaPos2, double z) {
        int minZ = Math.min(areaPos1.z, areaPos2.z);
        int maxZ = Math.max(areaPos1.z, areaPos2.z);
        return Math.max(minZ + 0.5, Math.min(maxZ + 0.5, z));
    }

    public DungeonConfig() {}

    public DungeonConfig(String id, String name) {
        this.id = id;
        this.name = name;
    }
}
