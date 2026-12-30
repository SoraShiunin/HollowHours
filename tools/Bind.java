import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.regex.Pattern;

/** Build-only generator. The Blood compiler owns the signatures, including slice lengths. */
public class Bind {
    private static final Pattern FUNCTION = Pattern.compile("extern\\s+(\\w+)\\s+(\\w+)\\s*\\(([^)]*)\\);");
    private static final Pattern PARAMETER = Pattern.compile("(const\\s+)?(\\w+)\\s+(\\*)?(\\w+)");
    private static final Path OUTPUT = Path.of("target/generated-sources/blood/net/safirey/hollowhours/Blood.java");

    public static void main(String[] args) throws Exception {
        Path header = Path.of("target/hollow.h").toAbsolutePath();
        Path module = Path.of("target/classes/hollow.wasm").toAbsolutePath();
        Files.createDirectories(module.getParent());
        Files.createDirectories(OUTPUT.getParent());
        // On Windows the linker can fail when replacing an existing module.
        // Link outside the class tree and promote only a completed output pair.
        Path scratch = Files.createTempDirectory(header.getParent(), "blood-link-");
        Path linked = scratch.resolve(module.getFileName());
        Path signatures = scratch.resolve(header.getFileName());
        try {
            var compiler = new ProcessBuilder("blood", "build", "hollow", "--target", "wasm32-unknown-unknown",
                    "--emit", "cdylib", "--emit-header", signatures.toString(), "-o", linked.toString());
            compiler.directory(Path.of("blood").toFile());
            // The JVM interpreter uses the scalar Wasm instruction set.
            compiler.environment().put("BLOOD_CPU", "-mno-simd128");
            if (compiler.inheritIO().start().waitFor() != 0) {
                throw new IllegalStateException("Blood build failed. Run blood check in blood/ for diagnostics.");
            }
            Files.move(signatures, header, StandardCopyOption.REPLACE_EXISTING);
            Files.move(linked, module, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(signatures);
            Files.deleteIfExists(linked);
            Files.deleteIfExists(scratch);
        }
        var java = new StringBuilder("""
                // Generated from the Blood compiler's target/hollow.h. Do not edit.
                package net.safirey.hollowhours;

                import com.dylibso.chicory.runtime.ExportFunction;

                final class Blood {
                    private Blood() {}
                    private static final BloodVm VM = new BloodVm();
                """);
        int count = 0;
        var functions = FUNCTION.matcher(Files.readString(header));
        while (functions.find()) {
            bind(java, functions.group(1), functions.group(2), functions.group(3).trim());
            count++;
        }
        if (count == 0) throw new IllegalStateException("Blood produced no bindings");
        Files.writeString(OUTPUT, java.append("}\n"));
        System.out.println("Bound " + count + " Blood functions in " + module.getFileName());
    }

    private static String javaType(String c) {
        return switch (c) {
            case "bool" -> "boolean";
            case "int32_t" -> "int";
            case "int64_t" -> "long";
            case "double", "void" -> c;
            default -> throw new IllegalArgumentException("Unsupported Blood ABI type " + c);
        };
    }

    private static String scalar(String type, String value, boolean input) {
        return switch (type) {
            case "boolean" -> input ? value + " ? 1 : 0" : value + " != 0";
            case "double" -> (input ? "Double.doubleToRawLongBits(" : "Double.longBitsToDouble(") + value + ")";
            case "int" -> input ? value : "(int) " + value;
            default -> value;
        };
    }

    private static void bind(StringBuilder code, String cType, String name, String raw) {
        String result = javaType(cType);
        var signature = new ArrayList<String>();
        var actuals = new ArrayList<String>();
        var before = new StringBuilder();
        var after = new StringBuilder();
        String[] parts = raw.equals("void") ? new String[0] : raw.split(",\\s*");
        for (int i = 0; i < parts.length; i++) {
            var field = PARAMETER.matcher(parts[i]);
            if (!field.matches()) throw new IllegalArgumentException(name + ": " + parts[i]);
            String type = javaType(field.group(2));
            // Preserve the compiler's parameter names for IDE hints at calls
            // with several flags. Prefix to avoid collisions with Java keywords.
            String arg = "in_" + field.group(4).replaceFirst("_ptr$", "");
            if (field.group(3) == null) {
                signature.add(type + " " + arg);
                actuals.add(scalar(type, arg, true));
                continue;
            }
            String ptr = "ptr" + signature.size();
            String length = field.group(4).replaceFirst("_ptr$", "_len");
            if (++i >= parts.length || !parts[i].equals("size_t " + length)) {
                throw new IllegalArgumentException(name + " must use a slice for " + field.group(4));
            }
            signature.add(type + "[] " + arg);
            actuals.add(ptr);
            actuals.add(arg + ".length");
            before.append("        int " + ptr + " = VM.put(" + arg + ");\n");
            if (field.group(1) == null) after.append("        VM.get(" + ptr + ", " + arg + ");\n");
        }
        code.append("\n    private static final ExportFunction fn_" + name + " = VM.bind(\"" + name + "\");\n")
            .append("    static " + result + " " + name + "(" + String.join(", ", signature) + ") {\n")
            .append("        VM.begin();\n").append(before)
            .append("        " + (result.equals("void") ? "" : "long value = "))
            .append("fn_" + name + ".apply(" + String.join(", ", actuals) + ")")
            .append(result.equals("void") ? ";\n" : "[0];\n").append(after);
        if (!result.equals("void")) code.append("        return " + scalar(result, "value", false) + ";\n");
        code.append("    }\n");
    }
}
