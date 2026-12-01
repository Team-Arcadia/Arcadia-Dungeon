package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.net.Wire;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * C → S : action du Créateur (opérateurs seuls, revérifié par le serveur).
 *
 * @param door    porte choisie dans l'assemblage manuel (index des portes ouvertes du plan), -1 sinon
 * @param nearby  partie test : emmener aussi les joueurs proches
 */
public record CreatorAction(int op, CreatorSpec spec, String name, String template, int door, boolean nearby)
        implements CustomPacketPayload {

    /** Demande l'état (kits, donjons créés) et le plan des réglages. */
    public static final int OPEN = 0;
    /** Plan des réglages, et candidats de la porte choisie. */
    public static final int PREVIEW = 1;
    /** Partie test sur ces réglages. */
    public static final int TEST = 2;
    /** Fin de la partie test : retour à la position d'édition. */
    public static final int BACK = 3;
    /** Enregistre le donjon créé sous ce nom. */
    public static final int SAVE = 4;
    /** Retire le donjon créé de ce nom. */
    public static final int DELETE = 5;
    /** Recharge les réglages du donjon créé de ce nom. */
    public static final int LOAD = 6;
    static final int OPS = 7;

    public static final Type<CreatorAction> TYPE = new Type<>(ArcadiaDungeon.id("creator_action"));
    public static final StreamCodec<FriendlyByteBuf, CreatorAction> CODEC =
            StreamCodec.of((buf, a) -> a.write(buf), CreatorAction::read);

    public CreatorAction {
        name = name == null ? "" : name;
        template = template == null ? "" : template;
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeByte(op);
        writeSpec(buf, spec);
        buf.writeUtf(name, CreatedDungeon.MAX_NAME * 4);
        Wire.text(buf, template);
        buf.writeVarInt(door);
        buf.writeBoolean(nearby);
    }

    private static CreatorAction read(FriendlyByteBuf buf) {
        int op = buf.readByte();
        if (op < 0 || op >= OPS) {
            throw new DecoderException("Action inconnue : " + op);
        }
        return new CreatorAction(op, readSpec(buf), buf.readUtf(CreatedDungeon.MAX_NAME * 4), Wire.text(buf),
                buf.readVarInt(), buf.readBoolean());
    }

    static void writeSpec(FriendlyByteBuf buf, CreatorSpec spec) {
        Wire.text(buf, spec.kit());
        buf.writeByte(spec.mode().ordinal());
        buf.writeLong(spec.seed());
        buf.writeVarInt(spec.minPieces());
        buf.writeVarInt(spec.maxPieces());
        buf.writeVarInt(spec.bossDepth());
        buf.writeUtf(spec.startPiece(), CreatorSpec.MAX_ID);
        buf.writeUtf(spec.bossPiece(), CreatorSpec.MAX_ID);
        if (spec.steps().size() > CreatorSpec.MAX_STEPS) {
            throw new IllegalArgumentException("Trop de pièces posées : " + spec.steps().size());
        }
        buf.writeVarInt(spec.steps().size());
        for (CreatorSpec.Step step : spec.steps()) {
            buf.writeVarInt(step.parent());
            buf.writeVarInt(step.exit());
            buf.writeUtf(step.piece(), CreatorSpec.MAX_ID);
            buf.writeByte(step.rotation());
            buf.writeVarInt(step.entry());
        }
    }

    static CreatorSpec readSpec(FriendlyByteBuf buf) {
        String kit = Wire.text(buf);
        CreatorSpec.Mode mode = CreatorSpec.Mode.of(buf.readByte());
        long seed = buf.readLong();
        int min = buf.readVarInt();
        int max = buf.readVarInt();
        int depth = buf.readVarInt();
        String start = buf.readUtf(CreatorSpec.MAX_ID);
        String boss = buf.readUtf(CreatorSpec.MAX_ID);
        int count = buf.readVarInt();
        if (count < 0 || count > CreatorSpec.MAX_STEPS) {
            throw new DecoderException("Trop de pièces posées : " + count);
        }
        List<CreatorSpec.Step> steps = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            steps.add(new CreatorSpec.Step(buf.readVarInt(), buf.readVarInt(), buf.readUtf(CreatorSpec.MAX_ID),
                    buf.readByte(), buf.readVarInt()));
        }
        return new CreatorSpec(kit, mode, seed, min, max, depth, start, boss, steps);
    }

    @Override
    public Type<CreatorAction> type() {
        return TYPE;
    }
}
