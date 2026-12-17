package digitalstudio.ai;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.TextEditor;
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;

import java.awt.datatransfer.DataFlavor;

final class PanelFileInput {
    private final Project project;
    private final AssistantPanel panel;

    PanelFileInput(Project project, AssistantPanel panel) {
        this.project = project;
        this.panel = panel;
    }

    void openTab() {
        VirtualFile file = activeFile();
        if (file == null) {
            panel.showInputMessage("Open a file in the editor or use Choose file.");
            return;
        }
        loadFile(file);
    }

    void chooseFile() {
        FileChooserDescriptor chooser = FileChooserDescriptorFactory.createSingleLocalFileDescriptor();
        chooser.setTitle("Choose a text file for DigitalStudio AI");
        VirtualFile initialFile = activeFile();
        if (initialFile == null || !initialFile.isInLocalFileSystem()) {
            initialFile = project.getBaseDir();
        }
        VirtualFile chosen = FileChooser.chooseFile(chooser, panel, project, initialFile);
        if (chosen != null) {
            loadFile(chosen);
        }
    }

    void pasteCode() {
        String text = CopyPasteManager.getInstance().getContents(DataFlavor.stringFlavor);
        if (text == null || text.trim().isEmpty()) {
            panel.showInputMessage("Copy code in the editor first, then choose Paste code.");
            return;
        }
        if (text.length() > SelectionTarget.MAX_FRAGMENT_CHARACTERS) {
            panel.showInputMessage("Copy up to " + SelectionTarget.MAX_FRAGMENT_CHARACTERS + " characters.");
            return;
        }
        panel.setSelection(text, null, RequestContext.forFile(project, activeFile(), SelectionTarget.Scope.SELECTION));
    }

    private VirtualFile activeFile() {
        FileEditorManagerEx manager = FileEditorManagerEx.getInstanceEx(project);
        VirtualFile file = manager == null ? null : manager.getCurrentFile();
        return file == null || !file.isValid() ? null : file;
    }

    private void loadFile(VirtualFile file) {
        SelectionTarget target = SelectionTarget.captureFile(project, file);
        if (target == null) {
            panel.showInputMessage("Choose a non-empty text file of up to "
                    + SelectionTarget.MAX_FILE_CHARACTERS + " characters, or paste a smaller selection.");
            return;
        }
        panel.setSelection(target.text, hasTextEditor(project, file) ? target : null, target.context);
    }

    static boolean hasTextEditor(Project project, VirtualFile file) {
        FileEditorManager manager = FileEditorManager.getInstance(project);
        return manager != null && manager.getSelectedEditor(file) instanceof TextEditor;
    }
}
