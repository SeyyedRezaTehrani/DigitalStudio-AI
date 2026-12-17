package digitalstudio.ai;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class RequestContext {
    private static final Pattern SCRIPT_CDATA = Pattern.compile(
            "<(?:[\\w.-]+:)?script(?=[\\s>])[^>]*>\\s*<!\\[CDATA\\[(.*?)\\]\\]>", Pattern.DOTALL);
    final String language;
    final String path;
    final String editorName;
    final SelectionTarget.Scope scope;
    private final boolean embedded;

    private RequestContext(String language, String path, String editorName,
                           SelectionTarget.Scope scope, boolean embedded) {
        this.language = language;
        this.path = path;
        this.editorName = editorName;
        this.scope = scope;
        this.embedded = embedded;
    }

    static RequestContext capture(Project project, Document document, VirtualFile file, int start, int end,
                                  SelectionTarget.Scope scope, boolean embedded) {
        String language = languageOf(file);
        if (scope == SelectionTarget.Scope.SELECTION && !embedded
                && insideScript(document.getCharsSequence(), start, end)) {
            language = "Groovy";
        }
        if (embedded && (language == null || "Grace".equalsIgnoreCase(language))) {
            language = "Groovy";
        }

        VirtualFile contextFile = file;
        String editorName = null;
        if (embedded && EditorContext.isEditorFile(file)) {
            editorName = file == null ? null : file.getName();
            FileEditorManager manager = FileEditorManager.getInstance(project);
            VirtualFile[] selected = manager == null ? new VirtualFile[0] : manager.getSelectedFiles();
            contextFile = selected.length == 1 && !EditorContext.isEditorFile(selected[0]) ? selected[0] : null;
        }
        return new RequestContext(language, relativePath(project, contextFile), editorName, scope, embedded);
    }

    static RequestContext forFile(Project project, VirtualFile file, SelectionTarget.Scope scope) {
        return new RequestContext(languageOf(file), relativePath(project, file), null, scope, false);
    }

    static boolean insideScript(CharSequence source, int start, int end) {
        int first = 0;
        while (first < source.length()
                && (Character.isWhitespace(source.charAt(first)) || source.charAt(first) == '\uFEFF')) {
            first++;
        }
        if (first == source.length() || source.charAt(first) != '<') {
            return false;
        }
        Matcher scripts = SCRIPT_CDATA.matcher(source);
        while (scripts.find() && scripts.start(1) <= start) {
            if (end <= scripts.end(1)) {
                return true;
            }
        }
        return false;
    }

    private static String languageOf(VirtualFile file) {
        if (file == null) {
            return null;
        }
        String extension = file.getExtension();
        if (extension != null) {
            switch (extension.toLowerCase(Locale.ROOT)) {
                case "js":
                case "mjs":
                case "cjs":
                    return "JavaScript";
                case "jsx":
                    return "JSX (JavaScript)";
                case "ts":
                case "mts":
                case "cts":
                    return "TypeScript";
                case "tsx":
                    return "TSX (TypeScript)";
                case "css":
                    return "CSS";
                case "html":
                case "htm":
                    return "HTML";
                case "json":
                    return "JSON";
                case "groovy":
                case "gvy":
                case "gy":
                case "gsh":
                    return "Groovy";
                default:
                    break;
            }
        }
        FileType type = file.getFileType();
        if (type instanceof LanguageFileType) {
            return ((LanguageFileType) type).getLanguage().getDisplayName();
        }
        String id = type.getName();
        return "PLAIN_TEXT".equalsIgnoreCase(id) || "UNKNOWN".equalsIgnoreCase(id) ? null : id;
    }

    private static String relativePath(Project project, VirtualFile file) {
        if (file == null) {
            return null;
        }
        VirtualFile base = project.getBaseDir();
        String path = base == null ? null : VfsUtilCore.getRelativePath(file, base, '/');
        return (path == null ? file.getName() : path).replace('\r', ' ').replace('\n', ' ');
    }

    String label() {
        return scope == SelectionTarget.Scope.FILE && path != null
                ? scope.label + ": " + path.substring(path.lastIndexOf('/') + 1) : scope.label;
    }

    String addTo(String instruction) {
        StringBuilder context = new StringBuilder("DigitalStudio editor context\n");
        context.append("Scope: ").append(scope.label);
        if (embedded) {
            context.append(" in the embedded script editor");
        }
        if (path != null) {
            context.append("\nFile path: ").append(path);
        }
        if (editorName != null) {
            context.append("\nEditor: ").append(editorName.replace('\r', ' ').replace('\n', ' '));
        }
        if (language != null) {
            context.append("\nLanguage: ").append(language);
            context.append("\nUse this language for any code you generate unless the user explicitly requests a translation.");
        } else {
            context.append("\nPreserve the original language and syntax of any code you modify.");
        }
        if (embedded) {
            context.append("\nPreserve DigitalStudio APIs and runtime bindings when editing the script.");
        }
        if ("Groovy".equalsIgnoreCase(language)) {
            context.append("\nTarget Huawei DigitalStudio Groovy on Java 8. Respect dynamic bindings, "
                    + "BigDecimal arithmetic and null-safe access. Preserve $BC, $BS, callBusinessService, "
                    + "getContextAccessor, getNowDate, log, injected variables and the resp contract where present. "
                    + "Keep query keys and scalar versus list argument shapes. Never assume a service lookup is pure.");
        }
        return context.append("\n\n").append(instruction).toString();
    }
}
