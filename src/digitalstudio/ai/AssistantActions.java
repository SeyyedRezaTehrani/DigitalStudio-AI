package digitalstudio.ai;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;

final class AssistantActions {
    private AssistantActions() {
    }

    static void show(Project project, String text, SelectionTarget target) {
        ToolWindow window = ToolWindowManager.getInstance(project)
                .getToolWindow(AssistantToolWindow.ID);
        if (window != null) {
            window.activate(() -> {
                Content content = window.getContentManager().getSelectedContent();
                if (content != null && content.getComponent() instanceof AssistantPanel) {
                    ((AssistantPanel) content.getComponent()).setSelection(text, target);
                }
            });
        }
    }
}
