package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Editor;

public final class SendSelectionAction extends AnAction {
    @Override
    public void actionPerformed(AnActionEvent event) {
        Editor editor = EditorContext.fromAction(event);
        AssistantActions.sendSelection(EditorContext.project(event.getProject(), editor), editor);
    }
}
