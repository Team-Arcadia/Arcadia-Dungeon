package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.net.Wire;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * S → C : état du Créateur et plan vu de dessus, calculé par le serveur avec le vrai assembleur.
 *
 * @param answer   réponse à la dernière action ({@code OK}, {@code REFUSED}…)
 * @param message  raison ou confirmation, texte libre (français) ou clé de traduction
 * @param spec     réglages relus par le serveur (repris par le client si {@code loaded})
 * @param valid    le plan est complet et jouable
 * @param seed     seed du plan montré
 * @param door     porte choisie (index de {@code doors}), -1 sinon
 * @param choices  pièces posables à la porte choisie
 * @param testing  le joueur est dans une partie test
 */
public record CreatorPlan(int answer, String message, List<String> kits, List<String> templates, List<Saved> saved,
                          List<PieceInfo> pieces, CreatorSpec spec, String name, String template, boolean loaded,
                          boolean valid, long seed, List<Room> rooms, List<Door> doors, int door,
                          List<Choice> choices, List<Icon> icons, boolean testing) implements CustomPacketPayload {

    public static final int OK = 0;
    public static final int REFUSED = 1;
    public static final int SAVED = 2;
    public static final int DELETED = 3;
    public static final int TEST_STARTED = 4;
    public static final int BACK = 5;
    /** Réponse à la commande : le client ouvre l'écran du Créateur. */
    public static final int OPEN_SCREEN = 6;

    public static final int MAX_ROOMS = 256;
    public static final int MAX_ICONS = 2048;

    /** Types d'icônes du plan. */
    public static final int ICON_START = 0;
    public static final int ICON_ENEMY = 1;
    public static final int ICON_CHEST = 2;
    public static final int ICON_TRAP = 3;
    public static final int ICON_BOSS = 4;
    public static final int ICON_REST = 5;
    static final int ICON_TYPES = 6;

    public record Saved(String id, String name) {}

    /** Pièce du kit : identifiant et type ({@code PieceKind.ordinal()}). */
    public record PieceInfo(String id, int kind) {}

    /**
     * Pièce posée : index dans {@code pieces}, coin en cellules, taille tournée en cellules.
     *
     * @param parent index de la pièce d'où l'on entre, -1 pour le départ
     */
    public record Room(int piece, int rotation, int x, int y, int z, int sx, int sy, int sz, int depth, int parent) {}

    /** Porte ouverte (assemblage manuel) : pièce, sortie, cellule visée, face ({@code Side.ordinal()}). */
    public record Door(int piece, int exit, int x, int y, int z, int side) {}

    public record Choice(int piece, int rotation, int entry) {}

    /** Icône en blocs relatifs à l'origine du donjon. */
    public record Icon(int type, int x, int y, int z) {}

    public static final Type<CreatorPlan> TYPE = new Type<>(ArcadiaDungeon.id("creator_plan"));
    public static final StreamCodec<FriendlyByteBuf, CreatorPlan> CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), CreatorPlan::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeByte(answer);
        buf.writeUtf(message, 512);
        Wire.list(buf, kits, Wire::text);
        Wire.list(buf, templates, Wire::text);
        Wire.list(buf, saved, (b, s) -> {
            Wire.text(b, s.id());
            Wire.text(b, s.name());
        });
        Wire.list(buf, pieces, (b, p) -> {
            b.writeUtf(p.id(), CreatorSpec.MAX_ID);
            b.writeByte(p.kind());
        });
        CreatorAction.writeSpec(buf, spec);
        Wire.text(buf, name);
        Wire.text(buf, template);
        buf.writeBoolean(loaded);
        buf.writeBoolean(valid);
        buf.writeLong(seed);
        list(buf, rooms, MAX_ROOMS, (b, r) -> {
            b.writeVarInt(r.piece());
            b.writeByte(r.rotation());
            b.writeVarInt(r.x());
            b.writeVarInt(r.y());
            b.writeVarInt(r.z());
            b.writeByte(r.sx());
            b.writeByte(r.sy());
            b.writeByte(r.sz());
            b.writeVarInt(r.depth());
            b.writeVarInt(r.parent());
        });
        list(buf, doors, MAX_ROOMS, (b, d) -> {
            b.writeVarInt(d.piece());
            b.writeVarInt(d.exit());
            b.writeVarInt(d.x());
            b.writeVarInt(d.y());
            b.writeVarInt(d.z());
            b.writeByte(d.side());
        });
        buf.writeVarInt(door);
        list(buf, choices, MAX_ROOMS, (b, c) -> {
            b.writeVarInt(c.piece());
            b.writeByte(c.rotation());
            b.writeVarInt(c.entry());
        });
        list(buf, icons, MAX_ICONS, (b, i) -> {
            b.writeByte(i.type());
            b.writeVarInt(i.x());
            b.writeVarInt(i.y());
            b.writeVarInt(i.z());
        });
        buf.writeBoolean(testing);
    }

    private static CreatorPlan read(FriendlyByteBuf buf) {
        int answer = buf.readByte();
        String message = buf.readUtf(512);
        List<String> kits = Wire.list(buf, Wire::text);
        List<String> templates = Wire.list(buf, Wire::text);
        List<Saved> saved = Wire.list(buf, b -> new Saved(Wire.text(b), Wire.text(b)));
        List<PieceInfo> pieces = Wire.list(buf, b -> new PieceInfo(b.readUtf(CreatorSpec.MAX_ID), b.readByte()));
        CreatorSpec spec = CreatorAction.readSpec(buf);
        String name = Wire.text(buf);
        String template = Wire.text(buf);
        boolean loaded = buf.readBoolean();
        boolean valid = buf.readBoolean();
        long seed = buf.readLong();
        List<Room> rooms = list(buf, MAX_ROOMS, b -> new Room(b.readVarInt(), b.readByte(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readByte(), b.readByte(), b.readByte(), b.readVarInt(), b.readVarInt()));
        List<Door> doors = list(buf, MAX_ROOMS, b -> new Door(b.readVarInt(), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readByte()));
        int door = buf.readVarInt();
        List<Choice> choices = list(buf, MAX_ROOMS, b -> new Choice(b.readVarInt(), b.readByte(), b.readVarInt()));
        List<Icon> icons = list(buf, MAX_ICONS, b -> new Icon(b.readByte(), b.readVarInt(), b.readVarInt(),
                b.readVarInt()));
        return new CreatorPlan(answer, message, kits, templates, saved, pieces, spec, name, template, loaded, valid,
                seed, rooms, doors, door, choices, icons, buf.readBoolean());
    }

    private static <T> void list(FriendlyByteBuf buf, List<T> values, int max, BiConsumer<FriendlyByteBuf, T> writer) {
        int size = Math.min(values.size(), max);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            writer.accept(buf, values.get(i));
        }
    }

    private static <T> List<T> list(FriendlyByteBuf buf, int max, Function<FriendlyByteBuf, T> reader) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) {
            throw new DecoderException("Liste trop longue : " + size);
        }
        List<T> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(reader.apply(buf));
        }
        return values;
    }

    @Override
    public Type<CreatorPlan> type() {
        return TYPE;
    }
}
