// Read-only inventory. Use component-map.sh at the revision being reviewed.
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import org.jetbrains.kotlin.cli.jvm.compiler.*;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement;
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.psi.*;

class ComponentMap {
    static final Path root = Path.of("apps/android/app/src/lab/kotlin/id/lajur/lab");
    static final Map<String, String> roles = new HashMap<>();
    static final Set<String> folds = Set.of("InsightFold", "MotionVisibility", "SectionRow");
    static final Pattern hint = Pattern.compile("\"([^\"\\n]{1,70})\"");
    static final Map<String, Integer> totals = new TreeMap<>();

    static void group(String role, String names) {
        for (String name : names.split(" ")) roles.put(name, role);
    }

    static String csv(String text) {
        String safe = text.strip().replaceAll("\\s+", " ");
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    // Read the actual modifier or selector parameter only. A nested button in
    // a content lambda belongs to its own call site, never to the container.
    static String selector(KtCallExpression call, String name) {
        int index = 0;
        for (var arg : call.getValueArguments()) {
            var expr = arg.getArgumentExpression();
            if (expr == null || expr instanceof KtLambdaExpression) continue;
            String key = arg.isNamed() ? arg.getArgumentName().getAsName().asString() : "";
            if ("tag".equals(key) || (index == 2 && Set.of("TextEntry", "Field", "SearchEntry").contains(name))) {
                return expr.getText();
            }
            if (expr.getText().contains("testTag(")) {
                for (var nested : PsiTreeUtil.findChildrenOfType(expr, KtCallExpression.class)) {
                    var fn = nested.getCalleeExpression();
                    if (fn != null && fn.getText().equals("testTag") && !nested.getValueArguments().isEmpty())
                        return nested.getValueArguments().get(0).getText();
                }
            }
            index++;
        }
        return "";
    }

    static void scan(KtFile file, String path) {
        var errors = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement.class);
        if (!errors.isEmpty()) throw new IllegalStateException(path + " " + errors.iterator().next());
        var doc = Objects.requireNonNull(file.getViewProvider().getDocument());
        file.accept(new KtTreeVisitorVoid() {
            final Deque<String> inside = new ArrayDeque<>();

            @Override public void visitCallExpression(KtCallExpression call) {
                var callee = call.getCalleeExpression();
                String name = callee == null ? "" : callee.getText();
                String role = roles.get(name);
                if (role == null) {
                    super.visitCallExpression(call);
                    return;
                }
                if (name.equals("CatalogRow")) {
                    for (var arg : call.getValueArguments()) {
                        if (!arg.isNamed() || !"mode".equals(arg.getArgumentName().getAsName().asString())) continue;
                        String mode = arg.getText();
                        role = mode.contains("RowMode.Disclosure") ? "Buka rincian" : "Pilihan";
                    }
                }
                KtNamedFunction function = PsiTreeUtil.getParentOfType(call, KtNamedFunction.class);
                int offset = callee.getTextOffset();
                int line = doc.getLineNumber(offset);
                int column = offset - doc.getLineStartOffset(line);
                var match = hint.matcher(call.getText());
                String label = match.find() ? match.group(1) : "";
                String owner = function == null ? "" : Objects.toString(function.getName(), "");
                System.out.println(String.join(",", csv(path), String.valueOf(line + 1),
                    String.valueOf(column + 1), csv(owner), csv(name), csv(role), csv(label),
                    csv(String.join(" / ", inside)), csv(selector(call, name))));
                totals.merge(role, 1, Integer::sum);
                boolean fold = folds.contains(name) || role.equals("Buka rincian");
                if (fold) inside.addLast(name + " L" + (line + 1));
                super.visitCallExpression(call);
                if (fold) inside.removeLast();
            }
        });
    }

    public static void main(String[] args) throws Exception {
        group("Permukaan", "PageHost Card CatalogGroup floatingControl toolbarGlass dockSelection NavigationPreview");
        group("Tindakan", "Action BareAction IntentAction LajurIconAction LajurIconButton Confirmation");
        group("Pilihan", "DetailChoice CatalogRadio KindTrack ChoiceSegments SmallToggle SelectionGlyph motionOption PeriodStep");
        group("Formulir", "Field TextEntry SearchEntry PlanningDate");
        group("Navigasi", "DetailHeading SectionRow InsightFold MotionVisibility");
        group("Gerak", "rememberReveal RevealItem motionClick motionIconClick choiceFill");
        group("Nilai", "ProjectionChart FittedRollingMoney RatioRail BookJournalRow");
        group("Baris", "CatalogRow CatalogLink");
        var lifetime = Disposer.newDisposable();
        try (var files = Files.walk(root)) {
            var env = KotlinCoreEnvironment.createForProduction(lifetime,
                new CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var factory = new KtPsiFactory(env.getProject(), false);
            var paths = files.filter(p -> p.toString().endsWith(".kt")).sorted().toList();
            System.out.println("Berkas,Baris,Kolom,Fungsi,Panggilan,Peran,Petunjuk teks,Pembungkus lokal,Ekspresi ID");
            for (var path : paths) {
                var source = Files.readString(path).replace("\r\n", "\n");
                scan(factory.createFile(path.getFileName().toString(), source), root.relativize(path).toString());
            }
            System.err.println(paths.size() + " files, " + totals.values().stream().mapToInt(i -> i).sum()
                + " calls " + totals);
        } finally {
            Disposer.dispose(lifetime);
        }
    }
}
