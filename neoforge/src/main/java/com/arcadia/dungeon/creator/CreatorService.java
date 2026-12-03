package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.creator.CreatorAssembly;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.net.Wire;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Créateur de donjons, côté serveur : plan d'un réglage, partie test, enregistrement d'un donjon créé (jouable, montré
 * par le maître des donjons). Opérateurs seuls, vérifié à chaque action ; réglages relus et bornés.
 */
public final class CreatorService {

    public static final int PERMISSION = 2;
    /** Kit proposé d'abord. */
    static final String DEFAULT_KIT = "arcadia_dungeon:sanctum";

    private final RunManager runs;
    private final KitRegistry kits;
    private final DataRegistry<DungeonDefinition> dungeons;
    private final DataRegistry<DungeonLoot> loot;
    private final DataRegistry<CreatedDungeon> packCreated;
    private final CreatorStore store = new CreatorStore();
    private final CreatorTests tests;
    /** Aperçus : un tous les {@value #PREVIEW_INTERVAL} ticks ; un aperçu identique vient du cache des plans. */
    public static final int PREVIEW_INTERVAL = 10;
    private final RateLimiter previews = new RateLimiter(PREVIEW_INTERVAL);
    private final RateLimiter actions = new RateLimiter(10);
    private Predicate<ServerPlayer> mayCreate = player -> player.hasPermissions(PERMISSION);
    private BiConsumer<ServerPlayer, CustomPacketPayload> sender = PacketDistributor::sendToPlayer;

    public CreatorService(RunManager runs, KitRegistry kits, DataRegistry<DungeonDefinition> dungeons,
                          DataRegistry<DungeonLoot> loot, DataRegistry<CreatedDungeon> packCreated) {
        this.runs = runs;
        this.kits = kits;
        this.dungeons = dungeons;
        this.loot = loot;
        this.packCreated = packCreated;
        packCreated.onLoad(() -> {
            dungeons.merge();
            loot.merge();
        });
        this.tests = new CreatorTests(runs, loot::merge);
        dungeons.addLayer(this::withCreated);
        loot.addLayer(this::withCreatedLoot);
        runs.addListener(tests);
    }

    public CreatorStore store() {
        return store;
    }

    /** Pour les tests : qui peut créer (opérateurs par défaut). */
    public void mayCreate(Predicate<ServerPlayer> value) {
        mayCreate = value == null ? player -> player.hasPermissions(PERMISSION) : value;
    }

    /** Pour les tests : où vont les messages (réseau par défaut). */
    public void useSender(BiConsumer<ServerPlayer, CustomPacketPayload> value) {
        sender = value == null ? PacketDistributor::sendToPlayer : value;
    }

    public boolean testing(UUID player) {
        return tests.testing(player);
    }

    // ---------------------------------------------------------------- cycle de vie

    public void start(MinecraftServer server) {
        store.load(server);
        CreatorLayouts.clear();
        CreatorPlans.clearCache();
        store.all().values().forEach(d -> CreatorLayouts.put(d.id(), d.spec()));
        dungeons.merge();
        loot.merge();
    }

    public void stop() {
        tests.clear();
        store.clear();
        CreatorLayouts.clear();
        CreatorPlans.clearCache();
        previews.clear();
        actions.clear();
        dungeons.merge();
        loot.merge();
    }

    public void onLogout(UUID player) {
        tests.onLogout(player);
        previews.forget(player);
        actions.forget(player);
    }

    // ---------------------------------------------------------------- actions

