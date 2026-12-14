package de.lordmeep.meep.screen;

import java.net.UnknownHostException;
import java.util.Locale;

import de.lordmeep.meep.data.MeepData;
import de.lordmeep.meep.ui.DisconnectedView;
import de.lordmeep.meep.ui.Fmt;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.network.EventLoopGroupHolder;

/** „Connection lost“ im Meep-Stil – ersetzt den Vanilla-DisconnectedScreen. */
public class MeepDisconnectedScreen extends MeepScreen {

    /** Automatische Versuche hintereinander (ohne dass dazwischen eine Sitzung lief). */
    private static int attempts;
    private static String attemptAddress;
    private static final int MAX_ATTEMPTS = 3;

    private final Screen parent;
    private final Component titleText, reason, backText;
    private final String reasonKey;
    private final String serverName, serverAddress;
    private final long sessionTicks;
    private final long openedMs = System.currentTimeMillis();
    private boolean autoReconnect;

    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private ServerData probe;

    public MeepDisconnectedScreen(Screen parent, Component title, Component reason, Component backText, String serverName, String serverAddress) {
        super("Disconnected");
        this.parent = parent;
        this.titleText = title;
        this.reason = reason == null ? Component.empty() : reason;
        this.backText = backText;
        this.reasonKey = this.reason.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
        this.serverAddress = serverAddress == null || serverAddress.isBlank() ? null : serverAddress;
        this.serverName = this.serverAddress == null ? null : serverName == null || serverName.isBlank() ? serverAddress : serverName;
        MeepData.LastPlayed lp = MeepData.last();
        boolean sameSession = lp != null && lp.server() && this.serverAddress != null && lp.address().equalsIgnoreCase(this.serverAddress)
                && System.currentTimeMillis() - lp.time() < 60_000L;
        this.sessionTicks = sameSession ? MeepData.session().ticks : 0;
        if (sameSession || attemptAddress == null || !attemptAddress.equalsIgnoreCase(String.valueOf(this.serverAddress))) attempts = 0;
        boolean retrying = attemptAddress != null && attemptAddress.equalsIgnoreCase(String.valueOf(this.serverAddress)) && attempts > 0;
        this.autoReconnect = de.lordmeep.meep.data.MeepConfig.autoReconnect && this.serverAddress != null
                && (sameSession || retrying) && attempts < MAX_ATTEMPTS && reconnectable(reasonKey, this.reason.getString());
        de.lordmeep.meep.MeepOS.debug("Disconnected (" + reasonKey + "): auto-reconnect=" + autoReconnect + ", attempt " + attempts + "/" + MAX_ATTEMPTS);
    }

    /** Lohnt sich ein automatischer neuer Versuch? Nicht bei Bann, Whitelist, falscher Version, unbekannter Adresse … */
    private static boolean reconnectable(String key, String text) {
        String k = key.toLowerCase(Locale.ROOT), t = text.toLowerCase(Locale.ROOT);
        if (k.contains("banned") || k.contains("whitelist") || k.contains("outdated") || k.contains("incompatible") || k.contains("unknownhost")
                || k.contains("duplicate_login") || k.contains("authserver") || k.contains("not_whitelisted") || k.equals("multiplayer.disconnect.kicked"))
            return false;
        if (t.contains("ban") || t.contains("whitelist") || t.contains("outdated") || t.contains("unknown host")) return false;
        if (isConnectionLoss(key) || k.equals("multiplayer.disconnect.server_shutdown")) return true;
        // Kick mit eigenem Text vom Server (Neustart, AFK, Proxy …)
        return k.isEmpty() || k.startsWith("multiplayer.disconnect");
    }

    private static boolean isConnectionLoss(String key) {
        return switch (key) {
            case "disconnect.timeout", "disconnect.endOfStream", "disconnect.lost", "disconnect.closed",
                    "disconnect.genericReason" -> true;
            default -> false;
        };
    }

