package digitalstudio.ai;

import com.intellij.openapi.actionSystem.ActionPlaces;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;

public final class SendFileAction extends AnAction {
    @Override
    public void actionPerformed(AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) {
            return;
        }

        VirtualFile[] files = event.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY);
        if (files != null && files.length > 1) {
            Messages.showInfoMessage(project, "Choose one file at a time.", "DigitalStudio AI");
            return;
        }
        VirtualFile file = files != null && files.length == 1
                ? files[0] : event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (file == null) {
            Editor editor = event.getData(CommonDataKeys.EDITOR);
            if (editor != null) {
                file = FileDocumentManager.getInstance().getFile(editor.getDocument());
            }
        }

        SelectionTarget target = SelectionTarget.captureFile(project, file);
        if (target == null) {
            Messages.showInfoMessage(project,
                    "Choose a non-empty text file of at most " + SelectionTarget.MAX_FILE_CHARACTERS
                            + " characters. For a larger file, choose a smaller selection in the editor.",
                    "DigitalStudio AI");
            return;
        }
        boolean webTab = ActionPlaces.EDITOR_TAB_POPUP.equals(event.getPlace())
                && !PanelFileInput.hasTextEditor(project, file);
        AssistantActions.show(project, target.text, webTab ? null : target, target.context, false);
    }
}
