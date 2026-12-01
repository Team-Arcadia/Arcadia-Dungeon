package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.net.AdminReply;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.net.StatePart;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Ce que le client verrait : le dernier état complet reçu, avec la réponse courte ({@link AdminReply}) arrivée après
 * lui appliquée par-dessus, comme le fait {@code ClientState}.
 */
final class AdminReplies {

    private AdminReplies() {}

    static AdminState admin(List<CustomPacketPayload> sent) {
        AdminReply reply = null;
        for (int i = sent.size() - 1; i >= 0; i--) {
            CustomPacketPayload payload = sent.get(i);
            if (reply == null && payload instanceof AdminReply r && r.kind() == StatePart.ADMIN) {
                reply = r;
            }
            if (payload instanceof AdminState state) {
                return reply == null ? state : AdminReply.apply(state, reply);
            }
        }
        return reply == null ? null : AdminReply.apply(new AdminState(AdminState.NONE, "",
                new AdminState.Settings(0, false, 1, false, 0, 0), List.of(), List.of(), AdminState.PlayerView.EMPTY,
                AdminState.DialogueView.EMPTY, AdminState.CheatView.EMPTY), reply);
    }

    static ContentState content(List<CustomPacketPayload> sent) {
        AdminReply reply = null;
        for (int i = sent.size() - 1; i >= 0; i--) {
            CustomPacketPayload payload = sent.get(i);
            if (reply == null && payload instanceof AdminReply r && r.kind() == StatePart.CONTENT) {
                reply = r;
            }
            if (payload instanceof ContentState state) {
                return reply == null ? state : AdminReply.apply(state, reply);
            }
        }
        return reply == null ? null : AdminReply.apply(new ContentState(AdminState.NONE, "", List.of(), List.of(),
                List.of(), List.of(), 0), reply);
    }
}
