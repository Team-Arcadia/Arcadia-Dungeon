package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.dialogue.DialogueVoice;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : un nœud de dialogue à jouer (répliques, puis choix), la fin du dialogue, ou une scène sans choix (intro de
 * boss, jouée au rythme de {@link #SCENE_LINE_TICKS} par réplique). Textes en clés de traduction, avec un repli.
 *
 * @param session numéro du nœud envoyé ; une réponse qui ne le porte pas est refusée
 * @param voice   voix du personnage (syllabes jouées par le client pendant l'écriture)
 * @param more    sans choix : vrai si un nœud suit (le client demande la suite), faux si c'est la fin
 * @param direct  préférence « aller droit au but » du joueur
 */
public record DialogueState(int session, int mode, String speaker, String name, DialogueVoice voice,
                            List<Line> lines, List<Choice> choices, boolean more, boolean direct) implements CustomPacketPayload {

    public static final int CLOSE = 0;
    public static final int TALK = 1;
    public static final int SCENE = 2;
    /** Durée d'une réplique d'une scène (le serveur prolonge d'autant la grâce du boss). */
    public static final int SCENE_LINE_TICKS = 50;

    /** Réplique : expression (numéro), clé, repli. */
    public record Line(int expression, String text, String fallback) {}

    public record Choice(String text, String fallback) {}

    public static final Type<DialogueState> TYPE = new Type<>(ArcadiaDungeon.id("dialogue_state"));
    public static final StreamCodec<FriendlyByteBuf, DialogueState> CODEC = StreamCodec.of(DialogueState::write,
            DialogueState::read);

    public static DialogueState close(int session) {
        return new DialogueState(session, CLOSE, "", "", DialogueVoice.NONE, List.of(), List.of(), false, false);
    }

    public DialogueState {
        if (mode < CLOSE || mode > SCENE) {
            throw new IllegalArgumentException("mode inconnu : " + mode);
        }
        voice = voice == null ? DialogueVoice.NONE : voice;
        lines = List.copyOf(lines);
        choices = List.copyOf(choices);
    }

    private static void write(FriendlyByteBuf buf, DialogueState state) {
        buf.writeVarInt(state.session);
        buf.writeByte(state.mode);
        Wire.text(buf, state.speaker);
        Wire.text(buf, state.name);
        buf.writeUtf(state.voice.sound(), DialogueVoice.MAX_SOUND);
        buf.writeFloat(state.voice.pitch());
        bounded(state.lines.size(), DialogueTree.MAX_SCENE_LINES);
        buf.writeVarInt(state.lines.size());
        for (Line line : state.lines) {
            buf.writeByte(line.expression);
            Wire.text(buf, line.text);
            buf.writeUtf(line.fallback, DialogueTree.MAX_FALLBACK);
        }
        bounded(state.choices.size(), DialogueTree.MAX_CHOICES);
        buf.writeVarInt(state.choices.size());
        for (Choice choice : state.choices) {
            Wire.text(buf, choice.text);
            buf.writeUtf(choice.fallback, DialogueTree.MAX_FALLBACK);
        }
        buf.writeBoolean(state.more);
        buf.writeBoolean(state.direct);
    }

    private static DialogueState read(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        int mode = buf.readUnsignedByte();
        if (mode > SCENE) {
            throw new DecoderException("Mode de dialogue inconnu : " + mode);
        }
        String speaker = Wire.text(buf);
        String name = Wire.text(buf);
        DialogueVoice voice;
        try {
            voice = new DialogueVoice(buf.readUtf(DialogueVoice.MAX_SOUND), buf.readFloat());
        } catch (IllegalArgumentException e) {
            throw new DecoderException("Voix de dialogue invalide : " + e.getMessage());
        }
        int count = buf.readVarInt();
        if (count < 0 || count > DialogueTree.MAX_SCENE_LINES) {
            throw new DecoderException("Trop de répliques : " + count);
        }
        Line[] lines = new Line[count];
        for (int i = 0; i < count; i++) {
            lines[i] = new Line(buf.readUnsignedByte(), Wire.text(buf), buf.readUtf(DialogueTree.MAX_FALLBACK));
        }
        int choiceCount = buf.readVarInt();
        if (choiceCount < 0 || choiceCount > DialogueTree.MAX_CHOICES) {
            throw new DecoderException("Trop de choix : " + choiceCount);
        }
        Choice[] choices = new Choice[choiceCount];
        for (int i = 0; i < choiceCount; i++) {
            choices[i] = new Choice(Wire.text(buf), buf.readUtf(DialogueTree.MAX_FALLBACK));
        }
        return new DialogueState(session, mode, speaker, name, voice, List.of(lines), List.of(choices), buf.readBoolean(),
                buf.readBoolean());
    }

    private static void bounded(int size, int max) {
        if (size > max) {
            throw new IllegalArgumentException("Liste trop longue : " + size);
        }
    }

    @Override
    public Type<DialogueState> type() {
        return TYPE;
    }
}
