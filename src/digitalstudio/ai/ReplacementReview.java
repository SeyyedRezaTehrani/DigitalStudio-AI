package digitalstudio.ai;

import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.DiffRequestPanel;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.diff.util.DiffUserDataKeys;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;

import javax.swing.JComponent;
import java.awt.Dimension;

final class ReplacementReview extends DialogWrapper {
    private final DiffRequestPanel diff;
    private final SelectionTarget target;
    private final String replacement;
    private boolean applied;

    ReplacementReview(SelectionTarget target, String replacement) {
        super(target.project);
        this.target = target;
        this.replacement = replacement;
        setTitle("Review AI Replacement: " + target.file.getName());
        setOKButtonText("Apply replacement");
        diff = DiffManager.getInstance().createRequestPanel(target.project, getDisposable(), null);
        diff.getComponent().setPreferredSize(new Dimension(820, 420));
        DiffContentFactory factory = DiffContentFactory.getInstance();
        String originalFile = target.document.getText();
        String proposedFile = target.replacementInFile(originalFile, replacement);
        SimpleDiffRequest request = new SimpleDiffRequest(target.file.getName(),
                factory.create(target.project, originalFile, target.file.getFileType()),
                factory.create(target.project, proposedFile, target.file.getFileType()),
                "Current file", "Proposed file");
        request.putUserData(DiffUserDataKeys.FORCE_READ_ONLY, true);
        diff.setRequest(request);
        init();
    }

    @Override
    protected JComponent createCenterPanel() {
        return diff.getComponent();
    }

    @Override
    protected void doOKAction() {
        try {
            WriteCommandAction.runWriteCommandAction(target.project, () -> {
                if (target.canApply()) {
                    target.document.replaceString(target.start, target.end, replacement);
                    applied = true;
                }
            });
        } catch (RuntimeException exception) {
            Messages.showErrorDialog(target.project,
                    "DigitalStudio could not apply the replacement.", "DigitalStudio AI");
            return;
        }
        if (!applied) {
            Messages.showWarningDialog(target.project,
                    "The document changed or is read-only. Select the text again and request a new edit.",
                    "DigitalStudio AI");
            return;
        }
        super.doOKAction();
    }
}
