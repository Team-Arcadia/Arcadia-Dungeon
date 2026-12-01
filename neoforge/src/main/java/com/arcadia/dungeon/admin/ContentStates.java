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

    static ContentState build(ContentService service, ServerPlayer player, int answer, String message) {
        ContentOverrides overrides = service.store().current();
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
        List<String> kits = new ArrayList<>();
        for (ResourceLocation id : new TreeSet<>(service.kits().ids())) {
            if (kits.size() < Wire.MAX_LIST) {
                kits.add(id.toString());
            }
        }
        List<String> bosses = new ArrayList<>();
        for (EntityType<?> type : ModEnemies.enemies()) {
            if (bosses.size() < Wire.MAX_LIST) {
                bosses.add(EntityType.getKey(type).toString());
            }
        }
        String text = message.length() > 256 ? message.substring(0, 253) + "..." : message;
        return new ContentState(answer, text, enemies, dungeons, kits, bosses,
                Math.min(ContentState.MAX_TESTS, service.tests(player.getUUID())));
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
