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
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.event.EditorMouseAdapter;
import com.intellij.openapi.editor.event.EditorMouseEvent;
import com.intellij.openapi.editor.event.EditorMouseEventArea;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;

public final class EmbeddedEditorMenus implements ApplicationComponent {
    private static final String PLACE = "EditorPopup";
    private final Disposable listenerLifetime = Disposer.newDisposable();
    private final Map<DefaultActionGroup, DefaultActionGroup> installedMenus = new IdentityHashMap<>();

    @Override
    public void initComponent() {
        EditorFactory.getInstance().getEventMulticaster().addEditorMouseListener(new EditorMouseAdapter() {
            @Override
            public void mousePressed(EditorMouseEvent event) {
                MouseEvent mouse = event.getMouseEvent();
                if (event.getArea() == EditorMouseEventArea.EDITING_AREA
                        && (mouse.isPopupTrigger() || SwingUtilities.isRightMouseButton(mouse))) {
                    Editor editor = event.getEditor();
                    if (EditorContext.embedded(editor)) {
                        addToNativeMenu(editor);
                    }
                }
            }
        }, listenerLifetime);
        IdeEventQueue.getInstance().addDispatcher(this::dispatchPopup, listenerLifetime);
    }

    @Override
    public void disposeComponent() {
        Disposer.dispose(listenerLifetime);
        installedMenus.forEach(DefaultActionGroup::remove);
        installedMenus.clear();
    }

    @Override
    public String getComponentName() {
        return "DigitalStudioAI.EmbeddedEditorMenus";
    }

    private boolean addToNativeMenu(Editor editor) {
        ActionGroup group = configuredGroup(editor);
        if (!(group instanceof DefaultActionGroup)) {
            return false;
        }
        ActionManager actions = ActionManager.getInstance();
        AnAction sendScript = actions.getAction("DigitalStudioAI.SendScript");
        DefaultActionGroup nativeGroup = (DefaultActionGroup) group;
        if (installedMenus.containsKey(nativeGroup)) {
            return true;
        }
        for (AnAction child : nativeGroup.getChildren(null)) {
            if (child == sendScript) {
                return true;
            }
        }
        DefaultActionGroup aiMenu = new DefaultActionGroup("DigitalStudio AI", true) {
            @Override
            public void update(AnActionEvent event) {
                event.getPresentation().setEnabledAndVisible(EditorContext.embedded(EditorContext.fromAction(event)));
            }
        };
        aiMenu.add(actions.getAction("DigitalStudioAI.SendSelection"));
        aiMenu.add(sendScript);
        aiMenu.add(actions.getAction("DigitalStudioAI.SuggestImprovement"));
        nativeGroup.add(aiMenu);
        installedMenus.put(nativeGroup, aiMenu);
        return true;
    }

    private boolean dispatchPopup(AWTEvent event) {
        if (!(event instanceof MouseEvent)) {
            return false;
        }
        MouseEvent mouse = (MouseEvent) event;
        int id = mouse.getID();
        if ((id != MouseEvent.MOUSE_PRESSED && id != MouseEvent.MOUSE_RELEASED && id != MouseEvent.MOUSE_CLICKED)
                || (!mouse.isPopupTrigger() && !SwingUtilities.isRightMouseButton(mouse))) {
            return false;
        }

        // AWT can deliver the raw event to the window before routing it to the editor.
        Component component = mouse.getComponent();
        if (component instanceof Container) {
            Component child = SwingUtilities.getDeepestComponentAt((Container) component, mouse.getX(), mouse.getY());
            if (child != null) {
                component = child;
            }
        }
        Editor editor = EditorContext.at(component, null);
        if (!EditorContext.embedded(editor) || !component.isShowing()) {
            return false;
        }
        if (addToNativeMenu(editor)) {
            return false;
        }

        DataContext context = DataManager.getInstance().getDataContext(component);
        Project project = EditorContext.project(CommonDataKeys.PROJECT.getData(context), editor);
        if (project == null) {
            return false;
        }
        if (mouse.isPopupTrigger()) {
            showPopup(mouse, component, context, project, editor);
        }
        return true;
    }

    private static ActionGroup configuredGroup(Editor editor) {
        String groupId = editor instanceof EditorEx ? ((EditorEx) editor).getContextMenuGroupId() : null;
        AnAction action = groupId == null ? null : ActionManager.getInstance().getAction(groupId);
        return action instanceof ActionGroup ? (ActionGroup) action : null;
    }

    private static void showPopup(MouseEvent mouse, Component component, DataContext context,
                                  Project project, Editor editor) {
        ActionManager actions = ActionManager.getInstance();
        DefaultActionGroup popup = new DefaultActionGroup();
        ActionGroup group = configuredGroup(editor);
        if (group == null) {
            AnAction basic = actions.getAction("BasicEditorPopupMenu");
            group = basic instanceof ActionGroup ? (ActionGroup) basic : null;
        }
        if (group != null) {
            AnActionEvent menuEvent = AnActionEvent.createFromAnAction(group, mouse, PLACE, context);
            for (AnAction child : group.getChildren(menuEvent)) {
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
        Point point = SwingUtilities.convertPoint(mouse.getComponent(), mouse.getPoint(), component);
        actions.createActionPopupMenu(PLACE, popup).getComponent().show(component, point.x, point.y);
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
