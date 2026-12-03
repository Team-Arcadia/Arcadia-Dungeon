package com.arcadia.dungeon.client;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.net.CommandResult;
import com.arcadia.dungeon.net.GuardNotice;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Réponses structurées du serveur gardées côté client : résultats des commandes du mod ({@link CommandResult}) et
 * messages d'éditeur ignorés ({@link GuardNotice}). L'Atelier et le MCP les lisent ici, numérotés, au lieu de
 * deviner un refus à la couleur du chat. Au plus {@value #KEPT} de chaque ; accès synchronisé (thread client et
 * threads du MCP).
 */
public final class ServerReplies {
    static final int KEPT = 32;

    /** Une réponse reçue : {@code seq} croît à chaque réception. */
    public record Command(long seq, boolean ok, String code, List<String> args) {
        /** Texte dans la langue du client. */
        public String text() {
            return I18n.get(code, args.toArray());
        }
    }

    public record Guard(long seq, String channel, String code) {
        public String text() {
            return I18n.get(ArcadiaDungeon.MOD_ID + ".guard." + code, channel);
        }
    }

    private static final ArrayDeque<Command> COMMANDS = new ArrayDeque<>();
    private static final ArrayDeque<Guard> GUARDS = new ArrayDeque<>();
    private static long seq;

    private ServerReplies() {}

    static void command(CommandResult result) {
        synchronized (COMMANDS) {
            COMMANDS.addLast(new Command(++seq, result.ok(), result.code(), result.args()));
            while (COMMANDS.size() > KEPT) {
                COMMANDS.removeFirst();
            }
        }
    }

    static void guard(GuardNotice notice) {
        Guard kept;
        synchronized (COMMANDS) {
            kept = new Guard(++seq, notice.channel(), notice.code());
            GUARDS.addLast(kept);
            while (GUARDS.size() > KEPT) {
                GUARDS.removeFirst();
            }
        }
        // Le joueur voit pourquoi rien ne se passe (barre d'action : pas de ligne de chat par message ignoré).
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable(ArcadiaDungeon.MOD_ID + ".guard." + kept.code(),
                    kept.channel()), true);
        }
    }

    /** Numéro de la dernière réponse reçue (repère avant d'envoyer une commande). */
    public static long mark() {
        synchronized (COMMANDS) {
            return seq;
        }
    }

    /** Résultats de commande reçus après le repère. */
    public static List<Command> commandsSince(long mark) {
        synchronized (COMMANDS) {
            List<Command> out = new ArrayList<>();
            for (Command command : COMMANDS) {
                if (command.seq() > mark) {
                    out.add(command);
                }
            }
            return out;
        }
    }

    /** Messages ignorés reçus après le repère. */
    public static List<Guard> guardsSince(long mark) {
        synchronized (COMMANDS) {
            List<Guard> out = new ArrayList<>();
            for (Guard guard : GUARDS) {
                if (guard.seq() > mark) {
                    out.add(guard);
                }
            }
            return out;
        }
    }

    /** Dernier message ignoré, ou {@code null}. */
    public static Guard lastGuard() {
        synchronized (COMMANDS) {
            return GUARDS.peekLast();
        }
    }

    public static void clear() {
        synchronized (COMMANDS) {
            COMMANDS.clear();
            GUARDS.clear();
        }
    }
}
