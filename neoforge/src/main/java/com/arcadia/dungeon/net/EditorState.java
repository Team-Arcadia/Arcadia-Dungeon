package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : état de la session d'édition de salle d'un opérateur (éditeur de donjon). Le client ne
 * fait que l'afficher : chaque modification repasse par le serveur, qui renvoie cet état.
 *
 * @param active  faux : aucune session (les autres champs sont vides)
 * @param dirty   vrai : la pièce a des modifications non enregistrées (marqueurs ou blocs)
 * @param origin  coin minimal de la pièce posée dans l'atelier
 * @param sizeX   taille de la pièce, en blocs
 * @param exits   sorties : face ({@code Side} ordinal) puis cellule, quatre entiers par sortie
 * @param markers marqueurs de la pièce au format du manifeste (tableau JSON), en blocs locaux
 * @param problems raisons pour lesquelles la pièce ne s'enregistrerait pas, vide si elle est valide
 * @param answer  clé de traduction de la dernière réponse, vide si aucune
 * @param detail  texte brut qui l'accompagne (raison d'un refus), vide si aucun
 * @param catalog pièces modifiables, {@code kit|pièce|kind}, envoyé seulement sur demande
 */
public record EditorState(boolean active, boolean dirty, String kit, String piece, String kind, int version, BlockPos origin,
                          int sizeX, int sizeY, int sizeZ, List<Integer> exits, String markers,
                          List<String> problems, String answer, String detail, List<String> catalog)
        implements CustomPacketPayload {

    public static final int MAX_MARKERS_TEXT = 65_536;
    public static final int MAX_LINE = 512;
    public static final int MAX_PROBLEMS = 32;
    public static final int MAX_EXITS = 64;
    public static final int MAX_CATALOG = 512;

    public static final Type<EditorState> TYPE = new Type<>(ArcadiaDungeon.id("editor_state"));
    public static final StreamCodec<FriendlyByteBuf, EditorState> CODEC =
            StreamCodec.of(EditorState::write, EditorState::read);

    public EditorState {
        exits = List.copyOf(exits);
        problems = List.copyOf(problems.size() > MAX_PROBLEMS ? problems.subList(0, MAX_PROBLEMS) : problems);
        catalog = List.copyOf(catalog.size() > MAX_CATALOG ? catalog.subList(0, MAX_CATALOG) : catalog);
    }

    public static EditorState inactive(String answer, String detail, List<String> catalog) {
        return new EditorState(false, false, "", "", "", 0, BlockPos.ZERO, 0, 0, 0, List.of(), "[]", List.of(),
                answer, detail, catalog);
    }

    @Override
    public Type<EditorState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, EditorState s) {
        buf.writeBoolean(s.active);
        buf.writeBoolean(s.dirty);
        Wire.text(buf, s.kit);
        Wire.text(buf, s.piece);
        Wire.text(buf, s.kind);
        buf.writeVarInt(s.version);
        buf.writeBlockPos(s.origin);
        buf.writeVarInt(s.sizeX);
        buf.writeVarInt(s.sizeY);
        buf.writeVarInt(s.sizeZ);
        if (s.exits.size() > MAX_EXITS * 4) {
            throw new IllegalArgumentException("trop de sorties");
        }
        buf.writeVarInt(s.exits.size());
        s.exits.forEach(buf::writeVarInt);
        buf.writeUtf(s.markers, MAX_MARKERS_TEXT);
        lines(buf, s.problems);
        Wire.text(buf, s.answer);
        buf.writeUtf(clip(s.detail), MAX_LINE);
        lines(buf, s.catalog);
    }

    private static EditorState read(FriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        boolean dirty = buf.readBoolean();
        String kit = Wire.text(buf);
        String piece = Wire.text(buf);
        String kind = Wire.text(buf);
        int version = buf.readVarInt();
        BlockPos origin = buf.readBlockPos();
        int sx = buf.readVarInt();
        int sy = buf.readVarInt();
        int sz = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_EXITS * 4) {
            throw new DecoderException("Trop de sorties : " + count);
        }
        List<Integer> exits = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            exits.add(buf.readVarInt());
        }
        String markers = buf.readUtf(MAX_MARKERS_TEXT);
        List<String> problems = lines(buf, MAX_PROBLEMS);
        String answer = Wire.text(buf);
        String detail = buf.readUtf(MAX_LINE);
        List<String> catalog = lines(buf, MAX_CATALOG);
        return new EditorState(active, dirty, kit, piece, kind, version, origin, sx, sy, sz, exits, markers, problems,
                answer, detail, catalog);
    }

    private static void lines(FriendlyByteBuf buf, List<String> lines) {
        buf.writeVarInt(lines.size());
        lines.forEach(line -> buf.writeUtf(clip(line), MAX_LINE));
    }

    private static List<String> lines(FriendlyByteBuf buf, int max) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) {
            throw new DecoderException("Liste trop longue : " + size);
        }
        List<String> lines = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            lines.add(buf.readUtf(MAX_LINE));
        }
        return lines;
    }

    private static String clip(String text) {
        return text.length() > MAX_LINE ? text.substring(0, MAX_LINE - 1) + "…" : text;
    }
}
