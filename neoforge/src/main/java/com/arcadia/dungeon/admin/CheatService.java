package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.admin.AdminService.Result;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.talent.Talents;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.CheatAction;
import com.arcadia.dungeon.net.HubStates;
import com.arcadia.dungeon.net.Wire;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.talent.TalentStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Onglet Triche du menu d'administration : niveau et expérience d'une classe, pièces, points de talent, pièce
 * d'équipement d'une rareté choisie, quêtes menées au but ou oubliées, soin et recharge, classe changée, pour soi ou
 * un joueur en ligne. La permission et la fréquence sont vérifiées par {@link AdminService} ; ici, chaque valeur est
 * bornée, puis l'action est appliquée et journalisée (qui, quoi, sur qui), et le joueur visé reçoit ses états.
 */
final class CheatService {

    private final QuestService quests;

    CheatService(QuestService quests) {
        this.quests = quests;
    }

    /** Joueur en ligne (ou suivi par les tests), {@code null} sinon. */
    static ServerPlayer online(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        return player != null ? player : ArcadiaDungeon.runs().player(id);
    }

    /** Joueur visé : soi si {@code target} est vide. */
    static ServerPlayer target(ServerPlayer admin, String target) {
        if (target.isEmpty()) {
            return admin;
        }
        try {
            return online(admin.server, UUID.fromString(target));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** @param by nom de qui triche (journal) */
    Result apply(MinecraftServer server, String by, ServerPlayer target, CheatAction action) {
        RunManager runs = ArcadiaDungeon.runs();
        UUID id = target.getUUID();
        int amount = action.amount();
        String classId = action.classId().isEmpty()
                ? ProfileStore.get(server).get(id).selected().orElse("") : action.classId();
        boolean needsClass = action.kind() == CheatAction.LEVEL_SET || action.kind() == CheatAction.XP_ADD
                || action.kind() == CheatAction.TALENT_POINTS || action.kind() == CheatAction.TALENT_RESET
                || action.kind() == CheatAction.CLASS;
        if (needsClass && (classId.isEmpty() || runs.classes().get(classId).isEmpty())) {
            return Result.invalid(Problem.of("cheat_class_unknown", classId));
        }
        String detail;
        switch (action.kind()) {
            case CheatAction.LEVEL_SET -> {
                if (amount < 1 || amount > Levels.MAX_LEVEL) {
                    return Result.invalid(Problem.of("cheat_level_range", Levels.MAX_LEVEL));
                }
                ProfileStore.get(server).update(id, p -> p.withXp(classId, Levels.threshold(amount)));
                detail = classId + " lvl " + amount;
            }
            case CheatAction.XP_ADD -> {
                if (amount < 1 || amount > Levels.MAX_XP) {
                    return Result.invalid(Problem.of("cheat_xp_range", Levels.MAX_XP));
                }
                PlayerProgress after = ProfileStore.get(server).update(id, p -> p.addXp(classId, amount));
                detail = classId + " +" + amount + " xp (lvl " + after.level(classId) + ")";
            }
            case CheatAction.COINS_ADD, CheatAction.COINS_TAKE, CheatAction.COINS_SET -> {
                boolean set = action.kind() == CheatAction.COINS_SET;
                if (amount < (set ? 0 : 1) || amount > Economy.MAX_BALANCE) {
                    return Result.invalid(Problem.of("cheat_balance_range", set ? 0 : 1, Economy.MAX_BALANCE));
                }
                WalletStore wallets = WalletStore.get(server);
                Wallet wallet = wallets.wallet(id);
                long next = switch (action.kind()) {
                    case CheatAction.COINS_ADD -> (long) wallet.balance() + amount;
                    case CheatAction.COINS_TAKE -> (long) wallet.balance() - amount;
                    default -> amount;
                };
                int balance = (int) Math.max(0, Math.min(Economy.MAX_BALANCE, next));
                wallets.put(id, new Wallet(balance, wallet.purchases()));
                detail = balance + " coins";
            }
            case CheatAction.TALENT_POINTS -> {
                TalentStore store = TalentStore.get(server);
                int total = store.bonus(id, classId) + amount;
                if (amount < 1 || total > TalentStore.MAX_BONUS) {
                    return Result.invalid(Problem.of("cheat_talent_max", TalentStore.MAX_BONUS));
                }
                store.setBonus(id, classId, total);
                detail = classId + " +" + amount + " pts";
            }
            case CheatAction.TALENT_RESET -> {
                if (amount != 0) {
                    return Result.invalid(Problem.of("cheat_value_unexpected"));
                }
                TalentStore store = TalentStore.get(server);
                store.put(id, classId, Talents.reset());
                store.setBonus(id, classId, 0);
                detail = classId + " reset";
            }
            case CheatAction.GEAR -> {
                Result gear = gear(server, id, action.arg(), amount, classId);
                if (!gear.ok()) {
                    return gear;
                }
                detail = gear.message();
            }
            case CheatAction.QUESTS_COMPLETE -> {
                if (amount != 0) {
                    return Result.invalid(Problem.of("cheat_value_unexpected"));
                }
                detail = quests.finishAll(server, id) + " quests";
            }
            case CheatAction.QUESTS_RESET -> {
                if (amount != 0) {
                    return Result.invalid(Problem.of("cheat_value_unexpected"));
                }
                quests.resetLog(server, id);
                detail = "quests reset";
            }
            case CheatAction.HEAL -> {
                if (amount != 0) {
                    return Result.invalid(Problem.of("cheat_value_unexpected"));
                }
                heal(target);
                detail = "heal";
            }
            case CheatAction.CLASS -> {
                if (amount != 0) {
                    return Result.invalid(Problem.of("cheat_value_unexpected"));
                }
                RunAnswer answer = runs.selectClass(target, classId);
                if (!answer.ok()) {
                    return Result.invalid(Problem.of("cheat_class_refused", answer.name().toLowerCase(java.util.Locale.ROOT)));
                }
                detail = classId;
            }
            default -> {
                return Result.invalid(Problem.of("admin_cheat_unknown"));
            }
        }
        String who = target.getGameProfile().getName();
        com.arcadia.dungeon.archive.ChangeLog.note(com.arcadia.dungeon.archive.ChangeLog.CHEAT, who,
                String.valueOf(action.kind()), by, "", String.valueOf(detail));
        ArcadiaDungeon.LOGGER.info("admin event=cheat kind={} by={} target={} ({}) detail={}", action.kind(), by, who,
                id, detail);
        refresh(target);
        return new Result(Answer.OK, who + " · " + detail);
    }

    private static Result gear(MinecraftServer server, UUID id, String baseId, int rank, String classId) {
        Rarity rarity = Rarity.byOrdinal(rank);
        if (rarity == null) {
            return Result.invalid(Problem.of("cheat_rarity_unknown"));
        }
        GearBase base = ArcadiaDungeon.loot().bases().get(baseId).orElse(null);
        if (base == null) {
            return Result.invalid(Problem.of("cheat_gear_unknown", baseId));
        }
        if (base.classBound() && (classId.isEmpty() || ArcadiaDungeon.runs().classes().get(classId).isEmpty())) {
            return Result.invalid(Problem.of("cheat_class_required"));
        }
        int level = classId.isEmpty() ? 1 : ProfileStore.get(server).get(id).level(classId);
        long seed = GearStore.get(server).nextDraw(id) ^ id.getLeastSignificantBits();
        GearPiece piece = GearRoller.forge(base, rarity, level, classId, seed);
        Optional<GearPiece> stored = GearStore.get(server).change(id, bag -> bag.add(piece));
        if (stored.isEmpty()) {
            return new Result(Answer.FULL, Problem.of("cheat_bag_full"));
        }
        return new Result(Answer.OK, baseId + " " + rarity.id());
    }

    private static void heal(ServerPlayer target) {
        target.setHealth(target.getMaxHealth());
        target.getFoodData().setFoodLevel(20);
        target.getFoodData().setSaturation(20);
        target.clearFire();
        ArcadiaDungeon.skills().state(target.getUUID()).ifPresent(state -> {
            state.setEnergy(state.maxEnergy());
            state.resetCooldowns();
        });
    }

    /** États du joueur visé renvoyés : hub, talents, équipement. */
    private static void refresh(ServerPlayer target) {
        ArcadiaDungeon.net().send(target, HubStates.build(ArcadiaDungeon.runs(), target));
        ArcadiaDungeon.net().sendTalents(target);
        ArcadiaDungeon.net().sendGear(target);
    }

    /** Ce que l'onglet montre du joueur visé ({@code null} : soi). */
    static AdminState.CheatView view(ServerPlayer admin, UUID target) {
        MinecraftServer server = admin.server;
        ServerPlayer player = target == null ? admin : online(server, target);
        if (player == null) {
            // Joueur visé parti : l'onglet revient sur l'opérateur.
            player = admin;
        }
        UUID id = player.getUUID();
        PlayerProgress progress = ProfileStore.get(server).get(id);
        String active = progress.selected().orElse("");
        List<AdminState.ClassLevel> classes = new ArrayList<>();
        for (ResourceLocation key : ArcadiaDungeon.runs().classes().ids()) {
            ClassDefinition definition = ArcadiaDungeon.runs().classes().get(key).orElse(null);
            String name = key.toString();
            if (definition != null && classes.size() < Wire.MAX_LIST && name.length() <= Wire.MAX_TEXT) {
                classes.add(new AdminState.ClassLevel(name, progress.level(name)));
            }
        }
        classes.sort(java.util.Comparator.comparing(AdminState.ClassLevel::id));
        List<String> gear = new ArrayList<>();
        for (ResourceLocation key : ArcadiaDungeon.loot().bases().ids()) {
            if (gear.size() < Wire.MAX_LIST && key.toString().length() <= Wire.MAX_TEXT) {
                gear.add(key.toString());
            }
        }
        gear.sort(null);
        String name = player.getGameProfile().getName();
        int xp = Math.min(progress.xp(active), Levels.MAX_XP);
        return new AdminState.CheatView(id.toString(), name.length() > Wire.MAX_TEXT ? name.substring(0, 64) : name,
                active, active.isEmpty() ? 1 : progress.level(active), active.isEmpty() ? 0 : xp,
                WalletStore.get(server).wallet(id).balance(),
                active.isEmpty() ? 0 : TalentStore.get(server).bonus(id, active), classes, gear);
    }
}
