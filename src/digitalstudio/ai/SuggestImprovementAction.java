package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Editor;

public final class SuggestImprovementAction extends AnAction {
    @Override
    public void update(AnActionEvent event) {
        Editor editor = EditorContext.fromAction(event);
        event.getPresentation().setEnabled(editor != null && !editor.isViewer());
    }

    @Override
    public void actionPerformed(AnActionEvent event) {
        Editor editor = EditorContext.fromAction(event);
        AssistantActions.suggestImprovement(EditorContext.project(event.getProject(), editor), editor);
    }
}
