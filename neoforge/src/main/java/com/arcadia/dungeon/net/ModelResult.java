package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : réponse à une publication ou à un retour au défaut. {@code problem} vide : accepté ; sinon la raison du
 * refus, en clair (au plus {@value #MAX_PROBLEM} caractères).
 *
 * @param current  empreinte de la version du modèle en place sur le serveur après la demande (0 : modèle par défaut)
 * @param conflict vrai si le refus vient d'une publication faite par un autre entre-temps
 */
public record ModelResult(String id, boolean reset, String problem, long current, boolean conflict)
        implements CustomPacketPayload {

    public static final int MAX_PROBLEM = 256;
    public static final Type<ModelResult> TYPE = new Type<>(ArcadiaDungeon.id("model_result"));
    public static final StreamCodec<FriendlyByteBuf, ModelResult> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, ModelLimits.MAX_NAME);
                buf.writeBoolean(value.reset);
                buf.writeUtf(value.problem, MAX_PROBLEM);
                buf.writeLong(value.current);
                buf.writeBoolean(value.conflict);
            },
            buf -> new ModelResult(buf.readUtf(ModelLimits.MAX_NAME), buf.readBoolean(), buf.readUtf(MAX_PROBLEM),
                    buf.readLong(), buf.readBoolean()));

    public ModelResult(String id, boolean reset, String problem) {
        this(id, reset, problem, 0, false);
    }

    public ModelResult {
        problem = problem == null ? "" : problem.length() > MAX_PROBLEM ? problem.substring(0, MAX_PROBLEM) : problem;
        id = id.length() > ModelLimits.MAX_NAME ? id.substring(0, ModelLimits.MAX_NAME) : id;
    }

    public boolean ok() {
        return problem.isEmpty();
    }

    @Override
    public Type<ModelResult> type() {
        return TYPE;
    }
}
