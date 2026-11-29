import com.sun.source.tree.VariableTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.DocTrees;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import javax.tools.Diagnostic;
import javax.tools.ToolProvider;

class CheckJavaConventions {
    private static final Set<String> TEST_ANNOTATIONS = Set.of(
            "Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate");

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        try (var paths = Files.walk(root)) {
            var files = paths.filter(path -> inSourceSet(path, "main") || inSourceSet(path, "test"))
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted().toList();
            if (files.isEmpty()) return;

            var compiler = ToolProvider.getSystemJavaCompiler();
            try (var manager = compiler.getStandardFileManager(null, null, null)) {
                var task = (JavacTask) compiler.getTask(null, manager, null, null, null,
                        manager.getJavaFileObjectsFromPaths(files));
                var docs = DocTrees.instance(task);
                var positions = Trees.instance(task).getSourcePositions();
                boolean valid = true;
                for (CompilationUnitTree unit : task.parse()) {
                    var missing = new java.util.ArrayList<String>();
                    boolean testSource = inSourceSet(Path.of(unit.getSourceFile().toUri()), "test");
                    new TreePathScanner<Void, Void>() {
                        @Override
                        public Void visitVariable(VariableTree declaration, Void unused) {
                            // javac supplies an implicit type, without a source span, for enum constants.
                            if (!testSource && getCurrentPath().getParentPath().getLeaf().getKind() == Tree.Kind.ENUM
                                    && positions.getEndPosition(unit, declaration.getType()) == Diagnostic.NOPOS) {
                                String comment = docs.getDocComment(getCurrentPath());
                                if (comment == null || comment.isBlank()) {
                                    long line = unit.getLineMap().getLineNumber(positions.getStartPosition(unit, declaration));
                                    missing.add("%s:%d %s — enum 상수에 의미를 설명하는 Javadoc을 추가하세요."
                                            .formatted(unit.getSourceFile().getName(), line, declaration.getName()));
                                }
                            }
                            return super.visitVariable(declaration, unused);
                        }

                        @Override
                        public Void visitMethod(MethodTree method, Void unused) {
                            if (!testSource) return super.visitMethod(method, unused);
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

    private static boolean inSourceSet(Path path, String sourceSet) {
        return path.toString().replace('\\', '/').contains("/src/" + sourceSet + "/java/");
    }
}
