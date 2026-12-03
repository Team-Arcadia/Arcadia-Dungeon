package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : réponse courte d'un écran d'administration (refus, échec, simulation) sans renvoyer l'état complet : le
 * client garde ses listes et ne remplace que la réponse, le message et, pour le Butin, la simulation.
 *
 * @param kind       écran ({@link StatePart#ADMIN}, {@link StatePart#CONTENT}, {@link StatePart#LOOT})
 * @param simulation résultat d'une simulation de butin, ou {@code null}
 */
public record AdminReply(int kind, int answer, String message, LootAdminState.Simulation simulation)
        implements CustomPacketPayload {

    public static final Type<AdminReply> TYPE = new Type<>(ArcadiaDungeon.id("admin_reply"));
    public static final StreamCodec<FriendlyByteBuf, AdminReply> CODEC = StreamCodec.of(AdminReply::write,
            AdminReply::read);

    public AdminReply {
        message = message == null ? "" : message.length() >= AdminState.MAX_MESSAGE
                ? message.substring(0, AdminState.MAX_MESSAGE - 2) + "…" : message;
    }

    public static AdminReply of(int kind, int answer, String message) {
        return new AdminReply(kind, answer, message, null);
    }

    @Override
    public Type<AdminReply> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, AdminReply reply) {
        buf.writeByte(reply.kind);
        buf.writeVarInt(reply.answer);
        buf.writeUtf(reply.message, AdminState.MAX_MESSAGE);
        buf.writeBoolean(reply.simulation != null);
        if (reply.simulation != null) {
            LootAdminState.writeSimulation(buf, reply.simulation);
        }
    }

    private static AdminReply read(FriendlyByteBuf buf) {
        int kind = buf.readUnsignedByte();
        int answer = buf.readVarInt();
        if (kind > StatePart.LOOT || answer < 0 || answer > AdminState.APPLIED) {
            throw new DecoderException("Réponse hors bornes");
        }
        String message = buf.readUtf(AdminState.MAX_MESSAGE);
        LootAdminState.Simulation simulation = buf.readBoolean() ? LootAdminState.readSimulation(buf) : null;
        return new AdminReply(kind, answer, message, simulation);
    }

    /** Applique la réponse au dernier état reçu (côté client). */
    public static AdminState apply(AdminState state, AdminReply reply) {
        return new AdminState(reply.answer, reply.message, state.settings(), state.quests(), state.players(),
                state.player(), state.dialogue(), state.cheat());
    }

    public static ContentState apply(ContentState state, AdminReply reply) {
        return new ContentState(reply.answer, reply.message, state.enemies(), state.dungeons(), state.kits(),
                state.bosses(), state.tests(), state.npcs());
    }

    public static LootAdminState apply(LootAdminState state, AdminReply reply) {
        return new LootAdminState(reply.answer, reply.message, state.tables(), state.gear(), state.dungeons(),
                reply.simulation != null ? reply.simulation : state.simulation());
    }
}
