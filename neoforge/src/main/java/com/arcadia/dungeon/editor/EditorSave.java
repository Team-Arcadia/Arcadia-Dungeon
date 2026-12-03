package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.Doors;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.KitManifest;
import com.arcadia.dungeon.core.kit.KitParser;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.kit.KitRegistry;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Validation et enregistrement d'une pièce de l'éditeur, extraits d'{@link EditorService} : contrôle des
 * marqueurs, du kit et des portes, écriture du datapack du monde.
 */
final class EditorSave {

    private EditorSave() {
    }

    /** Raisons pour lesquelles la pièce ne s'enregistrerait pas : marqueurs, kit, portes. Vide si valide. */
    static List<String> problems(KitRegistry kits, EditorSession session) {
        PieceDefinition piece = session.piece();
        List<String> problems = new ArrayList<>(MarkerValidator.problems(piece.id(), session.markers(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()));
        Optional<JsonObject> source = kits.source(session.kit());
        if (source.isEmpty()) {
            problems.add(Problem.of("editor_manifest_missing", session.kit()));
        } else {
            try {
                KitManifest.withMarkers(source.get(), piece.id(), session.markers());
            } catch (KitException e) {
                for (String part : e.getMessage().split(" ; ")) {
                    if (!problems.contains(part)) {
                        problems.add(part);
                    }
                }
            }
        }
        problems.addAll(doorProblems(session));
        return problems;
    }

    /** Chaque sortie doit garder son ouverture libre (contrat des portes). */
    static List<String> doorProblems(EditorSession session) {
        List<String> problems = new ArrayList<>();
        ServerLevel level = session.level();
        for (Exit exit : session.piece().exits()) {
            for (BlockPoint local : Doors.opening(exit)) {
                BlockPos pos = session.world(local);
                BlockState state = level.getBlockState(pos);
                if (!state.getCollisionShape(level, pos).isEmpty()) {
                    problems.add(session.piece().id() + " : " + Problem.of("editor_door_blocked", side(exit.side()),
                            exit.cell().x() + ", " + exit.cell().y() + ", " + exit.cell().z(),
                            local.x() + ", " + local.y() + ", " + local.z(),
                            BuiltInRegistries.BLOCK.getKey(state.getBlock())));
                    break;
                }
            }
        }
        return problems;
    }

    /**
     * Lit les blocs de la pièce, vérifie tout, écrit la structure et le manifeste (version + 1) dans le
     * datapack du monde, puis remplace le kit chargé : la génération suivante s'en sert.
     *
     * @param exportSources en développement seulement : écrit aussi dans {@code neoforge/src/main/resources}
     */
    static EditorService.Result save(KitRegistry kits, Function<MinecraftServer, Path> packRoot,
                                     boolean installTemplates, ServerPlayer player, EditorSession session,
                                     boolean exportSources) {
        List<String> problems = problems(kits, session);
        if (!problems.isEmpty()) {
            return new EditorService.Result(EditorAnswer.SAVE_REFUSED, String.join(" ; ", problems.subList(0, Math.min(3, problems.size())))
                    + (problems.size() > 3 ? " ; +" + (problems.size() - 3) : ""));
        }
        PieceDefinition piece = session.piece();
        JsonObject manifest;
        Kit kit;
        try {
            manifest = KitManifest.withMarkers(kits.source(session.kit()).orElseThrow(), piece.id(), session.markers());
            kit = KitParser.parse(manifest.toString());
        } catch (KitException e) {
            return new EditorService.Result(EditorAnswer.SAVE_REFUSED, e.getMessage());
        }
        ResourceLocation structure = ResourceLocation.parse(piece.structure());
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(session.level(), session.origin(),
                new Vec3i(piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()), false, Blocks.STRUCTURE_VOID);
        CompoundTag nbt = template.save(new CompoundTag());
        MinecraftServer server = session.level().getServer();
        Path pack = packRoot.apply(server);
        try {
            KitPack.write(pack, session.kit(), manifest, structure, nbt);
            if (exportSources && !FMLEnvironment.production) {
                Path sources = FMLPaths.GAMEDIR.get().resolve("../../neoforge/src/main/resources").normalize();
                if (Files.isDirectory(sources)) {
                    KitPack.writeSources(sources, session.kit(), manifest, structure, nbt);
                }
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("Éditeur : écriture de {} impossible dans {}", session.kit(), pack, e);
            return new EditorService.Result(EditorAnswer.SAVE_FAILED, e.getMessage());
        }
        if (installTemplates) {
            server.getStructureManager().getOrCreate(structure).load(BuiltInRegistries.BLOCK.asLookup(), nbt);
        }
        kits.replace(session.kit(), kit, manifest);
        session.saved(kit.piece(piece.id()), kit.version());
        session.clean();
        com.arcadia.dungeon.archive.ChangeLog.note(com.arcadia.dungeon.archive.ChangeLog.PIECE,
                session.kit() + " " + piece.id(), "save", player.getScoreboardName(), "",
                Problem.of("editor_version", kit.version()));
        ArcadiaDungeon.LOGGER.info("Éditeur : {} enregistre {} {} (version {}) dans {}", player.getScoreboardName(),
                session.kit(), piece.id(), kit.version(), pack);
        return new EditorService.Result(EditorAnswer.SAVED, Problem.of("editor_version", kit.version()));
    }

    private static String side(Side side) {
        return side.name().toLowerCase(Locale.ROOT);
    }
}
