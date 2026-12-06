package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : état des sections Ennemis et Donjons du menu d'administration, envoyé aux seuls opérateurs, à la demande et
 * après chaque action. Bornes vérifiées au décodage.
 *
 * @param answer  réponse à la dernière action ({@link AdminState#NONE}, {@link AdminState#SAVED}…)
 * @param message détail d'un refus, vide sinon
 * @param kits    identifiants des kits connus (choix du kit d'un donjon)
 * @param bosses  entités possibles pour un boss (ennemis du mod)
 * @param tests   ennemis d'essai de l'opérateur encore en vie
 * @param npcs    personnages du lieu central (identifiant : rôle) et leur allure en vigueur
 * @param customs ennemis génériques (format {@code dungeon_custom_enemy}), admins seulement
 */
public record ContentState(int answer, String message, List<Entry> enemies, List<Entry> dungeons, List<String> kits,
                           List<String> bosses, int tests, List<Entry> npcs, List<Entry> customs) implements CustomPacketPayload {

    /** Sans ennemi générique. */
    public ContentState(int answer, String message, List<Entry> enemies, List<Entry> dungeons, List<String> kits,
                        List<String> bosses, int tests, List<Entry> npcs) {
        this(answer, message, enemies, dungeons, kits, bosses, tests, npcs, List.of());
    }

    /** Sans personnage (tests, états partiels). */
    public ContentState(int answer, String message, List<Entry> enemies, List<Entry> dungeons, List<String> kits,
                        List<String> bosses, int tests) {
        this(answer, message, enemies, dungeons, kits, bosses, tests, List.of());
    }

    /** Élément du datapack tel quel. */
    public static final int DATAPACK = 0;
    /** Élément du datapack réglé dans le monde. */
    public static final int OVERRIDDEN = 2;
    /** Ennemi générique créé dans le monde (absent du datapack). */
    public static final int CREATED = 3;
    /** Réglage du monde écarté (faux), non appliqué. */
    public static final int SET_ASIDE = 4;

    public static final int MAX_TESTS = 8;

    /** @param json définition en vigueur, au format du datapack */
    public record Entry(String id, int source, String json) {}

    public static final Type<ContentState> TYPE = new Type<>(ArcadiaDungeon.id("content_state"));
    public static final StreamCodec<FriendlyByteBuf, ContentState> CODEC = StreamCodec.of(ContentState::write,
            ContentState::read);

    private static void write(FriendlyByteBuf buf, ContentState state) {
        buf.writeVarInt(state.answer);
        buf.writeUtf(state.message, AdminState.MAX_MESSAGE);
        Wire.list(buf, state.enemies, ContentState::writeEntry);
        Wire.list(buf, state.dungeons, ContentState::writeEntry);
        Wire.list(buf, state.kits, Wire::text);
        Wire.list(buf, state.bosses, Wire::text);
        buf.writeVarInt(state.tests);
        Wire.list(buf, state.npcs, ContentState::writeEntry);
        Wire.list(buf, state.customs, ContentState::writeCustom);
    }

    private static ContentState read(FriendlyByteBuf buf) {
        int answer = buf.readVarInt();
        if (answer < AdminState.NONE || answer > AdminState.APPLIED) {
            throw new DecoderException("réponse inconnue " + answer);
        }
        String message = buf.readUtf(AdminState.MAX_MESSAGE);
        List<Entry> enemies = Wire.list(buf, ContentState::readEntry);
        List<Entry> dungeons = Wire.list(buf, ContentState::readEntry);
        List<String> kits = Wire.list(buf, Wire::text);
        List<String> bosses = Wire.list(buf, Wire::text);
        int tests = buf.readVarInt();
        if (tests < 0 || tests > MAX_TESTS) {
            throw new DecoderException("ennemis d'essai hors bornes " + tests);
        }
        List<Entry> npcs = Wire.list(buf, ContentState::readEntry);
        if (npcs.size() > 8) {
            throw new DecoderException("trop de personnages " + npcs.size());
        }
        List<Entry> customs = Wire.list(buf, ContentState::readCustom);
        return new ContentState(answer, message, enemies, dungeons, kits, bosses, tests, npcs, customs);
    }

    private static void writeEntry(FriendlyByteBuf buf, Entry entry) {
        Wire.text(buf, entry.id);
        buf.writeVarInt(entry.source);
        buf.writeUtf(entry.json, ContentAction.MAX_JSON);
    }

    private static Entry readEntry(FriendlyByteBuf buf) {
        return readEntry(buf, ContentAction.MAX_JSON);
    }

    private static void writeCustom(FriendlyByteBuf buf, Entry entry) {
        Wire.text(buf, entry.id);
        buf.writeVarInt(entry.source);
        buf.writeUtf(entry.json, ContentAction.MAX_CUSTOM_JSON);
    }

    private static Entry readCustom(FriendlyByteBuf buf) {
        return readEntry(buf, ContentAction.MAX_CUSTOM_JSON);
    }

    private static Entry readEntry(FriendlyByteBuf buf, int max) {
        String id = Wire.text(buf);
        int source = buf.readVarInt();
        if (source != DATAPACK && source != OVERRIDDEN && source != SET_ASIDE && source != CREATED) {
            throw new DecoderException("source inconnue " + source);
        }
        return new Entry(id, source, buf.readUtf(max));
    }

    @Override
    public Type<ContentState> type() {
        return TYPE;
    }
}
