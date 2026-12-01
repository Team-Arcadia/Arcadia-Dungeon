package com.arcadia.dungeon.sanctuary;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.sanctuary.SanctuaryLayout;
import com.arcadia.dungeon.core.dialogue.DialogueAction;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.dialogue.DialogueService;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.economy.EconomyService;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.HubStates;
import com.arcadia.dungeon.net.NetServer;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.ReturnPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import java.util.Optional;
import java.util.UUID;

/**
 * Le lieu central : pose de la structure générée et de ses personnages, interactions (chaque personnage ouvre l'écran
 * de son rôle), envoi au lieu central. Un seul lieu par monde ; le poser ailleurs retire les personnages de l'ancien.
 */
public final class SanctuaryService {

    public static final ResourceLocation LAYOUT = ArcadiaDungeon.id("hall");
    /** Place réservée dans la dimension des donjons, loin des instances (alignées sur z = 0). */
    public static final BlockPos DIMENSION_ORIGIN = new BlockPos(0, 64, -4096);
    /** Au plus une interaction par joueur tous les 10 ticks. */
    public static final int INTERACT_INTERVAL = 10;
    /** Effet du salut d'un personnage ; sa phase est le rôle. */
    public static final String GREET_FX = ArcadiaDungeon.MOD_ID + ":npc_greet";
    private static final double FX_RANGE = 32;
    /**
     * Version des blocs du lieu (structure générée) : un lieu posé par une version plus ancienne se reconstruit à sa
     * place par {@code /arcadia_dungeon sanctuary rebuild}. 2 : DA enrichie (machinerie, stands, place des maillages).
     */
    public static final int HALL_VERSION = 2;

    /** Sort d'une pose. */
    public enum Placed {
        OK, NO_LAYOUT, NO_STRUCTURE, NO_DIMENSION, NONE;

        public boolean ok() {
            return this == OK;
        }
    }

    private final RunManager runs;
    private final DataRegistry<SanctuaryLayout> layouts;
    private final RateLimiter interactions = new RateLimiter(INTERACT_INTERVAL);
    /** Poses en cours dans la file commune. */
    private int pending;
    private NetServer net;
    private EconomyService economy;
    private DialogueService dialogues;

    public SanctuaryService(RunManager runs, DataRegistry<SanctuaryLayout> layouts) {
        this.runs = runs;
        this.layouts = layouts;
    }

    public void use(NetServer net, EconomyService economy) {
        this.net = net;
        this.economy = economy;
    }

    public DataRegistry<SanctuaryLayout> layouts() {
        return layouts;
    }

    public Optional<SanctuaryLayout> layout() {
        return layouts.get(LAYOUT);
    }

    // ---------------------------------------------------------------- pose

    /** Origine qui met l'arrivée du lieu sur ce bloc (le sol du lieu remplace le bloc dessous). */
    public Optional<BlockPos> originFor(BlockPos feet) {
        return layout().map(layout -> feet.offset(-(int) Math.floor(layout.arrival().x()),
                -(int) Math.floor(layout.arrival().y()), -(int) Math.floor(layout.arrival().z())));
    }

    /** Vrai tant qu'une pose du lieu avance dans la file commune (blocs puis personnages). */
    public boolean placing() {
        return pending > 0;
    }

    /** Pose le lieu dans la dimension des donjons, à sa place réservée. */
    public Placed placeInDungeonDimension(net.minecraft.server.MinecraftServer server) {
        ServerLevel level = server.getLevel(DungeonDimension.KEY);
        return level == null ? Placed.NO_DIMENSION : place(level, DIMENSION_ORIGIN);
    }

