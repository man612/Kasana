// Offline Kotlin PSI inventory using the same compiler artifacts as the Android build.
// This extracts syntactic calls only. It does not infer runtime dispatch or coverage.
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles;
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.com.intellij.psi.PsiElement;
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement;
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.psi.*;

class LedgerCalls {
    private static String owner(PsiElement node) {
        var names = new LinkedList<String>();
        for (var p = node.getParent(); p != null; p = p.getParent()) {
            if (p instanceof KtNamedFunction f && f.getName() != null) names.addFirst(f.getName());
        }
        return names.isEmpty() ? "-" : String.join(".", names);
    }

    private static void emit(String file, int line, String kind, String name, String enclosing, String detail) {
        System.out.println(String.join("\t", file, Integer.toString(line), kind, name, enclosing,
            detail.replaceAll("[\\t\\n\\r]+", " ")));
    }

    public static void main(String[] paths) throws Exception {
        var disposable = Disposer.newDisposable();
        try {
            var env = KotlinCoreEnvironment.createForProduction(disposable, new CompilerConfiguration(),
                EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var factory = new KtPsiFactory(env.getProject(), false);
            for (String path : paths) {
                var file = factory.createFile(Path.of(path).getFileName().toString(), Files.readString(Path.of(path)));
                var error = PsiTreeUtil.findChildOfType(file, PsiErrorElement.class);
                if (error != null) throw new IllegalStateException(path + " " + error.getErrorDescription());
                var doc = file.getViewProvider().getDocument();
                var aliases = new HashMap<String,String>();
                for (var imp : file.getImportDirectives()) {
                    if (imp.getAliasName() != null && imp.getImportedFqName() != null)
                        aliases.put(imp.getAliasName(), imp.getImportedFqName().shortName().asString());
                }
                for (var node : PsiTreeUtil.collectElementsOfType(file, KtNamedFunction.class)) {
                    if (node.getName() == null) continue;
                    boolean composable = node.getAnnotationEntries().stream()
                        .anyMatch(a -> a.getShortName() != null && a.getShortName().asString().equals("Composable"));
                    if (composable) emit(path, doc.getLineNumber(node.getTextOffset())+1,
                        "compose", node.getName(), owner(node), "");
                }
                for (var call : PsiTreeUtil.collectElementsOfType(file, KtCallExpression.class)) {
                    var callee = call.getCalleeExpression();
                    if (callee == null) continue;
                    var name = aliases.getOrDefault(callee.getText(), callee.getText());
                    if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) continue;
                    var detail = "";
                    if (name.equals("testTag") || name.equals("motionSelect") || name.equals("motionOption")) {
                        var args = call.getValueArgumentList();
                        if (args != null) detail = args.getText().replaceAll("\\s+", " ");
                    }
                    emit(path, doc.getLineNumber(callee.getTextOffset())+1, "call", name, owner(call), detail);
                }
                for (var ref : PsiTreeUtil.collectElementsOfType(file, KtDotQualifiedExpression.class)) {
                    String type = ref.getReceiverExpression() instanceof KtNameReferenceExpression receiver
                        ? receiver.getReferencedName() : "";
                    if (!Set.of("Panel", "Tab", "FeatureRoute", "ReportKind", "LajurSpacing", "Motion").contains(type)) continue;
                    if (ref.getSelectorExpression() instanceof KtNameReferenceExpression value)
                        emit(path, doc.getLineNumber(ref.getTextOffset())+1, type,
                            value.getReferencedName(), owner(ref), "");
                }
            }
        } finally {
            Disposer.dispose(disposable);
        }
    }
}
