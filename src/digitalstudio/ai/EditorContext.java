package digitalstudio.ai;

import com.intellij.ide.DataManager;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.PlatformDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.LightVirtualFile;
import com.intellij.ui.EditorTextField;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;

final class EditorContext {
    private EditorContext() {
    }

    static Editor fromAction(AnActionEvent event) {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        Editor provided = event.getData(CommonDataKeys.EDITOR);
        if (event.getInputEvent() instanceof KeyEvent) {
            return at(focus, provided);
        }
        Editor editor = at(event.getData(PlatformDataKeys.CONTEXT_COMPONENT), provided);
        if (editor == null) {
            editor = at(focus, provided);
        }
        return editor == null && usable(provided) ? provided : editor;
    }

    static Editor at(Component component, Editor provided) {
        if (component == null) {
            return null;
        }
        if (contains(provided, component)) {
            return provided;
        }
        Editor contextual = CommonDataKeys.EDITOR.getData(DataManager.getInstance().getDataContext(component));
        if (contains(contextual, component)) {
            return contextual;
        }
        for (Editor editor : EditorFactory.getInstance().getAllEditors()) {
            if (contains(editor, component)) {
                return editor;
            }
        }
        return null;
    }

    static Project project(Project context, Editor editor) {
        Project owner = editor == null ? null : editor.getProject();
        Project project = owner == null ? context : owner;
        return project != null && !project.isDisposed() ? project : null;
    }

    static boolean embedded(Editor editor) {
        if (!usable(editor)) {
            return false;
        }
        VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
        return isEditorFile(file)
                || SwingUtilities.getAncestorOfClass(EditorTextField.class, editor.getComponent()) != null;
    }

    static boolean isEditorFile(VirtualFile file) {
        return file == null || file instanceof LightVirtualFile || "BsOperationEditor".equals(file.getName());
    }

    private static boolean contains(Editor editor, Component component) {
        return usable(editor) && SwingUtilities.isDescendingFrom(component, editor.getContentComponent());
    }

    private static boolean usable(Editor editor) {
        return editor != null && !editor.isDisposed()
                && (!(editor instanceof EditorEx) || !((EditorEx) editor).isRendererMode());
    }
}