    /** @return la réponse envoyée ({@link CreatorPlan#REFUSED} sans envoi pour un non-opérateur ou trop tôt) */
    public int onAction(ServerPlayer player, CreatorAction action) {
        // Limiteur d'abord (coût constant), puis permission : un refus ne renvoie rien et n'écrit rien.
        boolean light = action.op() == CreatorAction.OPEN || action.op() == CreatorAction.PREVIEW;
        long now = player.server.getTickCount();
        if (!(light ? previews : actions).tryAcquire(player.getUUID(), now)) {
            return CreatorPlan.REFUSED;
        }
        if (!mayCreate.test(player)) {
            return CreatorPlan.REFUSED;
        }
        CreatorSpec spec = normalize(action.spec());
        String template = template(action.template(), spec.kit());
        return switch (action.op()) {
            case CreatorAction.TEST -> test(player, spec, template, action.nearby());
            case CreatorAction.BACK -> {
                String refused = tests.back(player);
                yield reply(player, refused == null ? CreatorPlan.BACK : CreatorPlan.REFUSED,
                        refused == null ? "arcadia_dungeon.creator.back_done" : refused, spec, action.name(),
                        template, false, -1);
            }
            case CreatorAction.SAVE -> save(player, spec, action.name(), template);
            case CreatorAction.DELETE -> delete(player, spec, action.name(), template);
            case CreatorAction.LOAD -> load(player, spec, action.name(), template);
            default -> reply(player, CreatorPlan.OK, "", spec, action.name(), template, false, action.door());
        };
    }

    /** Commande {@code /arcadia_dungeon creator} : ouvre l'écran du Créateur chez le client. */
    public int open(ServerPlayer player) {
        if (!mayCreate.test(player)) {
            return CreatorPlan.REFUSED;
        }
        CreatorSpec spec = normalize(CreatorSpec.of("", 0));
        return reply(player, CreatorPlan.OPEN_SCREEN, "", spec, "", template("", spec.kit()), false, -1);
    }

    /** Commande {@code /arcadia_dungeon creator back}. */
    public String back(ServerPlayer player) {
        return mayCreate.test(player) ? tests.back(player) : "arcadia_dungeon.creator.not_operator";
    }

    private int test(ServerPlayer player, CreatorSpec spec, String template, boolean nearby) {
        Optional<DungeonDefinition> model = dungeons.get(template);
        String refused = model.isEmpty() ? "arcadia_dungeon.creator.no_template" : playable(player.server, spec);
        if (refused == null) {
            long seed = spec.mode() == CreatorSpec.Mode.RANDOM ? player.getRandom().nextLong() : spec.seed();
            refused = tests.start(player, model.get(), spec, seed, nearby);
        }
        return reply(player, refused == null ? CreatorPlan.TEST_STARTED : CreatorPlan.REFUSED,
                refused == null ? "arcadia_dungeon.creator.test_started" : refused, spec, "", template, false, -1);
    }

