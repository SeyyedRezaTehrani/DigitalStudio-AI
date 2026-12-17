package digitalstudio.ai;

import com.intellij.ide.DataManager;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.components.ApplicationComponent;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.event.ChangeListener;
import java.awt.Component;
import java.util.function.BiConsumer;

public final class EmbeddedEditorMenus implements ApplicationComponent {
    private static final String MENU = "DigitalStudio AI";
    private final ChangeListener listener = event -> addEditorMenu((MenuSelectionManager) event.getSource());

    @Override
    public void initComponent() {
        MenuSelectionManager.defaultManager().addChangeListener(listener);
    }

    @Override
    public void disposeComponent() {
        MenuSelectionManager.defaultManager().removeChangeListener(listener);
    }

    @Override
    public String getComponentName() {
        return "DigitalStudioAI.EmbeddedEditorMenus";
    }

    private void addEditorMenu(MenuSelectionManager manager) {
        MenuElement[] path = manager.getSelectedPath();
        if (path.length != 1 || !(path[0] instanceof JPopupMenu)) {
            return;
        }
        JPopupMenu popup = (JPopupMenu) path[0];
        if (!EditorContext.embedded(EditorContext.at(popup.getInvoker(), null))) {
            return;
        }

        for (Component component : popup.getComponents()) {
            if (component instanceof JMenuItem) {
                String text = ((JMenuItem) component).getText();
                if (MENU.equals(text) || "Send Whole Script to DigitalStudio AI".equals(text)) {
                    return;
                }
            }
        }

        JMenu menu = new JMenu(MENU);
        addItem(popup, menu, "Send Selection", AssistantActions::sendSelection);
        addItem(popup, menu, "Send Whole Script", AssistantActions::sendScript);
        addItem(popup, menu, "Suggest Improvement", AssistantActions::suggestImprovement);
        popup.add(menu);
    }

    private static void addItem(JPopupMenu popup, JMenu menu, String text, BiConsumer<Project, Editor> action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(event -> {
            Component invoker = popup.getInvoker();
            Editor editor = EditorContext.at(invoker, null);
            if (EditorContext.embedded(editor)) {
                Project context = CommonDataKeys.PROJECT.getData(DataManager.getInstance().getDataContext(invoker));
                action.accept(EditorContext.project(context, editor), editor);
            }
        });
        menu.add(item);
    }
}
