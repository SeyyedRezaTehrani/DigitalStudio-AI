package digitalstudio.ai;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.ui.Messages;

public final class SelectionProbeAction extends AnAction {
    @Override
    public void actionPerformed(AnActionEvent event) {
        Editor editor = event.getData(CommonDataKeys.EDITOR);
        String selection = editor == null ? null : editor.getSelectionModel().getSelectedText();
        String message = selection == null || selection.isEmpty()
                ? "Select text in the editor and try again."
                : "Selected text length: " + selection.codePointCount(0, selection.length());
        Messages.showInfoMessage(event.getProject(), message, "DigitalStudio AI Probe");
    }
}
