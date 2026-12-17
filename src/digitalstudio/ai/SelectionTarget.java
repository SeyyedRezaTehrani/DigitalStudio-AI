package digitalstudio.ai;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.SelectionModel;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;

final class SelectionTarget {
    static final int MAX_FILE_CHARACTERS = 24000;
    final boolean wholeFile;
    final Project project;
    final Document document;
    final VirtualFile file;
    final int start;
    final int end;
    final String text;
    private final long stamp;

    private SelectionTarget(Project project, Document document, VirtualFile file,
                            int start, int end, String text, boolean wholeFile) {
        this.project = project;
        this.wholeFile = wholeFile;
        this.document = document;
        this.file = file;
        this.start = start;
        this.end = end;
        this.text = text;
        this.stamp = document.getModificationStamp();
    }

    static SelectionTarget capture(Project project, Editor editor) {
        if (editor == null) {
            return null;
        }
        SelectionModel selection = editor.getSelectionModel();
        Document document = editor.getDocument();
        VirtualFile file = FileDocumentManager.getInstance().getFile(document);
        String text = selection.getSelectedText();
        int start = selection.getSelectionStart();
        int end = selection.getSelectionEnd();
        if (file == null || text == null || text.isEmpty()
                || editor.getCaretModel().getCaretCount() != 1
                || !text.equals(document.getText(new TextRange(start, end)))) {
            return null;
        }
        return new SelectionTarget(project, document, file, start, end, text, false);
    }

    static SelectionTarget captureFile(Project project, VirtualFile file) {
        if (file == null || !file.isValid() || file.isDirectory() || file.getFileType().isBinary()) {
            return null;
        }
        Document document = FileDocumentManager.getInstance().getDocument(file);
        if (document == null || document.getTextLength() == 0
                || document.getTextLength() > MAX_FILE_CHARACTERS) {
            return null;
        }
        return new SelectionTarget(project, document, file, 0,
                document.getTextLength(), document.getText(), true);
    }

    String replacementInFile(String original, String replacement) {
        return replaceRange(original, start, end, replacement);
    }

    static String replaceRange(String original, int start, int end, String replacement) {
        return original.substring(0, start) + replacement + original.substring(end);
    }

    boolean canApply() {
        return !project.isDisposed() && file.isValid() && file.isWritable()
                && document.isWritable() && document.getModificationStamp() == stamp
                && FileDocumentManager.getInstance().getFile(document) == file
                && end <= document.getTextLength()
                && text.equals(document.getText(new TextRange(start, end)));
    }
}
