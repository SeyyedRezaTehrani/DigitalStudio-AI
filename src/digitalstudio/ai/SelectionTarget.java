package digitalstudio.ai;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.SelectionModel;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;

final class SelectionTarget {
    static final int MAX_FRAGMENT_CHARACTERS = 24000;
    static final int MAX_FILE_CHARACTERS = 120000;

    enum Scope {
        SELECTION("Selection"), FILE("Whole file"), SCRIPT("Whole script");

        final String label;

        Scope(String label) {
            this.label = label;
        }
    }

    final Scope scope;
    final Project project;
    final Document document;
    final int start;
    final int end;
    final String text;
    final RequestContext context;
    private final Editor editor;
    private final VirtualFile file;
    private final boolean embedded;
    private final long stamp;

    private SelectionTarget(Project project, Editor editor, Document document, VirtualFile file,
                            int start, int end, String text, Scope scope, boolean embedded) {
        this.project = project;
        this.editor = editor;
        this.document = document;
        this.file = file;
        this.start = start;
        this.end = end;
        this.text = text;
        this.scope = scope;
        this.embedded = embedded;
        this.stamp = document.getModificationStamp();
        this.context = RequestContext.capture(project, document, file, start, end, scope, embedded);
    }

    static SelectionTarget capture(Project project, Editor editor) {
        if (editor == null || editor.isDisposed() || editor.getCaretModel().getCaretCount() != 1) {
            return null;
        }
        SelectionModel selection = editor.getSelectionModel();
        Document document = editor.getDocument();
        String text = selection.getSelectedText();
        int start = selection.getSelectionStart();
        int end = selection.getSelectionEnd();
        if (text == null || text.isEmpty() || !text.equals(document.getText(new TextRange(start, end)))) {
            return null;
        }
        VirtualFile file = FileDocumentManager.getInstance().getFile(document);
        boolean embedded = EditorContext.embedded(editor);
        return new SelectionTarget(project, embedded ? editor : null, document, file, start, end,
                text, Scope.SELECTION, embedded);
    }

    static SelectionTarget captureScript(Project project, Editor editor) {
        if (!EditorContext.embedded(editor)) {
            return null;
        }
        Document document = editor.getDocument();
        if (!hasSupportedLength(document, MAX_FRAGMENT_CHARACTERS)) {
            return null;
        }
        String text = document.getText();
        VirtualFile file = FileDocumentManager.getInstance().getFile(document);
        if ((file != null && "XML".equalsIgnoreCase(file.getFileType().getName()))
                || startsWithXmlMarkup(text)) {
            return null;
        }
        return new SelectionTarget(project, editor, document, file, 0, text.length(),
                text, Scope.SCRIPT, true);
    }

    static boolean startsWithXmlMarkup(String text) {
        String start = text.trim();
        if (start.startsWith("\uFEFF")) {
            start = start.substring(1).trim();
        }
        return start.startsWith("<") && start.length() > 1
                && (Character.isLetter(start.charAt(1)) || start.charAt(1) == '?' || start.charAt(1) == '!');
    }

    static SelectionTarget captureFile(Project project, VirtualFile file) {
        if (file == null || !file.isValid() || file.isDirectory() || file.getFileType().isBinary()) {
            return null;
        }
        Document document = FileDocumentManager.getInstance().getDocument(file);
        if (!hasSupportedLength(document, MAX_FILE_CHARACTERS)) {
            return null;
        }
        return new SelectionTarget(project, null, document, file, 0, document.getTextLength(),
                document.getText(), Scope.FILE, false);
    }

    private static boolean hasSupportedLength(Document document, int maxCharacters) {
        return document != null && document.getTextLength() > 0
                && document.getTextLength() <= maxCharacters;
    }

    String name() {
        return embedded ? "Embedded script" : file.getName();
    }

    FileType fileType() {
        return file == null ? null : file.getFileType();
    }

    String replacementInDocument(String original, String replacement) {
        return replaceRange(original, start, end, replacement);
    }

    static String replaceRange(String original, int start, int end, String replacement) {
        return original.substring(0, start) + replacement + original.substring(end);
    }

    Project commandProject() {
        return editor == null ? project : editor.getProject();
    }

    boolean canApply() {
        return !project.isDisposed() && (editor == null || (!editor.isDisposed() && !editor.isViewer()
                && editor.getDocument() == document))
                && (file == null || (file.isValid() && file.isWritable()))
                && document.isWritable() && document.getModificationStamp() == stamp
                && FileDocumentManager.getInstance().getFile(document) == file
                && end <= document.getTextLength()
                && text.equals(document.getText(new TextRange(start, end)));
    }
}
