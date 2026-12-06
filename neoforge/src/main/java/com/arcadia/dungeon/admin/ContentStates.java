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
                          List<String> kitList, List<String> bosses, Object customs,
                          List<ContentState.Entry> customList) {}

    private static volatile Cached cached;

    static ContentState build(ContentService service, ServerPlayer player, int answer, String message) {
        ContentOverrides overrides = service.store().current();
        Cached last = cached;
        if (last == null || last.enemies() != service.enemies().revision()
                || last.dungeons() != service.dungeons().revision()
                || last.customs() != service.customs().revision()
                || last.overrides() != overrides) {
            last = lists(service, overrides);
            cached = last;
        }
        String text = message.length() > 256 ? message.substring(0, 253) + "..." : message;
        return new ContentState(answer, text, last.enemyList(), last.dungeonList(), kits(service), last.bosses(),
                Math.min(ContentState.MAX_TESTS, service.tests(player.getUUID())), npcs(),
                last.customList());
    }

    /** Trois personnages : relus à chaque état (aucune révision à suivre, trois petites chaînes). */
    private static List<ContentState.Entry> npcs() {
        List<ContentState.Entry> out = new ArrayList<>();
        for (com.arcadia.dungeon.core.sanctuary.NpcRole role : com.arcadia.dungeon.core.sanctuary.NpcRole.values()) {
            out.add(new ContentState.Entry(role.id(), com.arcadia.dungeon.sanctuary.NpcLooks.overridden(role)
                    ? ContentState.OVERRIDDEN : ContentState.DATAPACK,
                    com.arcadia.dungeon.sanctuary.NpcLooks.get(role).formJson()));
        }
        return out;
    }

    private static Cached lists(ContentService service, ContentOverrides overrides) {
        Object enemyRev = service.enemies().revision();
        Object dungeonRev = service.dungeons().revision();
        Object kitRev = null;
        List<ContentState.Entry> enemies = new ArrayList<>();
        for (EnemyDefinition enemy : service.enemies().all()) {
            add(enemies, enemy.id(), source(overrides, Kind.ENEMY, enemy.id(),
                    overrides.enemies().containsKey(enemy.id())), enemyJson(enemy));
        }
        List<ContentState.Entry> dungeons = new ArrayList<>();
        for (DungeonDefinition dungeon : service.dungeons().all()) {
            add(dungeons, dungeon.id(), source(overrides, Kind.DUNGEON, dungeon.id(),
                    overrides.dungeons().containsKey(dungeon.id())), DungeonWriter.write(dungeon));
        }
        List<String> bosses = new ArrayList<>();
        for (EntityType<?> type : ModEnemies.enemies()) {
            if (bosses.size() < Wire.MAX_LIST && type != ModEnemies.CUSTOM.get()) {
                bosses.add(EntityType.getKey(type).toString());
            }
        }
        // Ennemis génériques : en vigueur (datapack ou monde), puis réglages écartés, gardés tels quels.
        Object customRev = service.customs().revision();
        List<ContentState.Entry> customs = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition custom : service.customs().all()) {
            seen.add(custom.id());
            int source = !overrides.has(Kind.CUSTOM_ENEMY, custom.id()) ? ContentState.DATAPACK
                    : service.customs().base(custom.id()).isPresent() ? ContentState.OVERRIDDEN : ContentState.CREATED;
            addCustom(customs, custom.id(), source,
                    com.arcadia.dungeon.core.enemy.custom.CustomEnemyWriter.json(custom).toString());
            if (bosses.size() < Wire.MAX_LIST) {
                bosses.add(custom.key());
            }
        }
        for (String id : overrides.ids(Kind.CUSTOM_ENEMY)) {
            if (!seen.contains(id)) {
                addCustom(customs, id, ContentState.SET_ASIDE, overrides.raw(Kind.CUSTOM_ENEMY, id).toString());
            }
        }
        return new Cached(enemyRev, dungeonRev, kitRev, overrides, List.copyOf(enemies), List.copyOf(dungeons),
                List.of(), List.copyOf(bosses), customRev, List.copyOf(customs));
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

    /** Le champ {@code model} est toujours envoyé (vide : modèle d'origine) : le formulaire le garde en texte. */
    private static String enemyJson(com.arcadia.dungeon.core.enemy.EnemyDefinition enemy) {
        com.google.gson.JsonObject json = EnemyWriter.json(enemy);
        if (!json.has("model")) {
            json.addProperty("model", "");
        }
        return json.toString();
    }

    private static void addCustom(List<ContentState.Entry> list, String id, int source, String json) {
        if (list.size() >= Wire.MAX_LIST || id.length() > Wire.MAX_TEXT || json.length() > ContentAction.MAX_CUSTOM_JSON) {
            ArcadiaDungeon.LOGGER.warn("admin event=custom_enemy_not_listed id={} length={}", id, json.length());
            return;
        }
        list.add(new ContentState.Entry(id, source, json));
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
