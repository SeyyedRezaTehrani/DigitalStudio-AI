package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;

public final class SendSelectionAction extends AnAction {
    @Override
    public void actionPerformed(AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) {
            return;
        }
        Editor editor = event.getData(CommonDataKeys.EDITOR);
        String selection = editor == null ? null : editor.getSelectionModel().getSelectedText();
        SelectionTarget target = SelectionTarget.capture(project, editor);
        ToolWindow window = ToolWindowManager.getInstance(project)
                .getToolWindow(AssistantToolWindow.ID);
        if (window != null) {
            window.activate(() -> {
                Content content = window.getContentManager().getSelectedContent();
                if (content != null && content.getComponent() instanceof AssistantPanel) {
                    ((AssistantPanel) content.getComponent()).setSelection(selection, target);
                }
            });
        }
    }
}
