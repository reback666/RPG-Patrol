import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

public final class PatchBaritoneFallback {
    private static final String OWNER = "baritone/a";
    private static final String OLD_TYPE = "Lbaritone/dw;";
    private static final String PROCESS_TYPE = "Lbaritone/api/process/IElytraProcess;";

    public static void main(String[] args) throws Exception {
        Path jar = Paths.get(args[0]);
        try (FileSystem zip = FileSystems.newFileSystem(jar, (ClassLoader)null)) {
            Path classFile = zip.getPath("/baritone/a.class");
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(classFile)).accept(node, 0);
            if (!OWNER.equals(node.name)) throw new IllegalStateException("Unexpected Baritone implementation class");

            int fields = 0;
            for (FieldNode field : node.fields) {
                if (field.desc.equals(OLD_TYPE)) {
                    field.desc = PROCESS_TYPE;
                    fields++;
                }
            }
            int casts = 0;
            int references = 0;
            for (MethodNode method : node.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode instruction = method.instructions.getFirst();
                        instruction != null; instruction = instruction.getNext()) {
                    if (instruction instanceof TypeInsnNode && instruction.getOpcode() == Opcodes.CHECKCAST
                            && ((TypeInsnNode)instruction).desc.equals("baritone/dw")) {
                        ((TypeInsnNode)instruction).desc = "baritone/api/process/IElytraProcess";
                        casts++;
                    } else if (instruction instanceof FieldInsnNode) {
                        FieldInsnNode field = (FieldInsnNode)instruction;
                        if (field.owner.equals(OWNER) && field.desc.equals(OLD_TYPE)) {
                            field.desc = PROCESS_TYPE;
                            references++;
                        }
                    }
                }
            }
            if (fields != 1 || casts != 1 || references != 2) {
                throw new IllegalStateException("Baritone fallback layout changed: fields=" + fields
                        + ", casts=" + casts + ", references=" + references);
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            Files.write(classFile, writer.toByteArray());

            Path positionFile = zip.getPath("/baritone/api/utils/BetterBlockPos.class");
            ClassNode position = new ClassNode();
            new ClassReader(Files.readAllBytes(positionFile)).accept(position, 0);
            Map<String, Boolean> staticFields = new HashMap<>();
            for (FieldNode field : position.fields) {
                staticFields.put(field.name + field.desc, (field.access & Opcodes.ACC_STATIC) != 0);
            }
            for (MethodNode method : position.methods) {
                for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null;
                        instruction = instruction.getNext()) {
                    if (!(instruction instanceof FieldInsnNode)) continue;
                    FieldInsnNode field = (FieldInsnNode)instruction;
                    if (!field.owner.equals(position.name)) continue;
                    Boolean isStatic = staticFields.get(field.name + field.desc);
                    if (isStatic == null) continue;
                    boolean staticOpcode = instruction.getOpcode() == Opcodes.GETSTATIC
                            || instruction.getOpcode() == Opcodes.PUTSTATIC;
                    if (isStatic != staticOpcode) {
                        throw new IllegalStateException("Invalid field access in BetterBlockPos: " + field.name);
                    }
                }
            }
        }
        System.out.println("Patched and verified Baritone Android fallback and field access");
    }
}
