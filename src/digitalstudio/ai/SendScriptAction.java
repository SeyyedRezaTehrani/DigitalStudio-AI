package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Editor;

public final class SendScriptAction extends AnAction {
    @Override
    public void update(AnActionEvent event) {
        event.getPresentation().setEnabledAndVisible(EditorContext.embedded(EditorContext.fromAction(event)));
    }

    @Override
    public void actionPerformed(AnActionEvent event) {
        Editor editor = EditorContext.fromAction(event);
        AssistantActions.sendScript(EditorContext.project(event.getProject(), editor), editor);
    }
}
