package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : état de la partie vu par un joueur, pour le HUD de combat.
 *
 * @param elapsedTicks   durée de la phase active
 * @param remainingTicks temps restant avant la durée maximale
 * @param cooldowns      recharge restante par emplacement, en ticks
 * @param cooldownMax    recharge complète par emplacement, en ticks
 * @param respawnTicks   délai avant réapparition si le joueur est à terre, 0 sinon
 * @param bossProgress   vie du boss entre 0 et 1, négatif si pas de boss
 * @param familiar       familier du Chasseur ({@link Familiar#NONE} sans familier)
 * @param act            acte de la pièce où se tient le joueur, vide pour un kit sans acte ou hors de toute pièce
 */
public record RunHud(int lives, int maxLives, int elapsedTicks, int remainingTicks, int roomsCleared,
                     int roomsTotal, float energy, float maxEnergy, List<String> skillKeys, List<Integer> cooldowns,
                     List<Integer> cooldownMax, int respawnTicks, List<Mate> party, String bossNameKey,
                     float bossProgress, boolean bossPhaseTwo, Familiar familiar, String act)
        implements CustomPacketPayload {

    public static final Type<RunHud> TYPE = new Type<>(ArcadiaDungeon.id("run_hud"));
    public static final StreamCodec<FriendlyByteBuf, RunHud> CODEC = StreamCodec.of(RunHud::write, RunHud::read);
    /** Longueur maximale du nom d'un acte sur le fil (celle de {@link ActZones}). */
    public static final int MAX_ACT = 32;

    public RunHud {
        skillKeys = List.copyOf(skillKeys);
        cooldowns = List.copyOf(cooldowns);
        cooldownMax = List.copyOf(cooldownMax);
        party = List.copyOf(party);
        familiar = familiar == null ? Familiar.NONE : familiar;
        act = act == null ? "" : act;
    }

    public record Mate(String name, float health, float maxHealth, boolean downed) {}

    /** Familier : vie (0 s'il est tombé), délai de retour restant et total en ticks, rappelé ou non. */
    public record Familiar(float health, float maxHealth, int respawnTicks, int respawnTotal, boolean recalled) {
        public static final Familiar NONE = new Familiar(0, 0, 0, 0, false);

        public boolean present() {
            return maxHealth > 0;
        }
    }

    public RunHud(int lives, int maxLives, int elapsedTicks, int remainingTicks, int roomsCleared, int roomsTotal,
                  float energy, float maxEnergy, List<String> skillKeys, List<Integer> cooldowns,
                  List<Integer> cooldownMax, int respawnTicks, List<Mate> party, String bossNameKey,
                  float bossProgress, boolean bossPhaseTwo) {
        this(lives, maxLives, elapsedTicks, remainingTicks, roomsCleared, roomsTotal, energy, maxEnergy, skillKeys,
                cooldowns, cooldownMax, respawnTicks, party, bossNameKey, bossProgress, bossPhaseTwo, Familiar.NONE,
                "");
    }

    public RunHud(int lives, int maxLives, int elapsedTicks, int remainingTicks, int roomsCleared, int roomsTotal,
                  float energy, float maxEnergy, List<String> skillKeys, List<Integer> cooldowns,
                  List<Integer> cooldownMax, int respawnTicks, List<Mate> party, String bossNameKey,
                  float bossProgress, boolean bossPhaseTwo, Familiar familiar) {
        this(lives, maxLives, elapsedTicks, remainingTicks, roomsCleared, roomsTotal, energy, maxEnergy, skillKeys,
                cooldowns, cooldownMax, respawnTicks, party, bossNameKey, bossProgress, bossPhaseTwo, familiar, "");
    }

    public boolean hasBoss() {
        return bossProgress >= 0;
    }

    @Override
    public Type<RunHud> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, RunHud hud) {
        buf.writeVarInt(hud.lives);
        buf.writeVarInt(hud.maxLives);
        buf.writeVarInt(hud.elapsedTicks);
        buf.writeVarInt(hud.remainingTicks);
        buf.writeVarInt(hud.roomsCleared);
        buf.writeVarInt(hud.roomsTotal);
        buf.writeFloat(hud.energy);
        buf.writeFloat(hud.maxEnergy);
        Wire.list(buf, hud.skillKeys, Wire::text);
        Wire.list(buf, hud.cooldowns, FriendlyByteBuf::writeVarInt);
        Wire.list(buf, hud.cooldownMax, FriendlyByteBuf::writeVarInt);
        buf.writeVarInt(hud.respawnTicks);
        Wire.list(buf, hud.party, (b, mate) -> {
            Wire.text(b, mate.name);
            b.writeFloat(mate.health);
            b.writeFloat(mate.maxHealth);
            b.writeBoolean(mate.downed);
        });
        Wire.text(buf, hud.bossNameKey);
        buf.writeFloat(hud.bossProgress);
        buf.writeBoolean(hud.bossPhaseTwo);
        buf.writeFloat(hud.familiar.health);
        buf.writeFloat(hud.familiar.maxHealth);
        buf.writeVarInt(hud.familiar.respawnTicks);
        buf.writeVarInt(hud.familiar.respawnTotal);
        buf.writeBoolean(hud.familiar.recalled);
        buf.writeUtf(hud.act, MAX_ACT);
    }

    private static RunHud read(FriendlyByteBuf buf) {
        return new RunHud(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readFloat(), buf.readFloat(), Wire.list(buf, Wire::text),
                Wire.list(buf, FriendlyByteBuf::readVarInt), Wire.list(buf, FriendlyByteBuf::readVarInt),
                buf.readVarInt(),
                Wire.list(buf, b -> new Mate(Wire.text(b), b.readFloat(), b.readFloat(), b.readBoolean())),
                Wire.text(buf), buf.readFloat(), buf.readBoolean(),
                new Familiar(buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()),
                buf.readUtf(MAX_ACT));
    }
}
