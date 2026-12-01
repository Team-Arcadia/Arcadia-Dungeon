package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : codex des fragments de récit du joueur. Envoyé à la connexion, au rechargement des données et à chaque
 * lecture. Seuls les fragments découverts y ont leur titre et leur texte ; des autres, seul le compte par donjon passe.
 *
 * @param dungeons donjons qui ont des fragments, avec leur nombre
 * @param entries  fragments découverts par ce joueur
 * @param open     fragment à ouvrir à l'écran tout de suite (lecture d'une stèle), vide sinon
 * @param xp       expérience gagnée par cette lecture (première découverte), 0 sinon
 */
public record FragmentState(List<Dungeon> dungeons, List<Entry> entries, String open, int xp)
        implements CustomPacketPayload {

    public static final int MAX_DUNGEONS = 64;
    public static final int MAX_ENTRIES = 512;
    private static final int MAX_ID = 128;

    public record Dungeon(String id, int total) {}

    public record Entry(String id, String dungeon, int order, String title, String text) {}

    public static final Type<FragmentState> TYPE = new Type<>(ArcadiaDungeon.id("fragments"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FragmentState> CODEC =
            StreamCodec.of(FragmentState::write, FragmentState::read);

    @Override
    public Type<FragmentState> type() {
        return TYPE;
    }

    /** Fragment découvert de cet id, {@code null} sinon. */
    public Entry entry(String id) {
        for (Entry entry : entries) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    /** Fragments découverts de ce donjon. */
    public int found(String dungeon) {
        int n = 0;
        for (Entry entry : entries) {
            if (entry.dungeon().equals(dungeon)) {
                n++;
            }
        }
        return n;
    }

    /** Nombre de fragments de ce donjon, 0 s'il n'en a pas. */
    public int total(String dungeon) {
        for (Dungeon d : dungeons) {
            if (d.id().equals(dungeon)) {
                return d.total();
            }
        }
        return 0;
    }

    private static void write(RegistryFriendlyByteBuf buf, FragmentState state) {
        int dungeons = Math.min(MAX_DUNGEONS, state.dungeons.size());
        buf.writeVarInt(dungeons);
        for (int i = 0; i < dungeons; i++) {
            Dungeon d = state.dungeons.get(i);
            buf.writeUtf(d.id(), MAX_ID);
            buf.writeVarInt(d.total());
        }
        int entries = Math.min(MAX_ENTRIES, state.entries.size());
        buf.writeVarInt(entries);
        for (int i = 0; i < entries; i++) {
            Entry e = state.entries.get(i);
            buf.writeUtf(e.id(), MAX_ID);
            buf.writeUtf(e.dungeon(), MAX_ID);
            buf.writeVarInt(e.order());
            buf.writeUtf(e.title(), MAX_ID);
            buf.writeUtf(e.text(), MAX_ID);
        }
        buf.writeUtf(state.open, MAX_ID);
        buf.writeVarInt(state.xp);
    }

    private static FragmentState read(RegistryFriendlyByteBuf buf) {
        int dungeons = buf.readVarInt();
        if (dungeons < 0 || dungeons > MAX_DUNGEONS) {
            throw new DecoderException("fragments : trop de donjons " + dungeons);
        }
        List<Dungeon> d = new ArrayList<>(dungeons);
        for (int i = 0; i < dungeons; i++) {
            d.add(new Dungeon(buf.readUtf(MAX_ID), buf.readVarInt()));
        }
        int entries = buf.readVarInt();
        if (entries < 0 || entries > MAX_ENTRIES) {
            throw new DecoderException("fragments : trop d'entrées " + entries);
        }
        List<Entry> e = new ArrayList<>(entries);
        for (int i = 0; i < entries; i++) {
            e.add(new Entry(buf.readUtf(MAX_ID), buf.readUtf(MAX_ID), buf.readVarInt(), buf.readUtf(MAX_ID),
                    buf.readUtf(MAX_ID)));
        }
        return new FragmentState(List.copyOf(d), List.copyOf(e), buf.readUtf(MAX_ID), buf.readVarInt());
    }
}
