package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableOverrides;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.data.DataRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tables de butin des coffres : datapack ({@code dungeon_chest_loot/<id>.json}) et réglages du monde
 * ({@code serverconfig/arcadia_dungeon-loot.json}, prioritaires : surcouche de {@link DataRegistry}). Le fichier du
 * monde est relu au démarrage et sur demande, réécrit à chaque changement (fichier temporaire puis remplacement) ;
 * un changement vaut tout de suite, sans recharger les datapacks, pour les coffres ouverts ensuite.
 */
public final class ChestTables {

    public static final String FILE = "arcadia_dungeon-loot.json";

    private final DataRegistry<ChestTable> registry =
            new DataRegistry<>("dungeon_chest_loot", ChestTableJson::parse, ChestTables::itemProblems);
    private final DataRegistry<GearBase> bases;
    private volatile ChestTableOverrides current = new ChestTableOverrides();

    public ChestTables(DataRegistry<GearBase> bases) {
        this.bases = bases;
        registry.useOverlay(pack -> {
            Map<String, ChestTable> byId = new TreeMap<>();
            pack.forEach((id, table) -> byId.put(id.toString(), table));
            Map<net.minecraft.resources.ResourceLocation, ChestTable> out = new TreeMap<>();
            current.apply(byId).forEach((id, table) -> {
                ResourceLocation location = ResourceLocation.tryParse(id);
                if (location != null) {
                    out.put(location, table);
                }
            });
            return out;
        });
    }

    public DataRegistry<ChestTable> registry() {
        return registry;
    }

    public ChestTableOverrides current() {
        return current;
    }

    /**
     * Table d'un coffre : celle demandée, sinon la table par défaut, sinon le butin d'avant les tables. Une table
     * inconnue (retirée, mal écrite) ne prive donc jamais un coffre de son butin.
     */
    public ChestTable table(String id) {
        if (id != null && !id.isEmpty()) {
            ChestTable found = registry.get(id).orElse(null);
            if (found != null) {
                return found;
            }
            ArcadiaDungeon.LOGGER.warn("chest event=unknown_table table={} (table par défaut)", id);
        }
        return registry.get(ChestTable.DEFAULT_ID).orElseGet(() -> ChestTable.legacy(ChestTable.DEFAULT_ID));
    }

    /** Modèles de pièces d'un emplacement, triés par identifiant (entrées « slot »). */
    public List<GearBase> slotBases(GearSlot slot) {
        List<GearBase> out = new ArrayList<>();
        for (GearBase base : bases.all()) {
            if (base.slot() == slot) {
                out.add(base);
            }
        }
        out.sort(Comparator.comparing(GearBase::id));
        return out;
    }

    public DataRegistry<GearBase> bases() {
        return bases;
    }

    /** Objets inconnus d'une table (lecture du datapack). */
    static List<String> itemProblems(ChestTable table) {
        List<String> problems = new ArrayList<>();
        for (ChestTable.Entry entry : table.entries()) {
            if (entry.kind() == ChestTable.Kind.ITEM) {
                ResourceLocation id = ResourceLocation.tryParse(entry.target());
                if (id == null || !BuiltInRegistries.ITEM.containsKey(id)
                        || BuiltInRegistries.ITEM.get(id) == Items.AIR) {
                    problems.add("objet inconnu « " + entry.target() + " »");
                }
            }
        }
        return problems;
    }

    /** Vérification complète d'une table écrite par le menu : objets et modèles de pièces connus. */
    public List<String> problems(ChestTable table) {
        List<String> problems = itemProblems(table);
        for (ChestTable.Entry entry : table.entries()) {
            if (entry.kind() == ChestTable.Kind.GEAR && bases.get(entry.target()).isEmpty()) {
                problems.add("pièce inconnue « " + entry.target() + " »");
            }
            if (entry.kind() == ChestTable.Kind.SLOT && slotBases(GearSlot.byId(entry.target())).isEmpty()) {
                problems.add("aucune pièce pour l'emplacement « " + entry.target() + " »");
            }
        }
        return problems;
    }

    // ---------------------------------------------------------------- fichier du monde

    public static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve(FILE);
    }

    /**
     * Relit le fichier (absent : aucun réglage) puis l'applique. Un fichier illisible est copié à côté
     * ({@code .illisible-<date>}) et ignoré ; une table fausse est écartée mais gardée dans le fichier.
     *
     * @return problèmes rencontrés
     */
    public List<String> load(MinecraftServer server) {
        Path file = path(server);
        List<String> problems = new ArrayList<>();
        ChestTableOverrides next = new ChestTableOverrides();
        if (Files.isRegularFile(file)) {
            try {
                ChestTableOverrides.Loaded loaded = ChestTableOverrides.parse(Files.readString(file,
                        StandardCharsets.UTF_8));
                problems.addAll(loaded.problems());
                next = loaded.overrides();
                for (ChestTable table : List.copyOf(next.tables().values())) {
                    List<String> found = problems(table);
                    if (!found.isEmpty()) {
                        problems.add(table.id() + " : " + String.join(" ; ", found));
                    }
                }
            } catch (IOException | DataException e) {
                problems.add(FILE + " : " + e.getMessage());
                problems.add(FILE + " : " + setAside(file));
            }
        }
        current = next;
        registry.merge();
        for (String problem : problems) {
            ArcadiaDungeon.LOGGER.error("{} : {}", FILE, problem);
        }
        ArcadiaDungeon.LOGGER.info("loot_admin event=loaded tables={} removed={}", next.tables().size(),
                next.removed().size());
        return problems;
    }

    private static String setAside(Path file) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path copy = file.resolveSibling(FILE + ".illisible-" + stamp);
        try {
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            return "copie gardée dans " + copy.getFileName();
        } catch (IOException e) {
            return "copie impossible : " + e.getMessage();
        }
    }

    /** Écrit {@code next} puis le met en vigueur ; en cas d'échec, rien ne change. */
    public void save(MinecraftServer server, ChestTableOverrides next) throws IOException {
        Path file = path(server);
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(FILE + ".tmp");
        Files.writeString(temp, next.write(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        current = next;
        registry.merge();
    }

    /** Arrêt du serveur : réglages du monde oubliés. */
    public void clear() {
        current = new ChestTableOverrides();
        registry.merge();
    }
}
