package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : résultat structuré d'une commande du mod, à côté du message de chat. {@code code} est la clé de traduction
 * du message (le client la traduit dans sa langue), {@code args} ses arguments en texte (un argument peut porter
 * une ligne JSON entière, comme l'état rendu par {@code debug state}). Borné : code d'au plus
 * {@value #MAX_CODE} caractères, {@value #MAX_ARGS} arguments d'au plus {@value #MAX_ARG} caractères.
 */
public record CommandResult(boolean ok, String code, List<String> args) implements CustomPacketPayload {
    public static final int MAX_CODE = 96;
    public static final int MAX_ARGS = 8;
    public static final int MAX_ARG = 1024;
    public static final Type<CommandResult> TYPE = new Type<>(ArcadiaDungeon.id("command_result"));
    public static final StreamCodec<FriendlyByteBuf, CommandResult> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeBoolean(value.ok);
                buf.writeUtf(value.code, MAX_CODE);
                buf.writeByte(value.args.size());
                for (String arg : value.args) {
                    buf.writeUtf(arg, MAX_ARG);
                }
            },
            buf -> {
                boolean ok = buf.readBoolean();
                String code = buf.readUtf(MAX_CODE);
                int count = buf.readByte();
                if (count < 0 || count > MAX_ARGS) {
                    throw new io.netty.handler.codec.DecoderException("command_result : " + count + " arguments");
                }
                List<String> args = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    args.add(buf.readUtf(MAX_ARG));
                }
                return new CommandResult(ok, code, args);
            });

    public CommandResult {
        code = clip(code == null ? "" : code, MAX_CODE);
        List<String> kept = new ArrayList<>(Math.min(MAX_ARGS, args.size()));
        for (int i = 0; i < args.size() && i < MAX_ARGS; i++) {
            kept.add(clip(String.valueOf(args.get(i)), MAX_ARG));
        }
        args = List.copyOf(kept);
    }

    private static String clip(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }

    @Override
    public Type<CommandResult> type() {
        return TYPE;
    }
}
