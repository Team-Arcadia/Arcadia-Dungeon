package com.arcadia.dungeon.run;

import com.arcadia.dungeon.world.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Le niveau où construire les instances, et l'origine de l'emplacement 0. */
public interface RunSite {

    /** La dimension des donjons, absente du serveur de GameTest. */
    RunSite DUNGEON_DIMENSION = new RunSite() {
        @Override
        public ServerLevel level(MinecraftServer server) {
            return server.getLevel(DungeonDimension.KEY);
        }

        @Override
        public BlockPos base() {
            return new BlockPos(0, 64, 0);
        }
    };

    /** @return null si le niveau n'est pas chargé */
    ServerLevel level(MinecraftServer server);

    BlockPos base();

    static RunSite fixed(ServerLevel level, BlockPos base) {
        return new RunSite() {
            @Override
            public ServerLevel level(MinecraftServer server) {
                return level;
            }

            @Override
            public BlockPos base() {
                return base;
            }
        };
    }
}
