package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.ToolActions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Petites aides des outils et des fenêtres, côté client : marqueur sous un bloc, marqueur
 * sélectionné, envoi des actions au serveur (par {@link ToolActions}, qui fait ses propres contrôles).
 */
final class EditorClient {

    /** Marqueur choisi par un outil ou dans la fenêtre, {@code null} si aucun. */
    static String selected;

    private EditorClient() {}

    static BlockPoint local(BlockPos world) {
        EditorState s = EditorClientState.state();
        BlockPos o = s.origin();
        return new BlockPoint(world.getX() - o.getX(), world.getY() - o.getY(), world.getZ() - o.getZ());
    }

    static BlockPos world(BlockPoint local) {
        return EditorClientState.state().origin().offset(local.x(), local.y(), local.z());
    }

    static boolean inside(BlockPoint p) {
        EditorState s = EditorClientState.state();
        return p.x() >= 0 && p.y() >= 0 && p.z() >= 0 && p.x() < s.sizeX() && p.y() < s.sizeY() && p.z() < s.sizeZ();
    }

    /** Le plus petit marqueur qui contient ce bloc, {@code null} si aucun. */
    static Marker markerAt(BlockPos world) {
        if (!EditorClientState.active() || world == null) {
            return null;
        }
        BlockPoint p = local(world);
        Marker best = null;
        for (Marker m : EditorClientState.markers()) {
            if (m.contains(p.x(), p.y(), p.z()) && (best == null || m.volume() < best.volume())) {
                best = m;
            }
        }
        return best;
    }

    /** Marqueur du bloc visé, ou de celui devant sa face (un levier, une plaque). */
    static Marker markerAt(BlockPos hit, BlockPos adjacent) {
        Marker m = markerAt(hit);
        return m != null ? m : markerAt(adjacent);
    }

    static List<Marker> markers() {
        return EditorClientState.markers();
    }

    static boolean send(ResourceLocation tool, BlockPos pos, CompoundTag params) {
        return ToolActions.send(tool, pos, params);
    }

    /** Action de session (ouvrir, enregistrer, fermer, modifier) : visée au pied du joueur, toujours à portée. */
    static boolean session(Player player, String op, CompoundTag params) {
        CompoundTag tag = params == null ? new CompoundTag() : params.copy();
        tag.putString("op", op);
        return ToolActions.send(ArcadiaBuildIntegration.SESSION, player.blockPosition(), tag);
    }
}
