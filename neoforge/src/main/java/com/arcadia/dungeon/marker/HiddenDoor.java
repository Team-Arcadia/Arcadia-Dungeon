package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/**
 * Porte cachée : les blocs de la zone disparaissent couche par couche depuis le haut, puis
 * réapparaissent depuis le bas. Une couche ne se referme jamais sur un joueur : elle attend.
 */
public final class HiddenDoor extends Mechanism {

    /** Distance, en blocs, à laquelle les joueurs voient l'annonce d'ouverture. */
    static final double ANNOUNCE = 24;

    enum State { CLOSED, OPENING, OPEN, CLOSING }

    private final MovingBlocks blocks;
    private final int layerTicks;
    private final int closeAfter;
    private final SoundEvent sound;
    private State state = State.CLOSED;
    /** Couches retirées, comptées depuis le haut. */
    private int removed;
    private int timer;
    private int openTimer;

    HiddenDoor(InstanceMarkers.Placed placed) {
        super(placed);
        MarkerParams params = placed.marker().params();
        this.blocks = new MovingBlocks(minX, minY, minZ, maxX, maxY, maxZ);
        this.layerTicks = Math.max(1, params.ticks("layer_seconds"));
        this.closeAfter = params.ticks("close_after_seconds");
        this.sound = sound(params.text("sound"), placed.id());
    }

    public boolean isOpen() {
        return state == State.OPEN;
    }

    public boolean isClosed() {
        return state == State.CLOSED;
    }

    @Override
    void start(MarkerContext context) {
        blocks.capture(context.level());
    }

    @Override
    void trigger(MarkerContext context) {
        open(context);
    }

    void open(MarkerContext context) {
        if (state == State.CLOSED || state == State.CLOSING) {
            if (state == State.CLOSED) {
                announce(context);
            }
            state = State.OPENING;
            timer = 0;
        }
    }

    void close() {
        if (state == State.OPEN || state == State.OPENING) {
            state = State.CLOSING;
            timer = 0;
        }
    }

    @Override
    void tick(MarkerContext context) {
        switch (state) {
            case OPENING -> {
                if (--timer > 0) {
                    return;
                }
                timer = layerTicks;
                blocks.remove(context.level(), blocks.layers() - 1 - removed);
                removed++;
                playLayer(context, 0.7f + 0.05f * removed);
                if (removed >= blocks.layers()) {
                    state = State.OPEN;
                    openTimer = closeAfter;
                }
            }
            case OPEN -> {
                if (openTimer > 0 && --openTimer == 0) {
                    close();
                }
            }
            case CLOSING -> {
                if (--timer > 0) {
                    return;
                }
                int layer = blocks.layers() - removed;
                if (anyPlayerTouches(context, blocks.layerBox(layer))) {
                    timer = layerTicks;
                    return;
                }
                timer = layerTicks;
                blocks.restore(context.level(), layer);
                removed--;
                playLayer(context, 0.9f - 0.05f * removed);
                if (removed <= 0) {
                    state = State.CLOSED;
                }
            }
            default -> { }
        }
    }

    private void playLayer(MarkerContext context, float pitch) {
        context.level().playSound(null, centerX(), centerY(), centerZ(), sound, SoundSource.BLOCKS, 0.7f,
                Math.max(0.5f, Math.min(2f, pitch)));
    }

    private void announce(MarkerContext context) {
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && player.distanceToSqr(centerX(), centerY(), centerZ()) < ANNOUNCE * ANNOUNCE) {
                player.displayClientMessage(Component.translatable("arcadia_dungeon.marker.door_opens"), true);
            }
        }
    }

    private static SoundEvent sound(String id, String marker) {
        if (id == null) {
            return ModSounds.SECRET_DOOR.get();
        }
        ResourceLocation location = ResourceLocation.tryParse(id);
        SoundEvent event = location == null ? null : BuiltInRegistries.SOUND_EVENT.get(location);
        if (event == null) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : son inconnu {}, son par défaut", marker, id);
            return ModSounds.SECRET_DOOR.get();
        }
        return event;
    }
}
