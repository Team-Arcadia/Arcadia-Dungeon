package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.gear.GearPiece;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : la boutique du marchand pour ce joueur : rouages, vitrine (la pièce exacte que l'achat donnera), prix de
 * rachat des pièces du sac.
 *
 * @param stamp   nombre d'achats du joueur (renvoyé avec un achat)
 * @param trading vrai si le joueur peut acheter et vendre (près du marchand, hors partie)
 * @param open    vrai si le client doit ouvrir l'écran du marchand
 */
public record ShopState(int balance, int stamp, boolean trading, boolean open, List<Offer> offers, List<Sale> sales)
        implements CustomPacketPayload {

    public static final Type<ShopState> TYPE = new Type<>(ArcadiaDungeon.id("shop_state"));
    public static final StreamCodec<FriendlyByteBuf, ShopState> CODEC = StreamCodec.of(ShopState::write, ShopState::read);

    public ShopState {
        offers = List.copyOf(offers);
        sales = List.copyOf(sales);
    }

    /** @param index numéro de l'offre à renvoyer pour l'acheter */
    public record Offer(int index, GearPiece piece, int price) {}

    /** Prix de rachat d'une pièce du sac. */
    public record Sale(int piece, int price) {}

    /** Prix de rachat de la pièce, -1 si elle n'est pas dans la liste. */
    public int sellPrice(int piece) {
        for (Sale sale : sales) {
            if (sale.piece == piece) {
                return sale.price;
            }
        }
        return -1;
    }

    @Override
    public Type<ShopState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, ShopState state) {
        buf.writeVarInt(state.balance);
        buf.writeVarInt(state.stamp);
        buf.writeBoolean(state.trading);
        buf.writeBoolean(state.open);
        Wire.list(buf, state.offers, (b, offer) -> {
            b.writeVarInt(offer.index);
            GearWire.write(b, offer.piece);
            b.writeVarInt(offer.price);
        });
        Wire.list(buf, state.sales, (b, sale) -> {
            b.writeVarInt(sale.piece);
            b.writeVarInt(sale.price);
        });
    }

    private static ShopState read(FriendlyByteBuf buf) {
        int balance = price(buf.readVarInt(), Economy.MAX_BALANCE);
        int stamp = buf.readVarInt();
        boolean trading = buf.readBoolean();
        boolean open = buf.readBoolean();
        List<Offer> offers = Wire.list(buf, b -> new Offer(b.readVarInt(), GearWire.read(b),
                price(b.readVarInt(), Economy.MAX_PRICE)));
        if (offers.size() > Economy.MAX_OFFERS) {
            throw new DecoderException("Trop d'offres : " + offers.size());
        }
        List<Sale> sales = Wire.list(buf, b -> new Sale(b.readVarInt(), price(b.readVarInt(), Economy.MAX_PRICE)));
        return new ShopState(balance, stamp, trading, open, offers, sales);
    }

    private static int price(int value, int max) {
        if (value < 0 || value > max) {
            throw new DecoderException("Montant hors bornes : " + value);
        }
        return value;
    }
}
