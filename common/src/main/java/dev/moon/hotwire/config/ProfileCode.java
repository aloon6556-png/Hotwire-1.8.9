package dev.moon.hotwire.config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import org.jspecify.annotations.Nullable;

/**
 * A profile as one word that can be sent to a friend. There are no jars in it, only which projects on Modrinth its mods
 * are. What is read back comes from somebody else, so nothing in it is used that hasn't the right form.
 */
public record ProfileCode(String name, String game, List<Entry> mods) {
    public static final int MOST_MODS = 400;
    private static final int MOST_UNLISTED = 100;
    private static final int FORMAT = 1;
    private static final String START = "HW";
    private static final Pattern CODE = Pattern.compile(START + "(\\d{1,4})-([0-9A-Za-z]+)");
    private static final Pattern LETTERS = Pattern.compile("[0-9A-Za-z]+");
    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_-]{1,63}");
    private static final Pattern GAME = Pattern.compile("[0-9A-Za-z._+-]{1,24}");
    private static final int LONGEST_TEXT = 20_000;
    private static final int LONGEST_NAME = 32;
    private static final int MOST_PIECES = 200;
    private static final int PROJECT_LETTERS = 8;
    private static final int SUM_BYTES = 4;
    private static final String DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    // As many letters as fit into a long are worked out at once: a long code would be slow letter by letter.
    private static final int AT_ONCE = 10;
    private static final long BASE = DIGITS.length();
    private static final BigInteger BASE_AT_ONCE = BigInteger.valueOf(BASE).pow(AT_ONCE);

    /** A mod by its project on Modrinth and a mark of its id, or by its id alone when it isn't on Modrinth. */
    public record Entry(String project, int mark, String id) {
        public static Entry ofProject(String project, String id) {
            return new Entry(project, findMark(id), "");
        }

        public static Entry ofId(String id) {
            return new Entry("", findMark(id), id);
        }

        public boolean isOnModrinth() {
            return !this.project.isEmpty();
        }

        /** Sixteen bits of a sum: enough to know a mod again that is installed from a jar Modrinth doesn't know. */
        public boolean isMod(String other) {
            return this.id.isEmpty() ? findMark(other) == this.mark : this.id.equals(other);
        }
    }

    public enum Fault {
        NONE_FOUND, NOT_WHOLE, TOO_NEW
    }

    public sealed interface Reading {
        record Read(ProfileCode code) implements Reading {
        }

        record Bad(Fault fault) implements Reading {
        }
    }

    public ProfileCode {
        name = cleanName(name);
        game = GAME.matcher(game).matches() ? game : "";
        mods = List.copyOf(mods);
    }

    public static boolean isProject(String project) {
        return project.length() == PROJECT_LETTERS && LETTERS.matcher(project).matches();
    }

    public static boolean isModId(String id) {
        return MOD_ID.matcher(id).matches();
    }

    public String write() {
        List<Entry> there = this.mods.stream().filter(Entry::isOnModrinth).limit(MOST_MODS).toList();
        List<Entry> others = this.mods.stream().filter(mod -> !mod.isOnModrinth()).limit(MOST_UNLISTED).toList();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(FORMAT);
            writeText(out, this.name);
            writeText(out, this.game);
            out.writeShort(there.size());
            for (Entry mod : there) {
                long project = toNumber(mod.project()).longValueExact();
                out.writeShort((int) (project >>> Integer.SIZE));
                out.writeInt((int) project);
                out.writeShort(mod.mark());
            }
            out.writeShort(others.size());
            for (Entry mod : others) {
                writeText(out, mod.id());
            }
            out.writeInt(findSum(bytes.toByteArray(), out.size()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return START + FORMAT + "-" + toLetters(new BigInteger(1, bytes.toByteArray()));
    }

    /** Finds the code in what was copied, which may be the friend's whole message. */
    public static Reading read(String text) {
        String shown = text.length() > LONGEST_TEXT ? text.substring(0, LONGEST_TEXT) : text;
        Matcher found = CODE.matcher(shown);
        if (!found.find()) {
            return new Reading.Bad(Fault.NONE_FOUND);
        }
        if (!found.group(1).equals(Integer.toString(FORMAT))) {
            return new Reading.Bad(Fault.TOO_NEW);
        }
        ProfileCode code = readLetters(found.group(2));
        if (code != null) {
            return new Reading.Read(code);
        }

        // Some programs break a long word into lines, so the pieces after it are put together again one by one.
        StringBuilder letters = new StringBuilder();
        String[] pieces = shown.substring(found.start(2)).split("\\s+", MOST_PIECES);
        for (String piece : pieces) {
            Matcher own = LETTERS.matcher(piece);
            if (!own.lookingAt()) {
                break;
            }
            letters.append(own.group());
            code = readLetters(letters.toString());
            if (code != null) {
                return new Reading.Read(code);
            }
        }
        return new Reading.Bad(Fault.NOT_WHOLE);
    }

    private static @Nullable ProfileCode readLetters(String letters) {
        byte[] bytes = toNumber(letters).toByteArray();
        int from = bytes.length > 0 && bytes[0] == 0 ? 1 : 0;
        byte[] whole = Arrays.copyOfRange(bytes, from, bytes.length);
        int end = whole.length - SUM_BYTES;
        if (end <= 0) {
            return null;
        }
        try (DataInputStream sum = new DataInputStream(new ByteArrayInputStream(whole, end, SUM_BYTES));
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(whole, 0, end))) {
            if (sum.readInt() != findSum(whole, end) || in.readUnsignedByte() != FORMAT) {
                return null;
            }
            String name = readText(in);
            String game = readText(in);
            Set<Entry> mods = new LinkedHashSet<>();
            int there = in.readUnsignedShort();
            for (int at = 0; at < there && at < MOST_MODS; at++) {
                long project = ((long) in.readUnsignedShort() << Integer.SIZE) | Integer.toUnsignedLong(in.readInt());
                String letter = toLetters(BigInteger.valueOf(project));
                String filled = DIGITS.substring(0, 1).repeat(Math.max(0, PROJECT_LETTERS - letter.length())) + letter;
                int mark = in.readUnsignedShort();
                if (isProject(filled)) {
                    mods.add(new Entry(filled, mark, ""));
                }
            }
            int others = there > MOST_MODS ? 0 : in.readUnsignedShort();
            for (int at = 0; at < others && at < MOST_UNLISTED; at++) {
                String id = readText(in);
                if (isModId(id)) {
                    mods.add(Entry.ofId(id));
                }
            }
            return new ProfileCode(name, game, new ArrayList<>(mods));
        } catch (IOException e) {
            return null;
        }
    }

    private static int findMark(String id) {
        byte[] bytes = id.getBytes(StandardCharsets.UTF_8);
        return findSum(bytes, bytes.length) & 0xFFFF;
    }

    private static int findSum(byte[] bytes, int length) {
        CRC32 sum = new CRC32();
        sum.update(bytes, 0, length);
        return (int) sum.getValue();
    }

    // It becomes a line in the file of the profiles and is drawn on screen: nothing stays that would break either.
    private static String cleanName(String name) {
        String plain = ProfileStore.clean(name.replaceAll("[\\p{C}\\p{Zl}\\p{Zp}\u00a7]+", " ")
                .replaceAll("\\s+", " "));
        return plain.codePointCount(0, plain.length()) <= LONGEST_NAME ? plain
                : plain.substring(0, plain.offsetByCodePoints(0, LONGEST_NAME)).strip();
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.writeByte(bytes.length);
        out.write(bytes);
    }

    private static String readText(DataInputStream in) throws IOException {
        byte[] bytes = new byte[in.readUnsignedByte()];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String toLetters(BigInteger number) {
        StringBuilder letters = new StringBuilder();
        for (BigInteger left = number; left.signum() > 0;) {
            BigInteger[] parts = left.divideAndRemainder(BASE_AT_ONCE);
            long piece = parts[1].longValueExact();
            left = parts[0];
            for (int at = 0; at < AT_ONCE && (piece > 0 || left.signum() > 0); at++) {
                letters.append(DIGITS.charAt((int) (piece % BASE)));
                piece /= BASE;
            }
        }
        return letters.reverse().toString();
    }

    private static BigInteger toNumber(String letters) {
        BigInteger number = BigInteger.ZERO;
        int first = letters.length() % AT_ONCE;
        for (int at = 0; at < letters.length();) {
            int end = at == 0 && first > 0 ? first : at + AT_ONCE;
            long piece = 0;
            for (; at < end; at++) {
                piece = piece * BASE + DIGITS.indexOf(letters.charAt(at));
            }
            number = number.multiply(BASE_AT_ONCE).add(BigInteger.valueOf(piece));
        }
        return number;
    }
}