    private int save(ServerPlayer player, CreatorSpec spec, String name, String template) {
        String problem = CreatedDungeon.nameProblem(name);
        String id = problem == null ? CreatedDungeon.idFor(name) : "";
        if (problem == null && dungeons.get(template).isEmpty()) {
            problem = "arcadia_dungeon.creator.no_template";
        }
        if (problem == null && !store.all().containsKey(id) && store.all().size() >= CreatorStore.MAX_DUNGEONS) {
            problem = "arcadia_dungeon.creator.too_many";
        }
        if (problem == null && dungeons.baseIds().contains(ResourceLocation.parse(id))) {
            problem = "arcadia_dungeon.creator.taken";
        }
        if (problem == null) {
            problem = playable(player.server, spec);
        }
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.CREATED, id);
        if (problem == null && !store.put(player.server, new CreatedDungeon(id, name.strip(), template, spec))) {
            problem = "arcadia_dungeon.creator.write_failed";
        }
        if (problem != null) {
            return reply(player, CreatorPlan.REFUSED, problem, spec, name, template, false, -1);
        }
        CreatorLayouts.put(id, spec);
        dungeons.merge();
        loot.merge();
        pending.done(player.server, player.getGameProfile().getName(), "save");
        ArcadiaDungeon.LOGGER.info("Créateur : donjon {} enregistré par {}", id, player.getGameProfile().getName());
        return reply(player, CreatorPlan.SAVED, "arcadia_dungeon.creator.saved", spec, name, template, false, -1);
    }

    private int delete(ServerPlayer player, CreatorSpec spec, String name, String template) {
        String id = CreatedDungeon.idFor(name);
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.CREATED, id);
        if (id.isEmpty() || !store.remove(player.server, id)) {
            return reply(player, CreatorPlan.REFUSED, "arcadia_dungeon.creator.unknown", spec, name, template, false, -1);
        }
        CreatorLayouts.remove(id);
        dungeons.merge();
        loot.merge();
        pending.done(player.server, player.getGameProfile().getName(), "delete");
        return reply(player, CreatorPlan.DELETED, "arcadia_dungeon.creator.deleted", spec, "", template, false, -1);
    }

    private int load(ServerPlayer player, CreatorSpec spec, String name, String template) {
        CreatedDungeon dungeon = store.all().get(CreatedDungeon.idFor(name));
        if (dungeon == null) {
            return reply(player, CreatorPlan.REFUSED, "arcadia_dungeon.creator.unknown", spec, name, template, false, -1);
        }
        return reply(player, CreatorPlan.OK, "", normalize(dungeon.spec()), dungeon.name(), dungeon.template(), true, -1);
    }

    /**
     * Met un donjon créé dans l'état voulu (import, annulation) : {@code dungeon} null le retire. Mêmes contrôles que
     * l'enregistrement (nom, modèle, limite, plan jouable). {@code null} si fait, sinon la raison.
     */
    public String setCreated(MinecraftServer server, String id, CreatedDungeon dungeon, String by, String action) {
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(
                com.arcadia.dungeon.archive.ChangeLog.CREATED, id);
        if (dungeon == null) {
            if (!store.all().containsKey(id)) {
                return null;
            }
            if (!store.remove(server, id)) {
                return "arcadia_dungeon.creator.write_failed";
            }
            CreatorLayouts.remove(id);
        } else {
            String problem = CreatedDungeon.nameProblem(dungeon.name());
            if (problem == null && (!id.equals(dungeon.id()) || !id.startsWith(CreatedDungeon.PREFIX))) {
                problem = Problem.of("creator_id_invalid", id);
            }
            if (problem == null && dungeons.get(dungeon.template()).isEmpty()) {
                problem = "arcadia_dungeon.creator.no_template";
            }
            if (problem == null && !store.all().containsKey(id) && store.all().size() >= CreatorStore.MAX_DUNGEONS) {
                problem = "arcadia_dungeon.creator.too_many";
            }
            if (problem == null && dungeons.baseIds().contains(ResourceLocation.parse(id))) {
                problem = "arcadia_dungeon.creator.taken";
            }
            CreatorSpec spec = problem == null ? normalize(dungeon.spec()) : null;
            if (problem == null) {
                problem = playable(server, spec);
            }
            if (problem == null && !store.put(server, new CreatedDungeon(id, dungeon.name().strip(),
                    dungeon.template(), spec))) {
                problem = "arcadia_dungeon.creator.write_failed";
            }
            if (problem != null) {
                // Rapport d'import ou d'annulation : une clé reste telle quelle, un refus codé devient une phrase.
                return problem.startsWith("arcadia_dungeon.") ? problem
                        : com.arcadia.dungeon.model.Problems.list(problem).getString();
            }
            CreatorLayouts.put(id, spec);
        }
        dungeons.merge();
        loot.merge();
        pending.done(server, by, action);
        return null;
    }

    /** Plan jouable : réglages relus, plan obtenu, structures présentes. {@code null} si oui, sinon la raison. */
    private String playable(MinecraftServer server, CreatorSpec spec) {
        Optional<Kit> kit = kit(spec.kit());
        if (kit.isEmpty()) {
            return "arcadia_dungeon.creator.no_kit";
        }
        try {
            Layout layout = CreatorAssembly.layout(kit.get(), spec, spec.seed());
            PreparedDungeon.prepare(server.getStructureManager(), layout);
            return null;
        } catch (GenerationException | IllegalStateException e) {
            return e.getMessage();
        }
    }

    // ---------------------------------------------------------------- état envoyé

    private int reply(ServerPlayer player, int answer, String message, CreatorSpec spec, String name, String template,
                      boolean loaded, int door) {
        List<String> kitIds = kits.ids().stream().map(ResourceLocation::toString).sorted().limit(Wire.MAX_LIST).toList();
        List<String> templates = dungeons.baseIds().stream().map(ResourceLocation::toString).sorted()
                .limit(Wire.MAX_LIST).toList();
        List<CreatorPlan.Saved> saved = new ArrayList<>();
        for (CreatedDungeon d : store.list()) {
            if (saved.size() < Wire.MAX_LIST) {
                saved.add(new CreatorPlan.Saved(d.id(), clip(d.name())));
            }
        }
        CreatorPlans.Plan plan = kit(spec.kit()).map(k -> CreatorPlans.plan(k, spec, door))
                .orElse(new CreatorPlans.Plan(List.of(), false, spec.seed(), List.of(), List.of(), -1, List.of(),
                        List.of(), "arcadia_dungeon.creator.no_kit"));
        String shown = message.isEmpty() ? plan.problem() : message;
        sender.accept(player, new CreatorPlan(answer, clip512(shown), kitIds, templates, saved, plan.pieces(), spec,
                clip(name), template, loaded, plan.valid(), plan.seed(), plan.rooms(), plan.doors(), plan.door(),
                plan.choices(), plan.icons(), tests.testing(player.getUUID())));
        return answer;
    }

    /** Réglages relus : kit connu (sinon celui par défaut), pièces imposées vidées si absentes du kit. */
    CreatorSpec normalize(CreatorSpec spec) {
        String kit = spec.kit();
        if (kit(kit).isEmpty()) {
            kit = kit(DEFAULT_KIT).isPresent() ? DEFAULT_KIT
                    : kits.ids().stream().map(ResourceLocation::toString).sorted().findFirst().orElse("");
        }
        return new CreatorSpec(kit, spec.mode(), spec.seed(), spec.minPieces(), spec.maxPieces(), spec.bossDepth(),
                spec.startPiece(), spec.bossPiece(), spec.steps());
    }

    /** Modèle demandé s'il existe (hors donjons créés), sinon un donjon du même kit, sinon le premier. */
    String template(String wanted, String kit) {
        if (!wanted.isEmpty() && dungeons.base(wanted).isPresent()) {
            return wanted;
        }
        String first = "";
        for (ResourceLocation id : dungeons.baseIds()) {
            DungeonDefinition d = dungeons.base(id.toString()).orElseThrow();
            if (d.kit().equals(kit)) {
                return d.id();
            }
            if (first.isEmpty()) {
                first = d.id();
            }
        }
        return first;
    }

    private Optional<Kit> kit(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty() : kits.get(location);
    }

    // ---------------------------------------------------------------- couches des registres

    /** Donjons créés du monde, puis ceux des datapacks (le monde passe devant). */
    private List<CreatedDungeon> created() {
        List<CreatedDungeon> all = new ArrayList<>(store.all().values());
        for (CreatedDungeon d : packCreated.all()) {
            if (!store.all().containsKey(d.id())) {
                all.add(d);
                CreatorLayouts.put(d.id(), d.spec());
            }
        }
        return all;
    }

    private Map<ResourceLocation, DungeonDefinition> withCreated(Map<ResourceLocation, DungeonDefinition> entries) {
        for (CreatedDungeon d : created()) {
            ResourceLocation id = ResourceLocation.tryParse(d.id());
            ResourceLocation template = ResourceLocation.tryParse(d.template());
            DungeonDefinition model = template == null ? null : entries.get(template);
            if (id == null || model == null || entries.containsKey(id)) {
                continue;
            }
            try {
                entries.put(id, CreatorTests.copy(model, d.id(), d.name(), d.spec().kit(), null));
            } catch (RuntimeException e) {
                ArcadiaDungeon.LOGGER.error("Créateur : donjon {} écarté ({})", d.id(), e.getMessage());
            }
        }
        return entries;
    }

    private Map<ResourceLocation, DungeonLoot> withCreatedLoot(Map<ResourceLocation, DungeonLoot> entries) {
        Map<String, String> templates = new java.util.HashMap<>(tests.templates());
        created().forEach(d -> templates.put(d.id(), d.template()));
        templates.forEach((id, template) -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            ResourceLocation from = ResourceLocation.tryParse(template);
            DungeonLoot table = from == null ? null : entries.get(from);
            if (key != null && table != null && !entries.containsKey(key)) {
                entries.put(key, table);
            }
        });
        return entries;
    }

    private static String clip(String text) {
        return text.length() > Wire.MAX_TEXT ? text.substring(0, Wire.MAX_TEXT) : text;
    }

    private static String clip512(String text) {
        return text.length() > 500 ? text.substring(0, 500) : text;
    }
}
