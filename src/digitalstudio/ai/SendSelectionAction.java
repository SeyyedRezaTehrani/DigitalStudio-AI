package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;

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
        AssistantActions.show(project, selection, target);
    }
}
