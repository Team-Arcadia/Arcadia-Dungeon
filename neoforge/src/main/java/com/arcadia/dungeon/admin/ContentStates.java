package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** État des sections Ennemis et Donjons pour un opérateur : définitions en vigueur, leur source, kits et boss. */
final class ContentStates {

    private ContentStates() {}

    /** Listes gardées tant que les registres et la configuration du monde ne changent pas. */
    private record Cached(Object enemies, Object dungeons, Object kits, ContentOverrides overrides,
                          List<ContentState.Entry> enemyList, List<ContentState.Entry> dungeonList,
                          List<String> kitList, List<String> bosses) {}

    private static volatile Cached cached;

    static ContentState build(ContentService service, ServerPlayer player, int answer, String message) {
        ContentOverrides overrides = service.store().current();
        Cached last = cached;
        if (last == null || last.enemies() != service.enemies().revision()
                || last.dungeons() != service.dungeons().revision()
                || last.overrides() != overrides) {
            last = lists(service, overrides);
            cached = last;
        }
        String text = message.length() > 256 ? message.substring(0, 253) + "..." : message;
        return new ContentState(answer, text, last.enemyList(), last.dungeonList(), kits(service), last.bosses(),
                Math.min(ContentState.MAX_TESTS, service.tests(player.getUUID())));
    }

    private static Cached lists(ContentService service, ContentOverrides overrides) {
        Object enemyRev = service.enemies().revision();
        Object dungeonRev = service.dungeons().revision();
        Object kitRev = null;
        List<ContentState.Entry> enemies = new ArrayList<>();
        for (EnemyDefinition enemy : service.enemies().all()) {
            add(enemies, enemy.id(), source(overrides, Kind.ENEMY, enemy.id(),
                    overrides.enemies().containsKey(enemy.id())), EnemyWriter.write(enemy));
        }
        List<ContentState.Entry> dungeons = new ArrayList<>();
        for (DungeonDefinition dungeon : service.dungeons().all()) {
            add(dungeons, dungeon.id(), source(overrides, Kind.DUNGEON, dungeon.id(),
                    overrides.dungeons().containsKey(dungeon.id())), DungeonWriter.write(dungeon));
        }
        List<String> bosses = new ArrayList<>();
        for (EntityType<?> type : ModEnemies.enemies()) {
            if (bosses.size() < Wire.MAX_LIST) {
                bosses.add(EntityType.getKey(type).toString());
            }
        }
        return new Cached(enemyRev, dungeonRev, kitRev, overrides, List.copyOf(enemies), List.copyOf(dungeons),
                List.of(), List.copyOf(bosses));
    }

    /** Kits connus (peu nombreux, relus à chaque état : leur registre n'a pas de révision). */
    private static List<String> kits(ContentService service) {
        List<String> kits = new ArrayList<>();
        for (ResourceLocation id : new TreeSet<>(service.kits().ids())) {
            if (kits.size() < Wire.MAX_LIST) {
                kits.add(id.toString());
            }
        }
        return kits;
    }

    private static int source(ContentOverrides overrides, Kind kind, String id, boolean applied) {
        if (!overrides.has(kind, id)) {
            return ContentState.DATAPACK;
        }
        return applied ? ContentState.OVERRIDDEN : ContentState.SET_ASIDE;
    }

    private static void add(List<ContentState.Entry> list, String id, int source, String json) {
        if (list.size() >= Wire.MAX_LIST || id.length() > Wire.MAX_TEXT) {
            return;
        }
        if (json.length() > ContentAction.MAX_JSON) {
            ArcadiaDungeon.LOGGER.warn("admin event=content_too_long id={} length={}", id, json.length());
            return;
        }
        list.add(new ContentState.Entry(id, source, json));
    }
}
