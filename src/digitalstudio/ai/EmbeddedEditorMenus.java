package digitalstudio.ai;

import com.intellij.ide.DataManager;
import com.intellij.ide.IdeEventQueue;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.actionSystem.ActionGroup;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.components.ApplicationComponent;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;

public final class EmbeddedEditorMenus implements ApplicationComponent {
    private final Disposable dispatcherLifetime = Disposer.newDisposable();

    @Override
    public void initComponent() {
        IdeEventQueue.getInstance().addDispatcher(this::dispatchPopup, dispatcherLifetime);
    }

    @Override
    public void disposeComponent() {
        Disposer.dispose(dispatcherLifetime);
    }

    @Override
    public String getComponentName() {
        return "DigitalStudioAI.EmbeddedEditorMenus";
    }

    private boolean dispatchPopup(AWTEvent event) {
        if (!(event instanceof MouseEvent)) {
            return false;
        }
        MouseEvent mouse = (MouseEvent) event;
        int id = mouse.getID();
        if ((id != MouseEvent.MOUSE_PRESSED && id != MouseEvent.MOUSE_RELEASED
                && id != MouseEvent.MOUSE_CLICKED)
                || (!mouse.isPopupTrigger() && !SwingUtilities.isRightMouseButton(mouse))) {
            return false;
        }
        Component component = mouse.getComponent();
        Editor editor = EditorContext.at(component, null);
        if (!EditorContext.embedded(editor) || editor.isViewer() || !component.isShowing()) {
            return false;
        }

        DataContext context = DataManager.getInstance().getDataContext(component);
        Project project = EditorContext.project(CommonDataKeys.PROJECT.getData(context), editor);
        if (project == null) {
            return false;
        }

        if (mouse.isPopupTrigger()) {
            showPopup(mouse, context, project, editor);
        }
        return true;
    }

    private static void showPopup(MouseEvent mouse, DataContext context, Project project, Editor editor) {
        ActionManager actions = ActionManager.getInstance();
        DefaultActionGroup popup = new DefaultActionGroup();
        String groupId = editor instanceof EditorEx ? ((EditorEx) editor).getContextMenuGroupId() : null;
        AnAction configured = groupId == null ? null : actions.getAction(groupId);
        if (!(configured instanceof ActionGroup)) {
            configured = actions.getAction("BasicEditorPopupMenu");
        }
        if (configured instanceof ActionGroup) {
            AnActionEvent menuEvent = AnActionEvent.createFromAnAction(configured, mouse, "EditorPopup", context);
            for (AnAction child : ((ActionGroup) configured).getChildren(menuEvent)) {
                String id = actions.getId(child);
                if (id == null || !id.startsWith("DigitalStudioAI.")) {
                    popup.add(child);
                }
            }
        }

        popup.addSeparator();
        popup.add(command("Send Selection to DigitalStudio AI", project, editor, AssistantActions::sendSelection));
        popup.add(command("Send Whole Script to DigitalStudio AI", project, editor, AssistantActions::sendScript));
        popup.add(command("Suggest Improvement with DigitalStudio AI", project, editor,
                AssistantActions::suggestImprovement));
        actions.createActionPopupMenu("EditorPopup", popup).getComponent()
                .show(mouse.getComponent(), mouse.getX(), mouse.getY());
    }

    private static AnAction command(String title, Project project, Editor editor, BiConsumer<Project, Editor> action) {
        return new AnAction(title) {
            @Override
            public void actionPerformed(AnActionEvent event) {
                if (!project.isDisposed() && !editor.isDisposed()) {
                    action.accept(project, editor);
                }
            }
        };
    }
}
