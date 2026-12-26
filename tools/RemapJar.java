import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import net.md_5.specialsource.*;
import net.md_5.specialsource.provider.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.commons.ClassRemapper;

public final class RemapJar {
    public static void main(String[] args) throws Exception {
        // Input, output, Notch-to-SRG TSRG, mode, vanilla client, stable mappings ZIP.
        JarMapping mapping = new JarMapping();
        Map<String, String> names = new HashMap<>();
        if (!args[3].equals("notch-srg")) {
            try (ZipFile zip = new ZipFile(args[5])) {
                for (String csv : Arrays.asList("fields.csv", "methods.csv")) {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(zip.getEntry(csv)), StandardCharsets.UTF_8))) {
                        reader.readLine();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            String[] parts = line.split(",", 3);
                            names.put(parts[0], parts[1]);
                        }
                    }
                }
            }
        }
        boolean notch = args[3].equals("notch-srg");
        boolean reverse = args[3].equals("mcp-srg");
        String owner = null, target = null;
        for (String line : Files.readAllLines(Paths.get(args[2]), StandardCharsets.UTF_8)) {
            String[] p = line.trim().split("\\s+");
            if (!line.startsWith("\t")) {
                owner = p[0]; target = p[1];
                if (notch) mapping.classes.put(owner, target);
            } else if (p.length == 2) {
                String from = notch ? p[0] : reverse ? names.getOrDefault(p[1], p[1]) : p[1];
                String to = notch || reverse ? p[1] : names.getOrDefault(p[1], p[1]);
                mapping.fields.put((notch ? owner : target) + "/" + from, to);
            } else if (p.length == 3) {
                // Descriptors are converted after all class names have been collected.
            }
        }
        JarRemapper remapper = new JarRemapper(mapping);
        List<String> rows = Files.readAllLines(Paths.get(args[2]), StandardCharsets.UTF_8);
        JarMapping classes = new JarMapping();
        for (String row : rows) {
            if (!row.startsWith("\t")) { String[] c = row.split(" "); classes.classes.put(c[0], c[1]); }
        }
        JarRemapper classNames = new JarRemapper(classes);
        for (String line : rows) {
            String[] p = line.trim().split("\\s+");
            if (!line.startsWith("\t")) { owner = p[0]; target = p[1]; }
            else if (p.length == 3) {
                String desc = p[1];
                if (!notch) {
                    // The mapping file always describes original, obfuscated descriptors.
                    desc = classNames.mapMethodDesc(desc);
                }
                String from = notch ? p[0] : reverse ? names.getOrDefault(p[2], p[2]) : p[2];
                String to = notch || reverse ? p[2] : names.getOrDefault(p[2], p[2]);
                mapping.methods.put((notch ? owner : target) + "/" + from + " " + desc, to);
            }
        }
        try (Jar input = Jar.init(new File(args[0])); Jar vanilla = Jar.init(new File(args[4]))) {
            JointProvider parents = new JointProvider();
            parents.add(new JarProvider(input)); parents.add(new JarProvider(vanilla));
            mapping.setFallbackInheritanceProvider(parents);
            if (args[3].equals("srg-mcp")) {
                for (String entry : input.getEntryNames()) {
                    if (!entry.startsWith("baritone/") || !entry.endsWith(".class")) continue;
                    ClassNode node = input.getNode(entry.substring(0, entry.length() - 6));
                    // Declared Baritone fields hide inherited names and must keep their own identity.
                    for (FieldNode field : node.fields) {
                        mapping.fields.putIfAbsent(node.name + "/" + field.name, field.name);
                    }
                }
            }
            Map<String, ClassNode> mixins = new HashMap<>();
            if (notch) {
                for (String entry : input.getEntryNames()) {
                    if (!entry.startsWith("baritone/launch/mixins/") || !entry.endsWith(".class")) continue;
                    ClassNode node = input.getNode(entry.substring(0, entry.length() - 6));
                    String mixinTarget = null;
                    if (node.invisibleAnnotations != null) for (AnnotationNode a : node.invisibleAnnotations) {
                        if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) {
                            for (int i = 0; i < a.values.size(); i += 2) {
                                if (a.values.get(i).equals("value")) mixinTarget = ((Type)((List<?>)a.values.get(i + 1)).get(0)).getInternalName();
                                if (a.values.get(i).equals("targets")) {
                                    List<String> targets = (List<String>)a.values.get(i + 1);
                                    mixinTarget = targets.get(0).replace('.', '/');
                                    for (Map.Entry<String, String> c : classes.classes.entrySet()) {
                                        if (c.getValue().equals(mixinTarget)) { mixinTarget = c.getKey(); break; }
                                    }
                                    for (int j = 0; j < targets.size(); j++) targets.set(j, remapper.map(targets.get(j).replace('.', '/')).replace('/', '.'));
                                }
                            }
                        }
                    }
                    if (mixinTarget == null) continue;
                    mixins.put(entry, node);
                    for (FieldNode f : node.fields) if (shadow(f.visibleAnnotations) || shadow(f.invisibleAnnotations)) {
                        mapping.fields.put(node.name + "/" + f.name, remapper.mapFieldName(mixinTarget, f.name, f.desc, f.access));
                    }
                    for (MethodNode m : node.methods) if (shadow(m.visibleAnnotations) || shadow(m.invisibleAnnotations)) {
                        mapping.methods.put(node.name + "/" + m.name + " " + m.desc, remapper.mapMethodName(mixinTarget, m.name, m.desc, m.access));
                    }
                }
            }
            remapper.remapJar(input, new File(args[1]));
            if (notch) try (FileSystem zip = FileSystems.newFileSystem(Paths.get(args[1]), (ClassLoader)null)) {
                for (Map.Entry<String, ClassNode> entry : mixins.entrySet()) {
                    ClassWriter writer = new ClassWriter(0);
                    entry.getValue().accept(new ClassRemapper(writer, remapper));
                    Files.write(zip.getPath("/" + entry.getKey()), writer.toByteArray());
                }
            }
        }
        if (notch) {
            try (FileSystem zip = FileSystems.newFileSystem(Paths.get(args[1]), (ClassLoader)null)) {
                Path refmap = zip.getPath("/mixins.baritone.refmap.json");
                if (Files.exists(refmap)) {
                    JsonObject json = new JsonParser().parse(new String(Files.readAllBytes(refmap), StandardCharsets.UTF_8)).getAsJsonObject();
                    json.add("mappings", json.getAsJsonObject("data").get("searge"));
                    Files.write(refmap, json.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
        }
        if (args[3].equals("srg-mcp")) {
            try (FileSystem zip = FileSystems.newFileSystem(Paths.get(args[1]), (ClassLoader)null)) {
                Path screen = zip.getPath("/net/minecraft/client/gui/GuiScreen.class");
                if (Files.exists(screen)) {
                    ClassNode node = new ClassNode();
                    new ClassReader(Files.readAllBytes(screen)).accept(node, 0);
                    // Mojang strips checked exceptions; these declarations are needed only for compilation.
                    for (MethodNode m : node.methods) if (Arrays.asList("actionPerformed", "mouseClicked", "keyTyped", "handleMouseInput").contains(m.name)) {
                        if (!m.exceptions.contains("java/io/IOException")) m.exceptions.add("java/io/IOException");
                    }
                    ClassWriter writer = new ClassWriter(0); node.accept(writer);
                    Files.write(screen, writer.toByteArray());
                }
            }
        }
        System.out.println("Remapped " + args[0] + " -> " + args[1]);
    }
    private static boolean shadow(List<AnnotationNode> annotations) {
        if (annotations != null) for (AnnotationNode a : annotations) if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;")) return true;
        return false;
    }
}
