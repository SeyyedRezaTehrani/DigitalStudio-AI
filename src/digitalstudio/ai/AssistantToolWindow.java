package digitalstudio.ai;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;

public final class AssistantToolWindow implements ToolWindowFactory {
    static final String ID = "DigitalStudio AI";

    @Override
    public void createToolWindowContent(Project project, ToolWindow window) {
        Content content = ContentFactory.SERVICE.getInstance()
                .createContent(new AssistantPanel(project), "", false);
        window.getContentManager().addContent(content);
    }
}
