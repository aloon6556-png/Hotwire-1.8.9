package dev.moon.hotwire.fabric.version;

import java.util.HashMap;
import java.util.Map;
import org.lwjgl.input.Keyboard;

// 1.8.9: the game numbers its keys as LWJGL 2 does, Hotwire's screens as GLFW does. Both ways between them.
public final class Keys {
    public static final int UNKNOWN = -1;
    public static final int H = 72;
    public static final int F8 = 297;

    private static final int SHIFT = 1;
    private static final int CONTROL = 2;
    private static final int ALT = 4;

    private static final Map<Integer, Integer> MODERN = new HashMap<>();
    private static final Map<Integer, Integer> OLD = new HashMap<>();

    static {
        for (char letter = 'A'; letter <= 'Z'; letter++) {
            add(Keyboard.getKeyIndex(String.valueOf(letter)), letter);
        }
        add(Keyboard.KEY_0, 48);
        for (int i = 0; i < 9; i++) {
            add(Keyboard.KEY_1 + i, 49 + i);
        }
        add(Keyboard.KEY_SPACE, 32);
        add(Keyboard.KEY_APOSTROPHE, 39);
        add(Keyboard.KEY_COMMA, 44);
        add(Keyboard.KEY_MINUS, 45);
        add(Keyboard.KEY_PERIOD, 46);
        add(Keyboard.KEY_SLASH, 47);
        add(Keyboard.KEY_SEMICOLON, 59);
        add(Keyboard.KEY_EQUALS, 61);
        add(Keyboard.KEY_LBRACKET, 91);
        add(Keyboard.KEY_BACKSLASH, 92);
        add(Keyboard.KEY_RBRACKET, 93);
        add(Keyboard.KEY_GRAVE, 96);
        add(Keyboard.KEY_ESCAPE, 256);
        add(Keyboard.KEY_RETURN, 257);
        add(Keyboard.KEY_TAB, 258);
        add(Keyboard.KEY_BACK, 259);
        add(Keyboard.KEY_INSERT, 260);
        add(Keyboard.KEY_DELETE, 261);
        add(Keyboard.KEY_RIGHT, 262);
        add(Keyboard.KEY_LEFT, 263);
        add(Keyboard.KEY_DOWN, 264);
        add(Keyboard.KEY_UP, 265);
        add(Keyboard.KEY_PRIOR, 266);
        add(Keyboard.KEY_NEXT, 267);
        add(Keyboard.KEY_HOME, 268);
        add(Keyboard.KEY_END, 269);
        add(Keyboard.KEY_CAPITAL, 280);
        add(Keyboard.KEY_SCROLL, 281);
        add(Keyboard.KEY_NUMLOCK, 282);
        add(Keyboard.KEY_SYSRQ, 283);
        add(Keyboard.KEY_PAUSE, 284);
        for (int i = 0; i < 10; i++) {
            add(Keyboard.KEY_F1 + i, 290 + i);
        }
        add(Keyboard.KEY_F11, 300);
        add(Keyboard.KEY_F12, 301);
        for (int i = 0; i < 3; i++) {
            add(Keyboard.KEY_F13 + i, 302 + i);
        }
        add(Keyboard.KEY_NUMPAD0, 320);
        for (int i = 0; i < 3; i++) {
            add(Keyboard.KEY_NUMPAD1 + i, 321 + i);
            add(Keyboard.KEY_NUMPAD4 + i, 324 + i);
            add(Keyboard.KEY_NUMPAD7 + i, 327 + i);
        }
        add(Keyboard.KEY_DECIMAL, 330);
        add(Keyboard.KEY_DIVIDE, 331);
        add(Keyboard.KEY_MULTIPLY, 332);
        add(Keyboard.KEY_SUBTRACT, 333);
        add(Keyboard.KEY_ADD, 334);
        add(Keyboard.KEY_NUMPADENTER, 335);
        add(Keyboard.KEY_LSHIFT, 340);
        add(Keyboard.KEY_LCONTROL, 341);
        add(Keyboard.KEY_LMENU, 342);
        add(Keyboard.KEY_LMETA, 343);
        add(Keyboard.KEY_RSHIFT, 344);
        add(Keyboard.KEY_RCONTROL, 345);
        add(Keyboard.KEY_RMENU, 346);
        add(Keyboard.KEY_RMETA, 347);
        add(Keyboard.KEY_APPS, 348);
    }

    private Keys() {
    }

    private static void add(int old, int modern) {
        MODERN.put(old, modern);
        OLD.put(modern, old);
    }

    public static int toModern(int old) {
        return old < 0 ? old : MODERN.getOrDefault(old, UNKNOWN);
    }

    // The game counts the mouse's buttons below zero, and so do Hotwire's hotkeys.
    public static int toOld(int modern) {
        return modern < UNKNOWN ? modern : OLD.getOrDefault(modern, Keyboard.KEY_NONE);
    }

    public static int findModifiers(boolean shift, boolean control, boolean alt) {
        return (shift ? SHIFT : 0) | (control ? CONTROL : 0) | (alt ? ALT : 0);
    }

    // A letter typed with Alt alone is a shortcut's; with Control too it is AltGr's, a letter of its own.
    public static boolean isTyped(char typed, int modifiers) {
        boolean control = (modifiers & CONTROL) != 0;
        boolean alt = (modifiers & ALT) != 0;
        return typed >= ' ' && typed != 127 && control == alt;
    }
}
