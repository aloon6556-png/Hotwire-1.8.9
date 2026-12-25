package dev.moon.hotwire.fabric;

import java.util.Locale;

/** Hotwire's own chat command. 1.8.9 has no commands on the client's side, so the line is taken as it is sent. */
public final class HotwireCommands {
    private static final String COMMAND = "/" + HotwireClient.ID;

    private static volatile Runnable open = () -> { };
    private static volatile Runnable report = () -> { };
    private static volatile boolean registered;

    private HotwireCommands() {
    }

    static void register(Runnable openScreen, Runnable reportBug) {
        open = openScreen;
        report = reportBug;
        registered = true;
    }

    /** Whether the line was Hotwire's, which the server is then not sent. */
    public static boolean isTaken(String message) {
        String said = message.strip().toLowerCase(Locale.ROOT);
        if (!registered || !(said.equals(COMMAND) || said.startsWith(COMMAND + " "))) {
            return false;
        }
        (said.substring(COMMAND.length()).strip().equals("bug") ? report : open).run();
        return true;
    }
}