    private static String explain(String key, String text) {
        String k = key.toLowerCase(Locale.ROOT), t = text.toLowerCase(Locale.ROOT);
        if (k.equals("disconnect.timeout") || t.contains("timed out")) return "The server stopped responding. It might be restarting or your connection dropped.";
        if (k.equals("disconnect.endofstream") || k.equals("disconnect.lost") || k.equals("disconnect.closed")) return "The connection was closed unexpectedly.";
        if (k.equals("disconnect.unknownhost") || t.contains("unknown host")) return "This address could not be found. Check it for typos.";
        if (t.contains("connection refused")) return "Nothing answered at this address – the server is probably offline.";
        if (k.contains("banned")) return "You are banned from this server.";
        if (k.contains("outdated") || k.contains("incompatible") || t.contains("outdated")) return "This server runs a different Minecraft version.";
        if (k.equals("multiplayer.disconnect.kicked")) return "A moderator removed you from the server.";
        if (k.equals("multiplayer.disconnect.server_shutdown")) return "The server shut down. Try again in a moment.";
        return "";
    }

    @Override
    protected void init() {
        super.init();
        if (serverAddress != null && probe == null) {
            probe = new ServerData(serverName, serverAddress, ServerData.Type.OTHER);
            probe.setState(ServerData.State.PINGING);
            new Thread(() -> {
                try {
                    pinger.pingServer(probe, () -> {
                    }, () -> {
                        probe.setState(probe.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                                ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
                        minecraft.execute(this::markDirty);
                    }, EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
                } catch (UnknownHostException e) {
                    probe.setState(ServerData.State.UNREACHABLE);
                } catch (Exception e) {
                    probe.setState(ServerData.State.UNREACHABLE);
                }
                minecraft.execute(this::markDirty);
            }, "Meep-Disconnect-Ping").start();
        }
    }

    @Override
    public void tick() {
        super.tick();
        pinger.tick();
        if (autoReconnect && secondsLeft() <= 0) {
            autoReconnect = false;
            attemptAddress = serverAddress;
            attempts++;
            reconnect();
        }
    }

    @Override
    public void removed() {
        pinger.removeAll();
        super.removed();
    }

    private int secondsLeft() {
        return de.lordmeep.meep.data.MeepConfig.autoReconnectSeconds - (int) ((System.currentTimeMillis() - openedMs) / 1000);
    }

    @Override
    protected String redrawKey() {
        return (autoReconnect ? secondsLeft() : -1) + "|" + (probe == null ? "" : probe.state().name());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void draw(Ui u) {
        DisconnectedView.Model m = new DisconnectedView.Model();
        String t = titleText == null ? "" : titleText.getString().replaceAll("§.", "").trim();
        m.title = t.isEmpty() ? "Connection lost" : t;
        m.server = serverName == null ? null : serverName.replaceAll("§.", "");
        String reasonText = reason.getString().replaceAll("§.", "").trim();
        m.reason = reasonText.isEmpty() ? "No reason given" : reasonText;
        m.explanation = explain(reasonKey, reasonText);
        m.session = sessionTicks > 0 ? Fmt.duration(sessionTicks) : null;
        if (probe != null) {
            switch (probe.state()) {
                case SUCCESSFUL -> {
                    m.status = probe.players != null ? "Online · " + Fmt.num(probe.players.online()) + " playing" : "Online";
                    m.statusColor = Theme.GOOD;
                }
                case INCOMPATIBLE -> {
                    m.status = "Online · other version";
                    m.statusColor = Theme.WARN;
                }
                case UNREACHABLE -> {
                    m.status = "Offline";
                    m.statusColor = Theme.BAD;
                }
                default -> {
                    m.status = "Checking…";
                    m.statusColor = Theme.MUTED;
                }
            }
        }
        String back = backText == null ? "" : backText.getString();
        m.backLabel = back.isBlank() ? "Back" : back;
        m.canReconnect = serverAddress != null;
        m.countdown = autoReconnect ? Math.max(0, secondsLeft()) : -1;
        DisconnectedView.draw(u, m);
    }

    @Override
    protected void onAction(String id) {
        switch (id) {
            case "back" -> onClose();
            case "reconnect" -> {
                attempts = 0;
                reconnect();
            }
            case "stop" -> autoReconnect = false;
            default -> {
            }
        }
    }

    private void reconnect() {
        if (serverAddress == null) return;
        ServerData data = null;
        ServerList list = new ServerList(minecraft);
        list.load();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).ip != null && list.get(i).ip.equalsIgnoreCase(serverAddress)) data = list.get(i);
        }
        if (data == null) data = new ServerData(serverName, serverAddress, ServerData.Type.OTHER);
        Screen back = parent != null ? parent : new MeepMultiplayerScreen(new MeepTitleScreen());
        ConnectScreen.startConnecting(back, minecraft, ServerAddress.parseString(serverAddress), data, false, null);
    }
}
