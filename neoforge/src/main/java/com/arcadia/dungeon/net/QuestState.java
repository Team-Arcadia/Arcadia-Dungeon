package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.quest.QuestLog;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : journal de quêtes du joueur, envoyé à la demande et quand il change (au plus deux fois par seconde pour une
 * simple avancée), avec éventuellement une notification à montrer.
 *
 * @param resetSeconds secondes avant le renouvellement des quêtes du jour
 * @param toast        notification ({@link #NONE}, {@link #ACCEPTED}, {@link #COMPLETE}, {@link #CLAIMED},
 *                     {@link #RENEWED})
 * @param toastIndex   quête concernée dans {@code quests}, -1 si aucune
 */
public record QuestState(List<Entry> quests, List<String> titles, String activeTitle, long resetSeconds, int toast,
                         int toastIndex) implements CustomPacketPayload {

    public static final int NONE = 0;
    public static final int ACCEPTED = 1;
    public static final int COMPLETE = 2;
    public static final int CLAIMED = 3;
    public static final int RENEWED = 4;
    private static final int TOAST_MAX = RENEWED;
    public static final int MAX_ITEMS = 4;
    private static final long MAX_RESET = 2 * 86_400L;

    public static final Type<QuestState> TYPE = new Type<>(ArcadiaDungeon.id("quest_state"));
    public static final StreamCodec<FriendlyByteBuf, QuestState> CODEC = StreamCodec.of(QuestState::write,
            QuestState::read);

    /**
     * Une quête du journal.
     *
     * @param status {@link QuestLog.Status} (ordinal)
     */
    public record Entry(String id, String titleKey, String descriptionKey, boolean daily, int status, int progress,
                        int goal, int coins, int xp, List<Item> items, String rewardTitle) {

        public Entry {
            items = List.copyOf(items);
        }

        public QuestLog.Status state() {
            return QuestLog.Status.values()[status];
        }
    }

    public record Item(String item, int count) {}

    public QuestState {
        quests = List.copyOf(quests);
        titles = List.copyOf(titles);
    }

    /** La quête notifiée, ou {@code null}. */
    public Entry toastQuest() {
        return toastIndex >= 0 && toastIndex < quests.size() ? quests.get(toastIndex) : null;
    }

    /** Nombre de quêtes à réclamer. */
    public int readyCount() {
        int ready = 0;
        for (Entry entry : quests) {
            ready += entry.state() == QuestLog.Status.READY ? 1 : 0;
        }
        return ready;
    }

    private static void write(FriendlyByteBuf buf, QuestState value) {
        Wire.list(buf, value.quests, (b, entry) -> {
            Wire.text(b, entry.id);
            Wire.text(b, entry.titleKey);
            Wire.text(b, entry.descriptionKey);
            b.writeBoolean(entry.daily);
            b.writeByte(entry.status);
            b.writeVarInt(entry.progress);
            b.writeVarInt(entry.goal);
            b.writeVarInt(entry.coins);
            b.writeVarInt(entry.xp);
            if (entry.items.size() > MAX_ITEMS) {
                throw new IllegalArgumentException("Trop d'objets : " + entry.items.size());
            }
            Wire.list(b, entry.items, (ib, item) -> {
                Wire.text(ib, item.item);
                ib.writeVarInt(item.count);
            });
            Wire.text(b, entry.rewardTitle);
        });
        Wire.list(buf, value.titles, Wire::text);
        Wire.text(buf, value.activeTitle);
        buf.writeVarLong(value.resetSeconds);
        buf.writeByte(value.toast);
        buf.writeVarInt(value.toastIndex);
    }

    private static QuestState read(FriendlyByteBuf buf) {
        List<Entry> quests = Wire.list(buf, b -> {
            String id = Wire.text(b);
            String title = Wire.text(b);
            String description = Wire.text(b);
            boolean daily = b.readBoolean();
            int status = b.readUnsignedByte();
            if (status >= QuestLog.Status.values().length) {
                throw new DecoderException("État de quête inconnu : " + status);
            }
            int progress = b.readVarInt();
            int goal = b.readVarInt();
            if (goal < 1 || progress < 0 || progress > goal) {
                throw new DecoderException("Avancée de quête invalide : " + progress + "/" + goal);
            }
            int coins = b.readVarInt();
            int xp = b.readVarInt();
            if (coins < 0 || xp < 0) {
                throw new DecoderException("Récompense négative");
            }
            List<Item> items = Wire.list(b, ib -> new Item(Wire.text(ib), ib.readVarInt()));
            if (items.size() > MAX_ITEMS) {
                throw new DecoderException("Trop d'objets : " + items.size());
            }
            return new Entry(id, title, description, daily, status, progress, goal, coins, xp, items, Wire.text(b));
        });
        List<String> titles = Wire.list(buf, Wire::text);
        String active = Wire.text(buf);
        long reset = buf.readVarLong();
        if (reset < 0 || reset > MAX_RESET) {
            throw new DecoderException("Renouvellement hors bornes : " + reset);
        }
        int toast = buf.readUnsignedByte();
        if (toast > TOAST_MAX) {
            throw new DecoderException("Notification inconnue : " + toast);
        }
        int index = buf.readVarInt();
        if (index < -1 || index >= quests.size()) {
            throw new DecoderException("Quête notifiée hors liste : " + index);
        }
        return new QuestState(quests, titles, active, reset, toast, index);
    }

    @Override
    public Type<QuestState> type() {
        return TYPE;
    }
}
