import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Uso: java -cp asm.jar;asm-tree.jar PatchChatCenter.java <OrbitAdmin.jar entrada> <saida.jar> <OrbitChatCenter.class>
 * O fonte do OrbitChat no repositório é uma decompilação que não compila. Este utilitário troca, no JAR já compilado,
 * os corpos de OrbitChat.visualWidth e OrbitChat.centered por chamadas a OrbitChatCenter e acrescenta essa classe.
 */
public final class PatchChatCenter {
    private static final String CHAT = "net/redeorbit/admin/OrbitChat.class";
    private static final String HELPER = "net/redeorbit/admin/OrbitChatCenter.class";

    public static void main(String[] args) throws Exception {
        Path in = Path.of(args[0]), out = Path.of(args[1]), helper = Path.of(args[2]);
        try (ZipFile zip = new ZipFile(in.toFile()); OutputStream os = Files.newOutputStream(out); ZipOutputStream zos = new ZipOutputStream(os)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.getName().equals(HELPER)) continue;
                zos.putNextEntry(new ZipEntry(entry.getName()));
                try (InputStream is = zip.getInputStream(entry)) {
                    byte[] data = is.readAllBytes();
                    zos.write(entry.getName().equals(CHAT) ? patch(data) : data);
                }
                zos.closeEntry();
            }
            zos.putNextEntry(new ZipEntry(HELPER));
            zos.write(Files.readAllBytes(helper));
            zos.closeEntry();
        }
        System.out.println("OK " + out);
    }

    private static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        String chat = "net/redeorbit/admin/OrbitChat", helper = "net/redeorbit/admin/OrbitChatCenter";
        int patched = 0;
        String fieldDesc = null;
        for (var f : node.fields) if (f.name.equals("config")) fieldDesc = f.desc;
        for (MethodNode m : node.methods) {
            boolean width = m.name.equals("visualWidth") && m.desc.equals("(Lnet/kyori/adventure/text/Component;Ljava/lang/String;)I");
            boolean center = m.name.equals("centered") && m.desc.equals("(Lnet/kyori/adventure/text/Component;Ljava/lang/String;)Lnet/kyori/adventure/text/Component;");
            if (!width && !center) continue;
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            m.localVariables = null;
            m.visibleLocalVariableAnnotations = null;
            m.invisibleLocalVariableAnnotations = null;
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            if (width) {
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "width", "(Lnet/kyori/adventure/text/Component;Ljava/lang/String;)I", false));
                m.instructions.add(new InsnNode(Opcodes.IRETURN));
            } else {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, chat, "config", fieldDesc));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "center",
                        "(Lnet/kyori/adventure/text/Component;Ljava/lang/String;Lorg/bukkit/configuration/file/YamlConfiguration;)Lnet/kyori/adventure/text/Component;", false));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            m.maxStack = 4;
            m.maxLocals = 3;
            patched++;
        }
        if (patched != 2) throw new IllegalStateException("Esperava 2 métodos, encontrei " + patched);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
