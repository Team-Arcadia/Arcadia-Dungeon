package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import fr.arcadia.build.api.ImGuiOptions;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Champ « table de butin » du marqueur {@code chest} dans la fenêtre Marqueur : liste déroulante des tables connues
 * du serveur (demandées une fois, puis à chaque réponse de l'écran Butin), « par défaut » en tête (paramètre absent :
 * {@link ChestTable#DEFAULT_ID}). Une table saisie à la main et inconnue reste proposée telle quelle.
 */
final class LootTableChoice {

    /** Redemande au plus toutes les 10 secondes tant qu'aucune réponse n'est venue. */
    private static final long RETRY_MS = 10_000;
    private static long askedAt;

    private LootTableChoice() {}

    static String combo(ImGuiOptions ui, String key, String value) {
        List<String> ids = new ArrayList<>();
        ids.add("");
        LootAdminState state = ClientState.INSTANCE.lootAdmin();
        if (state == null) {
            long now = System.currentTimeMillis();
            if (now - askedAt > RETRY_MS) {
                askedAt = now;
                PacketDistributor.sendToServer(LootAdminAction.of(LootAdminAction.REQUEST));
            }
        } else {
            for (LootAdminState.TableRef ref : state.tables()) {
                if (ref.source() != LootAdminState.REMOVED && !ref.id().equals(ChestTable.DEFAULT_ID)) {
                    ids.add(ref.id());
                }
            }
        }
        String current = value == null ? "" : value.strip();
        if (!ids.contains(current)) {
            ids.add(current);
        }
        List<String> labels = new ArrayList<>(ids.size());
        for (String id : ids) {
            labels.add(id.isEmpty() ? I18n.get("arcadia_dungeon.editor.loot.default") : id);
        }
        int chosen = ui.comboRaw(key, ids.indexOf(current), labels);
        return chosen >= 0 && chosen < ids.size() ? ids.get(chosen) : current;
    }
}
