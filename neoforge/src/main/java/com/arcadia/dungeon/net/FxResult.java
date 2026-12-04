package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : réponse à la publication ou au retrait d'un effet. {@code problem} vide : accepté ; sinon le refus codé
 * ({@code code|args}, au plus {@value ModelResult#MAX_PROBLEM} caractères), traduit chez le client.
 */
public record FxResult(String id, boolean reset, String problem) implements CustomPacketPayload {

    public static final Type<FxResult> TYPE = new Type<>(ArcadiaDungeon.id("fx_result"));
    public static final StreamCodec<FriendlyByteBuf, FxResult> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, FxEffectLimits.MAX_ENTRY);
                buf.writeBoolean(value.reset);
                buf.writeUtf(value.problem, ModelResult.MAX_PROBLEM);
            },
            buf -> new FxResult(buf.readUtf(FxEffectLimits.MAX_ENTRY), buf.readBoolean(),
                    buf.readUtf(ModelResult.MAX_PROBLEM)));

    public FxResult {
        id = id == null ? "" : id.length() > FxEffectLimits.MAX_ENTRY ? id.substring(0, FxEffectLimits.MAX_ENTRY) : id;
        problem = problem == null ? "" : problem.length() > ModelResult.MAX_PROBLEM
                ? problem.substring(0, ModelResult.MAX_PROBLEM) : problem;
    }

    public boolean ok() {
        return problem.isEmpty();
    }

    @Override
    public Type<FxResult> type() {
        return TYPE;
    }
}
