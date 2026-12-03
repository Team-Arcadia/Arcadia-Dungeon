package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que le combat sait d'une partie : ses mobs suivis par UUID, ses salles et son boss. Tout est
 * préparé au début pour que le tick n'alloue rien.
 */
final class CombatState {

    /** Salle fictive des renforts du boss : ils ne bloquent rien. */
    static final int REINFORCEMENT = -1;
    /** Salle fictive du boss. */
    static final int BOSS = -2;

    final RunInstance run;
    /** Marque les mobs de cette partie ; une marque inconnue désigne un reste d'ancienne partie. */
    final UUID token = UUID.randomUUID();
    /** Joueurs entrés et pas encore repartis. */
    final List<ServerPlayer> players = new ArrayList<>();
    /** Mobs suivis par UUID, hors boss. */
    final Map<UUID, Tracked> mobs = new HashMap<>();
    /** Mobs encore présents par salle de combat. */
    final Map<Integer, Integer> alive = new HashMap<>();
    /** Mobs de salle encore à poser, quelques-uns par tick. */
    final SpawnQueue queue = new SpawnQueue();
    /** Mobs retirés à la fermeture (journal). */
    int removed;

    int[] combatRooms = new int[0];
    BoundingBox[] combatBoxes = new BoundingBox[0];
    int bossRoom = -1;
    BoundingBox bossBox;
    BlockPos bossSpawn;

    /** Boss en place, ou {@code null}. */
    Tracked boss;
    int bossFailures;
    /** Retraits sans mort déjà compensés. */
    int bossReplacements;
    ServerBossEvent bossBar;
    /** Part de vie gardée quand le boss doit être remis en place. */
    float bossHealthFraction = 1;
    /** Apparition du boss déjà annoncée aux clients (pas à chaque remplacement). */
    boolean bossAnnounced;
    /** Ticks restants avant la prochaine alerte de coup lourd. */
    int bossTelegraphCooldown;
    /** Ticks restants de la grâce d'intro : le boss reste sans IA pendant la caméra d'intro des clients. */
    int bossGraceTicks;
    /** Introduction mise en scène en cours : boss invulnérable, joueurs protégés, barre cachée jusqu'à la fin. */
    boolean bossStaged;
    int ticks;

    /**
     * Un mob suivi. La référence sert seulement à lire la raison du retrait une fois que l'UUID ne
     * résout plus rien.
     *
     * @param room index de pièce, {@link #REINFORCEMENT} ou {@link #BOSS}
     */
    record Tracked(UUID id, int room, Mob mob) {}

    CombatState(RunInstance run) {
        this.run = run;
    }
}
