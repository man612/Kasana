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
                    var keys = new HashSet<String>();
                    for (var arg : call.getValueArguments()) {
                        if (arg.isNamed()) keys.add(arg.getArgumentName().getAsName().asString());
                    }
                    if (keys.contains("expanded")) role = "Buka rincian";
                    else if (keys.contains("selected")) role = "Pilihan";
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
                    csv(String.join(" / ", inside))));
                totals.merge(role, 1, Integer::sum);
                boolean fold = folds.contains(name) || role.equals("Buka rincian");
                if (fold) inside.addLast(name + " L" + (line + 1));
                super.visitCallExpression(call);
                if (fold) inside.removeLast();
            }
        });
    }

    public static void main(String[] args) throws Exception {
        group("Permukaan", "Card CatalogGroup floatingControl toolbarGlass dockSelection NavigationPreview");
        group("Tindakan", "Action BareAction IntentAction LajurIconAction LajurIconButton Confirmation");
        group("Pilihan", "KindTrack ChoiceSegments SmallToggle SelectionGlyph motionOption PeriodStep");
        group("Formulir", "Field TextEntry SearchEntry PlanningDate");
        group("Navigasi", "DetailHeading SectionRow InsightFold MotionVisibility");
        group("Gerak", "rememberReveal RevealItem motionClick motionIconClick choiceFill");
        group("Nilai", "ProjectionChart FittedRollingMoney RatioRail BookJournalRow");
        group("Baris", "CatalogRow");
        var lifetime = Disposer.newDisposable();
        try (var files = Files.walk(root)) {
            var env = KotlinCoreEnvironment.createForProduction(lifetime,
                new CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var factory = new KtPsiFactory(env.getProject(), false);
            var paths = files.filter(p -> p.toString().endsWith(".kt")).sorted().toList();
            System.out.println("Berkas,Baris,Kolom,Fungsi,Panggilan,Peran,Petunjuk teks,Pembungkus lokal");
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
