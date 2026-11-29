import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import javax.tools.ToolProvider;

class CheckTestDisplayNames {
    private static final Set<String> TEST_ANNOTATIONS = Set.of(
            "Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate");

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        try (var paths = Files.walk(root)) {
            var files = paths.filter(path -> path.toString().replace('\\', '/').contains("/src/test/java/"))
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted().toList();
            if (files.isEmpty()) return;

            var compiler = ToolProvider.getSystemJavaCompiler();
            try (var manager = compiler.getStandardFileManager(null, null, null)) {
                var task = (JavacTask) compiler.getTask(null, manager, null, null, null,
                        manager.getJavaFileObjectsFromPaths(files));
                var positions = Trees.instance(task).getSourcePositions();
                boolean valid = true;
                for (CompilationUnitTree unit : task.parse()) {
                    var missing = new java.util.ArrayList<String>();
                    new TreeScanner<Void, Void>() {
                        @Override
                        public Void visitMethod(MethodTree method, Void unused) {
                            var names = method.getModifiers().getAnnotations().stream()
                                    .map(annotation -> annotation.getAnnotationType().toString())
                                    .map(name -> name.substring(name.lastIndexOf('.') + 1))
                                    .toList();
                            if (names.stream().anyMatch(TEST_ANNOTATIONS::contains)
                                    && !names.contains("DisplayName")) {
                                long line = unit.getLineMap().getLineNumber(positions.getStartPosition(unit, method));
                                missing.add("%s:%d %s — 테스트 메서드에 @DisplayName을 추가하세요."
                                        .formatted(unit.getSourceFile().getName(), line, method.getName()));
                            }
                            return super.visitMethod(method, unused);
                        }
                    }.scan(unit, null);
                    missing.forEach(System.err::println);
                    valid &= missing.isEmpty();
                }
                if (!valid) System.exit(2);
            }
        }
    }
}