    /** Pose la structure à {@code origin} (coin nord-ouest du bas) et ses personnages ; enregistre le lieu. */
    public Placed place(ServerLevel level, BlockPos origin) {
        SanctuaryLayout layout = layout().orElse(null);
        if (layout == null) {
            return Placed.NO_LAYOUT;
        }
        Optional<StructureTemplate> template = level.getStructureManager().get(ResourceLocation.parse(layout.structure()));
        if (template.isEmpty()) {
            return Placed.NO_STRUCTURE;
        }
        SanctuaryStore store = SanctuaryStore.get(level.getServer());
        SanctuaryStore.Site previous = store.site();
        if (previous != null) {
            ServerLevel old = level.getServer().getLevel(previous.dimension());
            if (old != null) {
                removeNpcs(old, previous.bounds());
            }
        }
        int[] size = layout.size();
        BoundingBox bounds = new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + size[0] - 1, origin.getY() + size[1] - 1, origin.getZ() + size[2] - 1);
        removeNpcs(level, bounds);
        // Nouvelle pose : les personnages des poses précédentes encore hors chargement se retireront au chargement.
        SanctuaryLayout.Point arrival = layout.arrival();
        store.set(new SanctuaryStore.Site(level.dimension(), bounds, origin.getX() + arrival.x(),
                origin.getY() + arrival.y(), origin.getZ() + arrival.z(), arrival.yaw()));
        store.hallVersion(HALL_VERSION);
        // Pose étalée dans le budget commun ; les personnages arrivent à la fin, seulement pour la dernière pose
        // demandée (deux poses de suite ne doublent rien).
        long stamp = store.stamp();
        pending++;
        new com.arcadia.dungeon.world.TemplateWork(level, template.get(), origin, new StructurePlaceSettings(),
                level.getRandom(), bounds.inflatedBy(1), null, () -> {
                    pending--;
                    if (SanctuaryStore.get(level.getServer()).stamp() != stamp) {
                        return;
                    }
                    removeNpcs(level, bounds);
                    for (SanctuaryLayout.Npc npc : layout.npcs()) {
                        spawn(level, origin, npc, stamp);
                    }
                    ArcadiaDungeon.LOGGER.info("Lieu central posé : dimension={} origine={}",
                            level.dimension().location(), origin);
                }, error -> pending--).submit();
        return Placed.OK;
    }

    /**
     * Reconstruit le lieu posé à sa place (mêmes origine et dimension) avec la structure actuelle : les blocs du lieu
     * sont remplacés, ses personnages retirés puis reposés (jamais en double : les anciens encore hors chargement se
     * retirent d'eux-mêmes au chargement, leur pose étant périmée).
     */
    public Placed rebuild(net.minecraft.server.MinecraftServer server) {
        SanctuaryStore.Site site = SanctuaryStore.get(server).site();
        if (site == null) {
            return Placed.NONE;
        }
        ServerLevel level = server.getLevel(site.dimension());
        if (level == null) {
            return Placed.NO_DIMENSION;
        }
        BoundingBox b = site.bounds();
        return place(level, new BlockPos(b.minX(), b.minY(), b.minZ()));
    }

    /** Vrai si le lieu posé date d'une version plus ancienne des blocs (à reconstruire). */
    public static boolean outdated(net.minecraft.server.MinecraftServer server) {
        SanctuaryStore store = SanctuaryStore.get(server);
        return store.site() != null && store.hallVersion() < HALL_VERSION;
    }

    private static void spawn(ServerLevel level, BlockPos origin, SanctuaryLayout.Npc npc, long stamp) {
        EntityType<SanctuaryNpc> type = ModEntities.npc(npc.role());
        SanctuaryNpc entity = type.create(level);
        if (entity == null) {
            ArcadiaDungeon.LOGGER.error("Personnage {} non créé", npc.role().id());
            return;
        }
        SanctuaryLayout.Point at = npc.at();
        entity.moveTo(origin.getX() + at.x(), origin.getY() + at.y(), origin.getZ() + at.z(), at.yaw(), 0);
        entity.setYBodyRot(at.yaw());
        entity.setYHeadRot(at.yaw());
        entity.placedBy(stamp);
        if (!level.addFreshEntity(entity)) {
            ArcadiaDungeon.LOGGER.error("Personnage {} refusé par le monde", npc.role().id());
        }
    }

    private static void removeNpcs(ServerLevel level, BoundingBox bounds) {
        AABB box = AABB.of(bounds).inflate(1);
        for (NpcRole role : NpcRole.values()) {
            level.getEntities(ModEntities.npc(role), box, npc -> true).forEach(npc -> npc.discard());
        }
    }

    // ---------------------------------------------------------------- joueurs

    /** Branche les dialogues : un clic sur un personnage ouvre son dialogue avant l'écran de son rôle. */
    public void useDialogues(DialogueService dialogues) {
        this.dialogues = dialogues;
    }

    /**
     * Un joueur parle à un personnage : son dialogue s'ouvre ({@code dungeon_dialogue/<rôle>.json}), ou directement
     * l'écran de son rôle en se baissant, pour un habitué qui a choisi « aller droit au but », ou sans dialogue. Faux
     * si la demande est refusée (trop rapprochée, en partie).
     */
    public boolean interact(ServerPlayer player, SanctuaryNpc npc) {
        return interact(player, npc, player.isShiftKeyDown());
    }

    public boolean interact(ServerPlayer player, SanctuaryNpc npc, boolean direct) {
        if (net == null || !interactions.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            return false;
        }
        if (runs.isInside(player)) {
            player.displayClientMessage(Component.translatable(ArcadiaDungeon.MOD_ID + ".sanctuary.in_run"), true);
            return false;
        }
        ResourceLocation tree = ArcadiaDungeon.id(npc.role().id());
        DialogueStore memory = DialogueStore.get(player.server);
        boolean straight = direct || dialogues == null || !dialogues.has(tree)
                || memory.direct(player.getUUID()) && memory.visited(player.getUUID(), tree.toString());
        if (straight || !dialogues.open(player, tree, npc)) {
            openScreen(player, role(npc.role()));
        }
        SkillFx fx = new SkillFx(GREET_FX, npc.role().ordinal(), npc.getX(), npc.getY(), npc.getZ(), npc.getYRot(),
                npc.getUUID().getLeastSignificantBits() ^ player.server.getTickCount(), npc.getUUID(),
                npc.level().getGameTime());
        net.send(player, fx);
        for (ServerPlayer near : player.serverLevel().players()) {
            if (near != player && near.distanceToSqr(npc) <= FX_RANGE * FX_RANGE) {
                net.send(near, fx);
            }
        }
        return true;
    }

    private static DialogueAction.Screen role(NpcRole role) {
        return switch (role) {
            case DUNGEON_MASTER -> DialogueAction.Screen.DUNGEONS;
            case CLASS_MASTER -> DialogueAction.Screen.CLASSES;
            case MERCHANT -> DialogueAction.Screen.MERCHANT;
        };
    }

    /** Ouvre un écran chez le joueur (personnage ou choix de dialogue) ; faux en partie ou sans réseau. */
    public boolean openScreen(ServerPlayer player, DialogueAction.Screen screen) {
        if (net == null || runs.isInside(player)) {
            return false;
        }
        switch (screen) {
            case DUNGEONS -> net.send(player, HubStates.build(runs, player, HubState.OPEN_DUNGEONS));
            case CLASSES, TALENTS -> {
                net.sendTalents(player);
                net.send(player, HubStates.build(runs, player,
                        screen == DialogueAction.Screen.CLASSES ? HubState.OPEN_CLASSES : HubState.OPEN_TALENTS));
            }
            case MERCHANT -> {
                net.sendGear(player);
                if (economy == null) {
                    return false;
                }
                net.send(player, economy.state(player, true));
            }
            case QUESTS -> {
                ArcadiaDungeon.quests().send(player, com.arcadia.dungeon.net.QuestState.NONE, -1);
                net.send(player, HubStates.build(runs, player, HubState.OPEN_QUESTS));
            }
        }
        return true;
    }

    /** Envoie le joueur au lieu central ; mémorise d'où il vient s'il change de monde pour la dimension des donjons. */
    public boolean sendTo(ServerPlayer player) {
        SanctuaryStore.Site site = SanctuaryStore.get(player.server).site();
        ServerLevel level = site == null ? null : player.server.getLevel(site.dimension());
        if (level == null) {
            return false;
        }
        if (level.dimension() == DungeonDimension.KEY) {
            ReturnPoint.remember(player);
        }
        player.teleportTo(level, site.x(), site.y(), site.z(), site.yaw(), 0);
        return true;
    }

    public void forget(UUID player) {
        interactions.forget(player);
    }

    public void clear() {
        pending = 0;
        interactions.clear();
    }
}
