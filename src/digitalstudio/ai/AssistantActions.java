package digitalstudio.ai;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;

final class AssistantActions {
    private AssistantActions() {
    }

    static void sendSelection(Project project, Editor editor) {
        if (project != null) {
            SelectionTarget target = SelectionTarget.capture(project, editor);
            String selection = editor == null || editor.isDisposed()
                    ? null : editor.getSelectionModel().getSelectedText();
            RequestContext context = target == null ? null : target.context;
            if (context == null && selection != null && !selection.isEmpty()) {
                context = RequestContext.capture(project, editor.getDocument(),
                        FileDocumentManager.getInstance().getFile(editor.getDocument()),
                        editor.getSelectionModel().getSelectionStart(), editor.getSelectionModel().getSelectionEnd(),
                        SelectionTarget.Scope.SELECTION, EditorContext.embedded(editor));
            }
            show(project, selection, target, context, false);
        }
    }

    static void sendScript(Project project, Editor editor) {
        if (project == null) {
            return;
        }
        SelectionTarget target = SelectionTarget.captureScript(project, editor);
        if (target == null) {
            Messages.showInfoMessage(project,
                    "Focus an embedded script with 1 to " + SelectionTarget.MAX_FRAGMENT_CHARACTERS
                            + " characters, or select the script text and send the selection.", "DigitalStudio AI");
            return;
        }
        show(project, target.text, target);
    }

    static void suggestImprovement(Project project, Editor editor) {
        if (project == null) {
            return;
        }
        SelectionTarget target = null;
        if (editor != null && !editor.isDisposed()) {
            if (editor.getSelectionModel().hasSelection(true)) {
                target = SelectionTarget.capture(project, editor);
            } else if (EditorContext.embedded(editor)) {
                target = SelectionTarget.captureScript(project, editor);
            } else {
                target = SelectionTarget.captureFile(project,
                        FileDocumentManager.getInstance().getFile(editor.getDocument()));
            }
        }
        if (target == null || editor.isViewer() || !target.canApply()) {
            Messages.showInfoMessage(project, "Focus a writable script or file, or select one range of text.",
                    "DigitalStudio AI");
            return;
        }
        show(project, target.text, target, target.context, true);
    }

    static void show(Project project, String text, SelectionTarget target) {
        show(project, text, target, target == null ? null : target.context, false);
    }

    static void show(Project project, String text, SelectionTarget target,
                             RequestContext context, boolean suggest) {
        ToolWindow window = ToolWindowManager.getInstance(project)
                .getToolWindow(AssistantToolWindow.ID);
        if (window != null) {
            window.activate(() -> {
                Content content = window.getContentManager().getSelectedContent();
                if (content != null && content.getComponent() instanceof AssistantPanel) {
                    AssistantPanel panel = (AssistantPanel) content.getComponent();
                    panel.setSelection(text, target, context);
                    if (suggest) {
                        panel.suggestImprovement();
                    }
                }
            });
        }
    }
}
