package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.net.QuestState;
import com.arcadia.dungeon.net.Wire;

import java.util.ArrayList;
import java.util.List;

/** Fabrique le journal envoyé au client : quêtes du jour, puis permanentes en cours, puis permanentes finies. */
final class QuestStates {

    private QuestStates() {}

    /**
     * @param quest      quête notifiée, retrouvée dans la liste ; {@code null} : {@code toastIndex} tel quel
     * @param toastIndex rang notifié sans quête nommée (-1 : aucun)
     */
    static QuestState build(QuestService service, QuestLog log, int toast, String quest, int toastIndex) {
        List<QuestState.Entry> entries = new ArrayList<>();
        for (QuestLog.Entry entry : log.dailies()) {
            add(service, log, entry, true, entries);
        }
        for (QuestLog.Entry entry : log.permanents()) {
            if (!entry.claimed()) {
                add(service, log, entry, false, entries);
            }
        }
        for (QuestLog.Entry entry : log.permanents()) {
            if (entry.claimed()) {
                add(service, log, entry, false, entries);
            }
        }
        int index = quest == null ? Math.min(toastIndex, entries.size() - 1) : -1;
        if (quest != null) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).id().equals(quest)) {
                    index = i;
                }
            }
        }
        List<String> titles = log.titles().stream().limit(Wire.MAX_LIST).toList();
        return new QuestState(entries, titles, log.activeTitle(), service.secondsToReset(), toast, index);
    }

    private static void add(QuestService service, QuestLog log, QuestLog.Entry entry, boolean daily,
                            List<QuestState.Entry> into) {
        QuestDefinition definition = service.definition(entry.id()).orElse(null);
        if (definition == null || into.size() >= Wire.MAX_LIST) {
            return;
        }
        int goal = definition.objective().count();
        List<QuestState.Item> items = new ArrayList<>();
        for (ItemReward item : definition.reward().items()) {
            items.add(new QuestState.Item(item.item(), item.count()));
        }
        into.add(new QuestState.Entry(entry.id(), definition.titleKey(), definition.descriptionKey(), daily,
                log.status(entry, definition).ordinal(), Math.min(goal, entry.progress()), goal,
                definition.reward().coins(), definition.reward().xp(), items, definition.reward().title()));
    }
}
