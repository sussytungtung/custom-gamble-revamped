package dev.customgamble.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLSocketFactory;

/**
 * Reads a Twitch channel's chat without logging in (the anonymous "justinfan" nick). It can read only.
 * Listener methods run on the network thread, so hand the work over to the game thread.
 */
public final class TwitchChat {
    public interface Listener {
        void onMessage(String user, String message);
        void onStatus(String status);
    }

    public record Parsed(String user, String message) {}

    private static final Pattern PRIVMSG = Pattern.compile("^(?:@(\\S+) )?:([^!\\s]+)![^ ]* PRIVMSG #\\S+ :(.*)$");
    private static final Pattern DISPLAY = Pattern.compile("(?:^|;)display-name=([^;]*)");

    private final Listener listener;
    private volatile boolean running;
    private volatile Socket socket;
    private Thread thread;

    public TwitchChat(Listener listener) { this.listener = listener; }

    /** Parses one IRC line. Returns null for anything that is not a chat message. */
    public static Parsed parse(String line) {
        if (line == null) return null;
        Matcher m = PRIVMSG.matcher(line);
        if (!m.matches()) return null;
        String nick = m.group(2);
        String name = nick;
        if (m.group(1) != null) {
            Matcher d = DISPLAY.matcher(m.group(1));
            if (d.find() && !d.group(1).isBlank()) name = unescape(d.group(1));
        }
        String text = m.group(3);
        if (text.startsWith("\u0001ACTION ") && text.endsWith("\u0001")) text = text.substring(8, text.length() - 1);
        return new Parsed(name, text);
    }

    private static String unescape(String s) {
        return s.replace("\\s", " ").replace("\\:", ";").replace("\\\\", "\\");
    }

    public static boolean validChannel(String c) { return c != null && c.matches("[A-Za-z0-9_]{3,25}"); }

    public synchronized void start(String channel) {
        stop();
        final String ch = channel.trim().replaceFirst("^#", "").toLowerCase();
        running = true;
        thread = new Thread(() -> loop(ch), "CustomGamble-Twitch");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        Socket s = socket;
        if (s != null) { try { s.close(); } catch (IOException ignored) { } }
        thread = null;
    }

    public boolean isRunning() { return running; }

    private void loop(String channel) {
        int delay = 2;
        while (running) {
            try {
                listener.onStatus("Connecting to #" + channel + "...");
                Socket s = SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697);
                s.setSoTimeout(6 * 60 * 1000);
                socket = s;
                Writer w = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
                BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                send(w, "CAP REQ :twitch.tv/tags");
                send(w, "PASS SCHMOOPIIE");
                send(w, "NICK justinfan" + (10000 + new SecureRandom().nextInt(80000)));
                send(w, "JOIN #" + channel);
                String line;
                boolean joined = false;
                while (running && (line = r.readLine()) != null) {
                    if (line.startsWith("PING")) { send(w, "PONG" + line.substring(4)); continue; }
                    if (!joined && line.contains(" JOIN #")) { joined = true; delay = 2; listener.onStatus("Listening to #" + channel); }
                    Parsed p = parse(line);
                    if (p != null) listener.onMessage(p.user(), p.message());
                }
            } catch (IOException e) {
                if (running) listener.onStatus("Lost connection. Retrying in " + delay + "s.");
            }
            if (!running) break;
            try { Thread.sleep(delay * 1000L); } catch (InterruptedException e) { break; }
            delay = Math.min(30, delay * 2);
        }
        listener.onStatus("Not connected");
    }

    private static void send(Writer w, String line) throws IOException {
        w.write(line + "\r\n");
        w.flush();
    }
}
