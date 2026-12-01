package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.GearPiece;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : ce qui reste du butin d'un coffre de donjon pour ce joueur. Envoyé à l'ouverture ({@code opening} vrai la
 * première fois : le client joue d'abord l'animation, puis ouvre l'écran de butin), puis après chaque prise.
 *
 * @param style   rang de l'allure ({@link com.arcadia.dungeon.core.gear.ChestStyle})
 * @param coins   rouages gagnés à l'ouverture (déjà crédités)
 * @param xp      expérience de classe gagnée à l'ouverture (déjà créditée)
 * @param notice  {@link #NONE}, {@link #BAG_FULL}, {@link #INVENTORY_FULL}, {@link #TOO_FAR}
 */
public record ChestLootState(long pos, int style, boolean opening, int coins, int xp, int notice, List<Entry> entries)
        implements CustomPacketPayload {

    public static final int NONE = 0;
    public static final int BAG_FULL = 1;
    public static final int INVENTORY_FULL = 2;
    public static final int TOO_FAR = 3;
    /** Objets d'un coffre au plus (pièces et piles vanilla). */
    public static final int MAX_ENTRIES = 40;
    private static final int MAX_AMOUNT = 100_000;

    /** Un objet du coffre : une pièce d'équipement ou une pile vanilla (l'autre est nul / vide). */
    public record Entry(int id, GearPiece piece, ItemStack stack) {

        public boolean gear() {
            return piece != null;
        }
    }

    public static final Type<ChestLootState> TYPE = new Type<>(ArcadiaDungeon.id("chest_loot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChestLootState> CODEC =
            StreamCodec.of(ChestLootState::write, ChestLootState::read);

    @Override
    public Type<ChestLootState> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, ChestLootState state) {
        buf.writeLong(state.pos);
        buf.writeByte(state.style);
        buf.writeBoolean(state.opening);
        buf.writeVarInt(state.coins);
        buf.writeVarInt(state.xp);
        buf.writeByte(state.notice);
        int count = Math.min(MAX_ENTRIES, state.entries.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            Entry entry = state.entries.get(i);
            buf.writeVarInt(entry.id);
            buf.writeBoolean(entry.gear());
            if (entry.gear()) {
                GearWire.write(buf, entry.piece);
            } else {
                ItemStack.STREAM_CODEC.encode(buf, entry.stack);
            }
        }
    }

    private static ChestLootState read(RegistryFriendlyByteBuf buf) {
        long pos = buf.readLong();
        int style = buf.readUnsignedByte();
        boolean opening = buf.readBoolean();
        int coins = buf.readVarInt();
        int xp = buf.readVarInt();
        int notice = buf.readUnsignedByte();
        int count = buf.readVarInt();
        if (style > 7 || coins < 0 || coins > MAX_AMOUNT || xp < 0 || xp > MAX_AMOUNT || notice > TOO_FAR
                || count < 0 || count > MAX_ENTRIES) {
            throw new DecoderException("Butin de coffre invalide");
        }
        List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = buf.readVarInt();
            boolean gear = buf.readBoolean();
            entries.add(gear ? new Entry(id, GearWire.read(buf), ItemStack.EMPTY)
                    : new Entry(id, null, ItemStack.STREAM_CODEC.decode(buf)));
        }
        return new ChestLootState(pos, style, opening, coins, xp, notice, List.copyOf(entries));
    }
}
