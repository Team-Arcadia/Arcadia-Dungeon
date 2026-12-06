package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.mcp.McpChat;
import com.arcadia.dungeon.core.mcp.McpHttpServer;
import com.arcadia.dungeon.core.mcp.McpProtocol;
import com.arcadia.dungeon.core.mcp.McpQueue;
import com.arcadia.dungeon.core.mcp.McpToken;
import com.arcadia.dungeon.core.mcp.McpTool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Serveur de pilotage MCP du client (docs/MCP.md) : un assistant lancé sur cette machine commande l'Atelier et
 * quelques actions de jeu. Client seulement : aucun paquet nouveau, rien côté serveur du mod ; chaque outil passe
 * par ce que l'interface fait déjà (écrans, paquets et commandes existants), donc par les mêmes permissions.
 *
 * <p>Éteint par défaut (option {@code mcp.enabled} de la config client, bascule dans l'onglet Options). À
 * l'activation : jeton lu dans {@code config/arcadia_dungeon/mcp-token.txt} (créé au premier usage, gardé d'une
 * activation à l'autre, remplacé seulement par {@link #regenerateToken()} ; jamais dans le journal), écoute sur 127.0.0.1, pastille à l'écran tant que le serveur tourne. Les actions attendent dans une file vidée
 * à chaque tick client, dans un budget de temps : ni le jeu ni le serveur de jeu ne sont bloqués.
 */
public final class McpClient {

    /** Temps donné aux actions en attente à chaque tick client. */
    private static final long TICK_BUDGET_NANOS = 4_000_000;
    private static final String INSTRUCTIONS = "Drives a running Minecraft client with the Arcadia Dungeon mod: the"
            + " Atelier (in-game model, texture and animation editor) and a few game actions. Start with game_state,"
            + " and call help for the bone names of the templates, the animation states expected per kind of"
            + " content, the limits and typical workflows. Open the Atelier with atelier_open, create a model with"
            + " atelier_new, inspect it with atelier_tree, look at it with atelier_view_sheet (several angles in one"
            + " image) and judge an animation with atelier_filmstrip. Coordinates are model pixels (16 per block, y"
            + " up); texture coordinates are pixels from the top-left corner; time is in ticks (20 per second);"
            + " angles are degrees. A refusal by the game server comes back as a tool error.";

    private static final net.minecraft.network.chat.TextColor RED =
            net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED);
    private static McpQueue queue = new McpQueue();
    /** Images rendues depuis le lancement : les outils de capture attendent qu'il en passe après un changement. */
    private static volatile int frames;
    private static McpHttpServer server;
    /** Démarrage raté (port pris) : on ne réessaie pas à chaque tick, seulement après un nouveau basculement. */
    private static boolean failed;
    /** Le démarrage raté vient du fichier de jeton (illisible, dossier non inscriptible), pas du port. */
    private static boolean tokenFailed;

    private McpClient() {}

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> stop());
        // Réponses aux commandes seulement : ni le chat des joueurs, ni un message système quelconque (texte libre,
        // message de mort, chat converti par le serveur) ne vont à l'assistant (docs/MCP.md).
        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System event) -> {
            if (event.isOverlay()) {
                return;
            }
            String key = commandKey(event.getMessage());
            boolean red = RED.equals(event.getMessage().getStyle().getColor());
            if (McpChat.kept(McpChat.Source.SYSTEM, false, key)) {
                McpLog.chat(event.getMessage().getString(), red, unknownCommand(event.getMessage()));
            } else if (key == null) {
                // Texte sans clé : gardé seulement si le mod du serveur de jeu confirme l'avoir écrit.
                McpLog.unkeyed(event.getMessage().getString(), red);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> frames++);
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(ArcadiaDungeon.id("mcp_badge"),
                (g, delta) -> {
                    if (Minecraft.getInstance().screen == null) {
                        badge(g);
                    }
                }));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> badge(event.getGuiGraphics()));
    }

    /**
     * Première clé de traduction du message : celle de la racine, sinon, pour une racine vide (l'enveloppe de
     * {@code sendFailure}), la première trouvée dans ses suites. {@code null} pour un texte sans clé.
     */
    private static String commandKey(net.minecraft.network.chat.Component message) {
        if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text) {
            return text.getKey();
        }
        if (message.getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents plain
                && !plain.text().isEmpty()) {
            return null;
        }
        for (net.minecraft.network.chat.Component part : message.getSiblings()) {
            String key = commandKey(part);
            if (key != null) {
                return key;
            }
        }
        return null;
    }

    /** Vrai pour le refus « commande inconnue » du jeu (la branche n'existe pas pour ce joueur). */
    private static boolean unknownCommand(net.minecraft.network.chat.Component message) {
        if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                && text.getKey().startsWith("command.unknown")) {
            return true;
        }
        for (net.minecraft.network.chat.Component part : message.getSiblings()) {
            if (unknownCommand(part)) {
                return true;
            }
        }
        return false;
    }

    static McpQueue queue() {
        return queue;
    }

    static int frames() {
        return frames;
    }

    public static boolean running() {
        return server != null;
    }

    /** Port d'écoute, ou 0 si le serveur est éteint. */
    public static int port() {
        return server == null ? 0 : server.port();
    }

    /** Fichier du jeton, relu par l'assistant ; il reste en place d'une activation à l'autre. */
    public static Path tokenFile() {
        return FMLPaths.CONFIGDIR.get().resolve(ArcadiaDungeon.MOD_ID).resolve("mcp-token.txt");
    }

    private static void tick() {
        boolean wanted = FxConfig.mcpEnabled();
        if (!wanted) {
            failed = false;
            if (server != null) {
                stop();
            }
            return;
        }
        if (server == null && !failed) {
            start();
        }
        if (server != null) {
            queue.drain(TICK_BUDGET_NANOS);
        }
    }

    private static void start() {
        String token;
        try {
            token = McpToken.loadOrCreate(tokenFile());
        } catch (IOException | RuntimeException e) {
            failed = true;
            tokenFailed = true;
            server = null;
            ArcadiaDungeon.LOGGER.warn("mcp event=start_failed token_file : {}", e.toString());
            return;
        }
        tokenFailed = false;
        try {
            List<McpTool> tools = new ArrayList<>();
            tools.addAll(GameTools.all());
            tools.addAll(DebugTools.all());
            tools.addAll(AtelierTools.all());
            tools.addAll(AtelierAnimTools.all());
            tools.addAll(AtelierFxTools.all());
            tools.addAll(AtelierFxMoreTools.all());
            tools.addAll(AtelierActionTools.all());
            tools.addAll(AtelierClipTools.all());
            tools.addAll(AtelierFileTools.all());
            tools.addAll(AtelierShotTools.all());
            tools.addAll(ContentTools.all());
            tools.addAll(EnemyTools.all());
            tools.addAll(AtelierRigTools.all());
            tools.addAll(AtelierImageTools.all());
            tools.addAll(AtelierUvFaceTools.all());
            tools.addAll(AtelierImportTools.all());
            tools.addAll(AtelierLayoutTools.all());
            tools.addAll(AdminTools.all());
            McpProtocol protocol = new McpProtocol(ArcadiaDungeon.MOD_ID,
                    net.neoforged.fml.ModList.get().getModContainerById(ArcadiaDungeon.MOD_ID)
                            .map(mod -> mod.getModInfo().getVersion().toString()).orElse("dev"), INSTRUCTIONS, tools);
            queue = new McpQueue();
            server = McpHttpServer.start(FxConfig.mcpPort(), token, protocol);
            McpLog.install();
            McpLog.clear();
            McpLog.active = true;
            ArcadiaDungeon.LOGGER.info("mcp event=started port={} tools={}", server.port(), tools.size());
        } catch (IOException | RuntimeException e) {
            failed = true;
            server = null;
            ArcadiaDungeon.LOGGER.warn("mcp event=start_failed port={} : {}", FxConfig.mcpPort(), e.toString());
        }
    }

    private static void stop() {
        if (server == null) {
            return;
        }
        server.stop();
        server = null;
        queue.close();
        McpLog.active = false;
        ArcadiaDungeon.LOGGER.info("mcp event=stopped");
    }

    /**
     * Remplace le jeton (bouton de l'onglet Options) : l'ancien est refusé aussitôt. Le serveur, s'il tourne, s'arrête
     * et repart au tick suivant avec le nouveau ; l'assistant doit être rebranché.
     *
     * @return faux si le fichier n'a pas pu être écrit (l'ancien jeton reste alors valable)
     */
    public static boolean regenerateToken() {
        try {
            McpToken.regenerate(tokenFile());
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("mcp event=token_not_regenerated : {}", e.toString());
            return false;
        }
        stop();
        failed = false;
        ArcadiaDungeon.LOGGER.info("mcp event=token_regenerated");
        return true;
    }

    // ---------------------------------------------------------------- pastille

    /** Pastille en haut à droite, sur le jeu comme sur les écrans : visible tant que le serveur écoute (ou a échoué). */
    private static void badge(GuiGraphics g) {
        if (server == null && !(failed && FxConfig.mcpEnabled())) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        String text = server != null ? I18n.get("arcadia_dungeon.mcp.badge", server.port())
                : tokenFailed ? I18n.get("arcadia_dungeon.mcp.failed_token")
                : I18n.get("arcadia_dungeon.mcp.failed", FxConfig.mcpPort());
        int w = font.width(text) + 14;
        int x = g.guiWidth() - w - 3;
        int y = 3;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + w, y + 12, Theme.GLASS_HI);
        g.fill(x, y + 11, x + w, y + 12, server != null ? Theme.COPPER : Theme.DANGER);
        boolean lit = server == null || System.currentTimeMillis() / 600 % 2 == 0;
        g.fill(x + 4, y + 4, x + 8, y + 8, server == null ? Theme.DANGER : lit ? Theme.HEAL : Theme.COPPER_DIM);
        g.drawString(font, text, x + 11, y + 2, server != null ? Theme.TEXT : Theme.DANGER, false);
        g.pose().popPose();
    }
}
