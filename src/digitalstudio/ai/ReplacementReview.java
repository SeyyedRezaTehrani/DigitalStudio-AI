package digitalstudio.ai;

import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.DiffRequestPanel;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.diff.util.DiffUserDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.CommandProcessor;
import com.intellij.openapi.command.UndoConfirmationPolicy;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;

import javax.swing.JComponent;
import java.awt.Dimension;

final class ReplacementReview extends DialogWrapper {
    private final DiffRequestPanel diff;
    private final SelectionTarget target;
    private final String replacement;
    private boolean applied;
    private final RequestDiagnostics diagnostics;
    boolean wasApplied() { return applied; }
    private final java.util.function.BooleanSupplier stillCurrent;

    ReplacementReview(SelectionTarget target, String replacement, java.util.function.BooleanSupplier stillCurrent, RequestDiagnostics diagnostics) {
        super(target.project);
        this.target = target;
        this.replacement = replacement;
        this.stillCurrent = stillCurrent;
        this.diagnostics = diagnostics;
        setTitle("Review AI Replacement: " + target.name());
        setOKButtonText("Apply replacement");
        diff = DiffManager.getInstance().createRequestPanel(target.project, getDisposable(), null);
        diff.getComponent().setPreferredSize(new Dimension(820, 420));
        DiffContentFactory factory = DiffContentFactory.getInstance();
        String original = target.document.getText();
        String proposed = target.replacementInDocument(original, replacement);
        SimpleDiffRequest request = new SimpleDiffRequest(target.name(),
                factory.create(target.project, original, target.fileType()),
                factory.create(target.project, proposed, target.fileType()),
                "Current document", "Proposed document");
        request.putUserData(DiffUserDataKeys.FORCE_READ_ONLY, true);
        diff.setRequest(request);
        init();
        diff.getComponent().addHierarchyListener(event -> {
            if ((event.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0
                    && diff.getComponent().isShowing()) diagnostics.event("diff.open.success=true");
        });
    }

    @Override
    protected JComponent createCenterPanel() {
        return diff.getComponent();
    }

    @Override
    protected void doOKAction() {
        diagnostics.event("apply.confirmed=true");
        try {
            CommandProcessor.getInstance().executeCommand(target.commandProject(),
                    () -> ApplicationManager.getApplication().runWriteAction(() -> {
                        if (stillCurrent.getAsBoolean() && target.canApply()) {
                            target.document.replaceString(target.start, target.end, replacement);
                            applied = true;
                        }
                    }), "Apply DigitalStudio AI Replacement", null, UndoConfirmationPolicy.DEFAULT,
                    target.document);
        } catch (RuntimeException exception) {
            diagnostics.event("apply.error.type="+exception.getClass().getName());
            Messages.showErrorDialog(target.project,
                    "DigitalStudio could not apply the replacement.", "DigitalStudio AI");
            return;
        }
        if (!applied) {
            diagnostics.event("apply.success=false reason=stale_or_read_only");
            Messages.showWarningDialog(target.project,
                    "The selected target changed or is read-only. Select the text again and request a new edit.",
                    "DigitalStudio AI");
            return;
        }
        diagnostics.event("apply.success=true");
        super.doOKAction();
    }
}
