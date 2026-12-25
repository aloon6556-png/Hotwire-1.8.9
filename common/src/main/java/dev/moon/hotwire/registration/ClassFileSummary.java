package dev.moon.hotwire.registration;

import dev.moon.hotwire.classfile.ClassNodes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

final class ClassFileSummary {
    private static final Set<Integer> MEMBER_REFS = Set.of(9, 10, 11);
    private static final int STRING = 8;

    private static final Pattern CLASS_NAME = Pattern.compile("([a-z_][a-z0-9_]*[.])+[A-Z][A-Za-z0-9_$]*");

    private static final int CALL_REACH = 24;

    private ClassFileSummary() {
    }

    static boolean isOnlyReadTestedForNull(byte[] bytes, String name, String descriptor) {
        ClassNode node = ClassNodes.read(bytes, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at = method.instructions.getFirst(); at != null; at = at.getNext()) {
                if (at instanceof FieldInsnNode read && read.getOpcode() == Opcodes.GETSTATIC
                        && read.owner.equals(node.name)
                        && read.name.equals(name) && read.desc.equals(descriptor)) {
                    if (!isNullTest(skipCopy(real(read.getNext())))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    static boolean isHandleOnlyUsedSafely(byte[] bytes, String name, String descriptor) {
        ClassNode node = ClassNodes.read(bytes, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at = method.instructions.getFirst(); at != null; at = at.getNext()) {
                if (at instanceof FieldInsnNode read && read.getOpcode() == Opcodes.GETSTATIC
                        && read.owner.equals(node.name) && read.name.equals(name) && read.desc.equals(descriptor)
                        && !isNullTest(skipCopy(real(read.getNext()))) && !isCallResultSafe(read)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isCallResultSafe(AbstractInsnNode read) {
        int seen = 0;
        for (AbstractInsnNode at = read.getNext(); at != null && seen < CALL_REACH; at = at.getNext(), seen++) {
            if (at instanceof MethodInsnNode call && call.owner.equals("java/lang/invoke/MethodHandle")
                    && call.name.startsWith("invoke")) {
                char back = Type.getReturnType(call.desc).getDescriptor().charAt(0);
                if (back != 'L' && back != '[') {
                    return true;
                }
                AbstractInsnNode after = skipCopy(real(call.getNext()));
                return isNullTest(after) || (after != null && after.getOpcode() == Opcodes.POP);
            }
            if ((at.getOpcode() >= Opcodes.IRETURN && at.getOpcode() <= Opcodes.RETURN) || at instanceof JumpInsnNode) {
                return false;
            }
        }
        return false;
    }

    private static @Nullable AbstractInsnNode real(@Nullable AbstractInsnNode from) {
        AbstractInsnNode next = from;
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static @Nullable AbstractInsnNode skipCopy(@Nullable AbstractInsnNode at) {
        if (at instanceof VarInsnNode store && store.getOpcode() == Opcodes.ASTORE
                && real(store.getNext()) instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD
                && load.var == store.var) {
            return real(load.getNext());
        }
        return at;
    }

    private static boolean isNullTest(@Nullable AbstractInsnNode at) {
        return at != null && (at.getOpcode() == Opcodes.IFNULL || at.getOpcode() == Opcodes.IFNONNULL);
    }

    static boolean isFilledWhenNull(byte[] original, String name, String descriptor, boolean isStatic) {
        ClassNode node = ClassNodes.read(original, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        int store = isStatic ? Opcodes.PUTSTATIC : Opcodes.PUTFIELD;
        String initializer = isStatic ? "<clinit>" : "<init>";
        boolean any = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode put && put.getOpcode() == store && put.owner.equals(node.name)
                        && put.name.equals(name) && put.desc.equals(descriptor)) {
                    if (method.name.equals(initializer) || !isAfterNullCheck(method, put)) {
                        return false;
                    }
                    any = true;
                }
            }
        }
        return any;
    }

    private static boolean isAfterNullCheck(MethodNode method, FieldInsnNode put) {
        int load = put.getOpcode() == Opcodes.PUTSTATIC ? Opcodes.GETSTATIC : Opcodes.GETFIELD;
        int at = method.instructions.indexOf(put);
        for (AbstractInsnNode insn = put.getPrevious(); insn != null; insn = insn.getPrevious()) {
            if (insn instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IFNONNULL
                    && method.instructions.indexOf(jump.label) > at
                    && jump.getPrevious() instanceof FieldInsnNode get && get.getOpcode() == load
                    && get.owner.equals(put.owner) && get.name.equals(put.name) && get.desc.equals(put.desc)) {
                return true;
            }
        }
        return false;
    }

    static boolean isSetAgainLater(byte[] original, String name, String descriptor, boolean isStatic) {
        ClassNode node = ClassNodes.read(original, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        int store = isStatic ? Opcodes.PUTSTATIC : Opcodes.PUTFIELD;
        String initializer = isStatic ? "<clinit>" : "<init>";
        for (MethodNode method : node.methods) {
            if (method.name.equals(initializer)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode put && put.getOpcode() == store && put.owner.equals(node.name)
                        && put.name.equals(name) && put.desc.equals(descriptor)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isOnlyHandedOver(byte[] running, String name, String descriptor) {
        ClassNode node = ClassNodes.read(running, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        boolean any = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode put && put.getOpcode() == Opcodes.PUTFIELD
                        && put.owner.equals(node.name) && put.name.equals(name) && put.desc.equals(descriptor)) {
                    if (!isPlainSetter(method, put)) {
                        return false;
                    }
                    any = true;
                }
            }
        }
        return any;
    }

    // A private static that others hand something to through a plain setter, and that is tested for null wherever it is
    // read: it starts out empty, and its class can do without. Inner classes could read it unseen.
    static boolean isEmptySlot(byte[] original, String name, String descriptor) {
        ClassNode node = ClassNodes.read(original, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (node.nestMembers != null || node.nestHostClass != null || node.fields.stream().noneMatch(field
                -> field.name.equals(name) && field.desc.equals(descriptor)
                && (field.access & Opcodes.ACC_PRIVATE) != 0)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode at && at.owner.equals(node.name) && at.name.equals(name)
                        && at.desc.equals(descriptor)
                        && !(at.getOpcode() == Opcodes.PUTSTATIC ? isPlainStaticSetter(method, at) : isTested(at))) {
                    return false;
                }
            }
        }
        return true;
    }

    // A static that nothing fills as its class is set up, and that may be read empty: Kotlin's lateinit may not.
    static boolean startsEmpty(byte[] original, String name, String descriptor) {
        ClassNode node = ClassNodes.read(original, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode at && at.owner.equals(node.name) && at.name.equals(name)
                        && at.desc.equals(descriptor) && (at.getOpcode() == Opcodes.PUTSTATIC
                        ? method.name.equals("<clinit>") && !isNullBefore(at) : isLateinit(at))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isLateinit(FieldInsnNode read) {
        int seen = 0;
        for (AbstractInsnNode at = read.getNext(); at != null && seen < CALL_REACH; at = at.getNext(), seen++) {
            if (at instanceof MethodInsnNode call && call.name.equals("throwUninitializedPropertyAccessException")) {
                return true;
            }
        }
        return false;
    }

    // Kotlin tests a copy and goes on with the value on the stack.
    private static boolean isTested(FieldInsnNode read) {
        AbstractInsnNode next = real(read.getNext());
        return isNullTest(next != null && next.getOpcode() == Opcodes.DUP ? real(next.getNext()) : skipCopy(next));
    }

    private static boolean isPlainStaticSetter(MethodNode method, FieldInsnNode put) {
        int given = (method.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        AbstractInsnNode value = real(method.instructions.getFirst());
        AbstractInsnNode called = value == null ? null : real(value.getNext());
        if (isLoadOf(value, given) && called instanceof LdcInsnNode && real(called.getNext())
                instanceof MethodInsnNode check && check.owner.equals("kotlin/jvm/internal/Intrinsics")) {
            value = real(check.getNext());
        }
        AbstractInsnNode end = real(put.getNext());
        return isLoadOf(value, given) && value != null && real(value.getNext()) == put
                && end != null && end.getOpcode() == Opcodes.RETURN;
    }

    private static boolean isPlainSetter(MethodNode method, FieldInsnNode put) {
        AbstractInsnNode self = real(method.instructions.getFirst());
        AbstractInsnNode value = self == null ? null : real(self.getNext());
        AbstractInsnNode end = real(put.getNext());
        return !method.name.equals("<init>") && isLoadOf(self, 0) && isLoadOf(value, 1)
                && value != null && real(value.getNext()) == put
                && end != null && end.getOpcode() == Opcodes.RETURN;
    }

    private static boolean isLoadOf(@Nullable AbstractInsnNode at, int local) {
        return at instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == local;
    }

    static Map<String, Set<String>> findLookupsGuarding(byte[] bytes) {
        ClassNode node = ClassNodes.read(bytes, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        Map<String, Set<String>> names = new HashMap<>();
        Set<String> unguarded = new HashSet<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof FieldInsnNode put) || put.getOpcode() != Opcodes.PUTSTATIC
                        || !put.owner.equals(node.name) || isNullBefore(put)) {
                    continue;
                }
                String key = guardKey(put.name, put.desc);
                String looked = method.name.equals("<clinit>") ? null : findLookupGuarding(method, put);
                if (looked == null) {
                    unguarded.add(key);
                } else {
                    names.computeIfAbsent(key, any -> new HashSet<>()).add(looked);
                }
            }
        }
        names.keySet().removeAll(unguarded);
        return names;
    }

    static String guardKey(String name, String descriptor) {
        return name + ' ' + descriptor;
    }

    private static boolean isNullBefore(AbstractInsnNode insn) {
        AbstractInsnNode before = insn.getPrevious();
        while (before != null && before.getOpcode() < 0) {
            before = before.getPrevious();
        }
        return before != null && before.getOpcode() == Opcodes.ACONST_NULL;
    }

    @SuppressWarnings("ReferenceEquality")
    private static @Nullable String findLookupGuarding(MethodNode method, AbstractInsnNode store) {
        int at = method.instructions.indexOf(store);
        for (TryCatchBlockNode block : method.tryCatchBlocks) {
            int start = method.instructions.indexOf(block.start);
            int end = method.instructions.indexOf(block.end);
            if (at < start || at >= end) {
                continue;
            }
            for (AbstractInsnNode insn = block.start; insn != null && insn != store; insn = insn.getNext()) {
                if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String looked && isLookupNext(ldc)) {
                    return looked;
                }
            }
        }
        return null;
    }

    private static boolean isLookupNext(AbstractInsnNode constant) {
        AbstractInsnNode next = constant.getNext();
        for (int steps = 0; next != null && steps < 3; next = next.getNext()) {
            if (next.getOpcode() < 0) {
                continue;
            }
            if (next instanceof MethodInsnNode call && ((call.owner.equals("java/lang/Class")
                    && call.name.equals("forName")) || call.name.equals("loadClass"))) {
                return true;
            }
            steps++;
        }
        return false;
    }

    static boolean isDeclaredBy(byte[] original, String name, String descriptor) {
        boolean[] found = {false};
        new ClassReader(original).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public @Nullable FieldVisitor visitField(int access, String fieldName, String fieldDescriptor,
                    @Nullable String signature, @Nullable Object value) {
                found[0] |= fieldName.equals(name) && fieldDescriptor.equals(descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    static Set<String> findClassesUsed(byte[] bytes) {
        Set<String> names = new HashSet<>();
        ClassReader reader = new ClassReader(bytes);
        char[] buffer = new char[reader.getMaxStringLength()];
        for (int item = 1; item < reader.getItemCount(); item++) {
            int offset = reader.getItem(item);
            if (offset > 0 && MEMBER_REFS.contains(reader.readByte(offset - 1))) {
                String name = reader.readClass(offset, buffer);
                if (name != null && !name.startsWith("[")) {
                    names.add(name);
                }
            } else if (offset > 0 && reader.readByte(offset - 1) == STRING) {
                String text = reader.readUTF8(offset, buffer);
                if (text != null && CLASS_NAME.matcher(text).matches()) {
                    names.add(text.replace('.', '/'));
                }
            }
        }
        return names;
    }
}
