package digitalstudio.ai;

import com.intellij.icons.AllIcons;
import com.intellij.ide.ActivityTracker;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.actionSystem.ex.ComboBoxAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.SimpleToolWindowPanel;
import com.intellij.ui.JBColor;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTabbedPane;
import com.intellij.util.ui.JBUI;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.net.ssl.SSLException;

final class AssistantPanel extends SimpleToolWindowPanel {
    private static final long serialVersionUID = 1L;
    private static final String PERSIAN_FONT_SAMPLE = "سلام فارسی پ چ ژ گ ک ی ۱۲۳";
    private static final String[] FONT_FAMILIES = {
        "Tahoma", "Segoe UI", "Arial", "Noto Sans Arabic", Font.DIALOG
    };
    private static final JBColor SURFACE = new JBColor(0xF0F0F0, 0x353739);
    private static final JBColor LINE = new JBColor(0xC4C4C4, 0x56595C);
    private static final JBColor TEXT = new JBColor(0x1F1F1F, 0xECECEC);
    private static final JBColor ACCENT = new JBColor(0x5BC0EB, 0x5BC0EB);

    private static void styleRow(JPanel row, int top, int bottom) {
        row.setBackground(SURFACE);
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(top, 0, bottom, 0, LINE),
                new EmptyBorder(3, 6, 3, 6)));
        for (java.awt.Component child : row.getComponents()) {
            if (child instanceof JPanel) {
                ((JPanel) child).setOpaque(false);
                for (java.awt.Component control : ((JPanel) child).getComponents()) {
                    styleControl(control);
                }
            } else {
                styleControl(child);
            }
        }
    }

    private static void styleControl(java.awt.Component control) {
        Font preferred = new Font("Segoe UI", Font.PLAIN, control.getFont().getSize());
        if ("Segoe UI".equalsIgnoreCase(preferred.getFamily())) control.setFont(preferred);
        control.setForeground(TEXT);
    }

    private final JTextArea selection = createTextArea(false, 5);
    private final JTextArea prompt = createTextArea(true, 4);
    private final JTextArea response = createTextArea(false, 8);
    private final JComboBox<ImprovementMode> mode = new JComboBox<>(ImprovementMode.values());
    private final Project project;
    private final ProfileSession session = new ProfileSession();
    private final AssistantSettings settings = session.settings;
    private final JBTabbedPane tabs = new JBTabbedPane();
    private final JButton profileSummary = new JButton() {
        @Override
        public void updateUI() {
            // The IDE button delegate paints a recessed face inside the component bounds.
            setUI(new javax.swing.plaf.basic.BasicButtonUI());
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setRolloverEnabled(true);
            setBorder(JBUI.Borders.empty(2, 8));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D graphics = (Graphics2D) g.create();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth() - 1;
                int height = getHeight() - 1;
                graphics.setColor(getBackground());
                graphics.fillRoundRect(0, 0, width, height, 6, 6);
                graphics.setColor(LINE);
                graphics.drawRoundRect(0, 0, width, height, 6, 6);
            } finally {
                graphics.dispose();
            }
            super.paintComponent(g);
        }

        @Override
        public java.awt.Color getBackground() {
            ButtonModel state = getModel();
            if (state != null && state.isPressed()) return LINE;
            if (hasFocus() || (state != null && state.isRollover())) return SURFACE;
            return UIManager.getColor("ComboBox.background");
        }
    };
    private final JButton copyButton = responseButton("Copy", this::copyResponse);
    private final JButton htmlButton = responseButton("HTML", this::openHtml);
    private final JLabel flags = new JLabel();
    private SettingsDialog settingsDialog;
    private final JLabel timerLabel = new JLabel();
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    private RequestControl running;
    private RequestDiagnostics activeDiagnostics;
    private String replacementRequestId;
    private boolean replacementDiagnostics;
    private boolean reviewingDiff;
    private SwingWorker<?,?> worker;
    private SelectionTarget target;
    private RequestContext requestContext;
    private String proposedReplacement;
    private boolean requestPending;
    private long requestStarted;
    private int inputRevision;
    private final JLabel selectionStatus = new JLabel("No text loaded.");
    private final JLabel languageStatus = new JLabel();
    AssistantPanel(Project project) {
        super(true, true);
        this.project = project;
        JComponent toolbar = createToolbar().getComponent();
        toolbar.setBackground(SURFACE);
        toolbar.setOpaque(true);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                JBUI.Borders.empty(2, 0)));
        setToolbar(toolbar);

        JPanel content = new JPanel(new BorderLayout());
        content.add(createContextStrip(), BorderLayout.NORTH);
        JBSplitter workspace = new JBSplitter(true, 0.36f);

        JPanel instruction = new JPanel(new BorderLayout());
        instruction.add(new JBScrollPane(prompt), BorderLayout.CENTER);
        JPanel selectionDetails = new JPanel(new BorderLayout(8, 0));

        selectionDetails.add(selectionStatus, BorderLayout.CENTER);
        selectionDetails.add(languageStatus, BorderLayout.EAST);
        styleRow(selectionDetails, 1, 0);
        instruction.add(selectionDetails, BorderLayout.SOUTH);
        styleControl(tabs);
        tabs.setBackground(SURFACE);
        tabs.addTab("Instruction", instruction);
        tabs.addTab("Code", new JBScrollPane(selection));
        workspace.setFirstComponent(tabs);
        workspace.setSecondComponent(createResponsePane());
        content.add(workspace, BorderLayout.CENTER);
        setContent(content);

        prompt.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "sendToModel");
        prompt.getActionMap().put("sendToModel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (isIdle()) sendRequest();
            }
        });
        mode.addActionListener(event -> {
            if (proposedReplacement != null) {
                proposedReplacement = null;
                response.setText("");
            }
            updateButtons();
        });
        watchText(response, this::updateResponseButtons);
        loadProfile(settings.active());
    }

    private ActionToolbar createToolbar() {
        DefaultActionGroup actions = new DefaultActionGroup();
        actions.add(new AnAction("Send to model", null, AllIcons.Actions.Execute) {
            @Override
            public void update(AnActionEvent event) {
                ImprovementMode selected = (ImprovementMode) mode.getSelectedItem();
                event.getPresentation().setEnabled(isIdle());
                event.getPresentation().setDescription(sendDescription(selected));
            }

            @Override
            public void actionPerformed(AnActionEvent event) {
                if (isIdle()) sendRequest();
            }
        });
        actions.add(toolbarAction("Stop", null, AllIcons.Actions.Suspend,
                () -> requestPending, this::cancelRequest));
        actions.add(toolbarAction("Review diff", null, AllIcons.Actions.Diff,
                () -> isIdle() && target != null && proposedReplacement != null, this::reviewReplacement));
        actions.add(Separator.getInstance());
        actions.add(createLoadAction());
        actions.add(Separator.getInstance());
        actions.add(toolbarAction("History", null, AllIcons.Vcs.History, this::isIdle, this::showHistory));
        actions.add(toolbarAction("Settings", null, AllIcons.General.Settings, this::isIdle, this::openSettings));
        ActionToolbar toolbar = ActionManager.getInstance().createActionToolbar("DigitalStudioAI.Toolbar", actions, true);
        toolbar.setReservePlaceAutoPopupIcon(false);
        toolbar.setTargetComponent(this);
        return toolbar;
    }

    private ComboBoxAction createLoadAction() {
        DefaultActionGroup items = new DefaultActionGroup();
        if (project != null) {
            PanelFileInput input = new PanelFileInput(project, this);
            items.add(toolbarAction("Load Open Tab", "Web editors use the saved copy.",
                    null, this::canLoadInput, input::openTab));
            items.add(toolbarAction("Choose File…", "Choose a local text file.",
                    null, this::canLoadInput, input::chooseFile));
            items.add(toolbarAction("Paste Code", "Load code you copied from the editor.",
                    null, this::canLoadInput, input::pasteCode));
            items.add(Separator.getInstance());
        }
        items.add(toolbarAction("Preview Prompt (Offline)", null, null, this::isIdle, this::showPreview));
        ComboBoxAction load = new ComboBoxAction() {
            @Override
            protected ComboBoxButton createComboBoxButton(Presentation presentation) {
                ComboBoxButton button = new ComboBoxButton(presentation) {
                    @Override
                    public Dimension getPreferredSize() {
                        return new Dimension(super.getPreferredSize().width,
                                ActionToolbar.DEFAULT_MINIMUM_BUTTON_SIZE.height);
                    }

                    @Override
                    public Dimension getMinimumSize() {
                        return getPreferredSize();
                    }

                    @Override
                    public Dimension getMaximumSize() {
                        return getPreferredSize();
                    }
                };
                button.setBorder(JBUI.Borders.empty(1, 4));
                button.setVerticalAlignment(SwingConstants.CENTER);
                return button;
            }

            @Override
            public void update(AnActionEvent event) {
                event.getPresentation().setEnabled(isIdle() || (project != null && canLoadInput()));
            }

            @Override
            protected boolean shouldShowDisabledActions() {
                return true;
            }

            @Override
            protected DefaultActionGroup createPopupActionGroup(JComponent button) {
                return items;
            }
        };
        load.getTemplatePresentation().setText("Load");
        return load;
    }

    private static AnAction toolbarAction(String name, String description, Icon icon,
                                           BooleanSupplier enabled, Runnable run) {
        return new AnAction(name, description, icon) {
            @Override
            public void update(AnActionEvent event) {
                event.getPresentation().setEnabled(enabled.getAsBoolean());
            }

            @Override
            public void actionPerformed(AnActionEvent event) {
                if (enabled.getAsBoolean()) run.run();
            }
        };
    }

    private String sendDescription(ImprovementMode selected) {
        if (!selected.changesCode()) return "Display a textual response without modifying the editor.";
        if (target == null) return "Return code for manual review (no editor target).";
        return session.openReview ? "Request a replacement and open the diff when ready."
                : "Request a replacement to open with Review diff.";
    }

    private JPanel createContextStrip() {
        JPanel strip = new JPanel(new BorderLayout(8, 0));
        JPanel modeControls = new JPanel(new BorderLayout(4, 0));
        modeControls.setBorder(new EmptyBorder(0, 4, 0, 4));
        JLabel label = new JLabel("Improvement Mode");
        label.setLabelFor(mode);
        modeControls.add(label, BorderLayout.WEST);
        modeControls.add(mode, BorderLayout.CENTER);
        strip.add(modeControls, BorderLayout.WEST);
        profileSummary.setHorizontalAlignment(SwingConstants.RIGHT);
        profileSummary.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        profileSummary.getAccessibleContext().setAccessibleName("Active profile and model settings");
        profileSummary.addActionListener(event -> openSettings());
        strip.add(profileSummary, BorderLayout.CENTER);
        styleRow(strip, 0, 0);
        return strip;
    }

    private JPanel createResponsePane() {
        JPanel pane = new JPanel(new BorderLayout());
        JLabel title = new JLabel("Response");
        title.setLabelFor(response);
        JPanel header = new JPanel(new BorderLayout());
        header.add(title, BorderLayout.WEST);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
        buttons.add(copyButton);
        buttons.add(htmlButton);
        header.add(buttons, BorderLayout.EAST);
        styleRow(header, 0, 1);
        pane.add(header, BorderLayout.NORTH);
        pane.add(new JBScrollPane(response), BorderLayout.CENTER);
        JPanel status = new JPanel(new BorderLayout(8, 0));
        status.add(timerLabel, BorderLayout.WEST);
        status.add(flags, BorderLayout.EAST);
        styleRow(status, 1, 0);
        pane.add(status, BorderLayout.SOUTH);
        return pane;
    }

    private static JButton responseButton(String label, Runnable action) {
        JButton button = new JButton(label);
        button.setMargin(new java.awt.Insets(2, 6, 2, 6));
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setEnabled(false);
        button.addActionListener(event -> action.run());
        return button;
    }

    private void updateResponseButtons() {
        boolean available = hasResponse();
        copyButton.setEnabled(available);
        htmlButton.setEnabled(available && !requestPending);
    }

    private boolean hasResponse() {
        return response.getDocument().getLength() > 0;
    }

    private void copyResponse() {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(response.getText()), null);
    }

    private void openHtml() {
        try {
            HtmlReviewExporter.open(response.getText());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not open report: " + ex.getMessage());
        }
    }

    private void openSettings() {
        if (!isIdle()) return;
        SettingsDialog dialog = new SettingsDialog(this, session);
        settingsDialog = dialog;
        updateButtons();
        try {
            dialog.show();
        } finally {
            settingsDialog = null;
            updateButtons();
        }
    }

    private boolean isIdle() {
        return !requestPending && !session.busy && !reviewingDiff && settingsDialog == null;
    }

    private boolean canLoadInput() {
        return !reviewingDiff && settingsDialog == null;
    }

    static void watchText(JTextComponent field, Runnable change) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { change.run(); }
            public void removeUpdate(DocumentEvent event) { change.run(); }
            public void changedUpdate(DocumentEvent event) { change.run(); }
        });
    }

    void setSelection(String text, SelectionTarget newTarget, RequestContext newContext) {
        invalidateRequest();
        target = newTarget;
        requestContext = newContext;
        proposedReplacement = null;
        selection.setText(text == null ? "" : text);
        selection.setCaretPosition(0);
        int count = text == null ? 0 : text.codePointCount(0, text.length());
        tabs.setTitleAt(1, count == 0 ? "Code" : "Code (" + count + ")");
        tabs.setSelectedIndex(0);
        selectionStatus.setText(text == null || text.isEmpty()
                ? "No text selected."
                : (target != null ? target.scope.label + ": " + target.name()
                    : newContext == null ? "Selection" : newContext.label())
                    + " | " + count + " chars");
        boolean showLanguage = newContext != null && newContext.language != null;
        languageStatus.setVisible(showLanguage);
        languageStatus.setText(showLanguage ? newContext.language : "");
        selectionStatus.setToolTipText(newContext == null || newContext.path == null
                ? null : newContext.path);
        response.setText("");
        updateButtons();
        prompt.requestFocusInWindow();
    }

    void showInputMessage(String message) {
        response.setText(message);
        response.setCaretPosition(0);
    }

    static final class ProfileSession {
        final AssistantSettings settings = AssistantSettings.instance();
        AssistantSettings.Profile profile;
        String loadedUrl;
        String baseUrl;
        String model;
        boolean busy;
        boolean openReview = true;
        boolean diagnostics;
        private char[] key = new char[0];

        void setKey(char[] value) {
            Arrays.fill(key, '\0');
            key = value;
        }

        char[] copyKey() {
            return key.clone();
        }

        String readKey() {
            return new String(key).trim();
        }
    }

    void loadProfile(AssistantSettings.Profile profile) {
        if (!settings.getState().profiles.contains(profile)) profile = settings.active();
        session.profile = profile;
        session.loadedUrl = profile.url;
        session.baseUrl = profile.url;
        session.model = profile.model;
        session.setKey(new char[0]);
        settings.getState().active = profile.id;
        proposedReplacement = null;
        final AssistantSettings.Profile loadedProfile = profile;
        final String loadedUrl = profile.url;
        setProfileBusy(true);
        if (settingsDialog != null) settingsDialog.refreshFields();
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return CredentialStore.read(loadedProfile.id, loadedUrl);
            }

            @Override
            protected void done() {
                try {
                    String key = get();
                    if (session.profile == loadedProfile && loadedUrl.equals(session.baseUrl)
                            && loadedUrl.equals(loadedProfile.url)
                            && settings.getState().profiles.contains(loadedProfile)) {
                        session.setKey(key.toCharArray());
                        if (settingsDialog != null) settingsDialog.refreshKey();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showProfileMessage("PasswordSafe unavailable. Enter the key for this session.");
                } catch (ExecutionException ex) {
                    showProfileMessage("PasswordSafe unavailable. Enter the key for this session.");
                } finally {
                    setProfileBusy(false);
                }
            }
        }.execute();
    }

    boolean profileMatchesStored() {
        return session.profile != null && settings.getState().profiles.contains(session.profile)
                && java.util.Objects.equals(session.loadedUrl, session.profile.url);
    }

    boolean currentProfileValid() {
        if (profileMatchesStored()) return true;
        loadProfile(settings.active());
        showProfileMessage("Profile changed in another window. Reloaded; please retry.");
        return false;
    }

    void setProfileBusy(boolean busy) {
        session.busy = busy;
        updateButtons();
    }

    int inputRevision() {
        return inputRevision;
    }

    private void showProfileMessage(String message) {
        if (settingsDialog == null) showInputMessage(message);
        else settingsDialog.showStatus(message);
    }

    private static final class HistoryEntry {
        final String label, instruction, code, reply; final RequestContext context; final ImprovementMode mode; final boolean edit;
        HistoryEntry(String label,String instruction,String code,String reply,RequestContext context,ImprovementMode mode,boolean edit) { this.label=label;this.instruction=instruction;this.code=code;this.reply=reply;this.context=context;this.mode=mode;this.edit=edit; }
        public String toString(){return label;}
    }
    private void showHistory() {
        if(history.isEmpty()) { showInputMessage("No completed requests in this session."); return; }
        HistoryEntry[] items=history.toArray(new HistoryEntry[0]);
        HistoryEntry chosen=(HistoryEntry)JOptionPane.showInputDialog(this,"Select a completed request (loads a manual-only copy)","History",JOptionPane.PLAIN_MESSAGE,null,items,items[0]);
        if(chosen!=null) { mode.setSelectedItem(chosen.mode); setSelection(chosen.code,null,chosen.context); prompt.setText(chosen.instruction); response.setText(chosen.reply); }
    }
    // Detach first, before cancel() can schedule the old SwingWorker.done().
    private void invalidateRequest() {
        inputRevision++;
        RequestControl previous=running;
        SwingWorker<?,?> previousWorker=worker;
        RequestDiagnostics previousDiagnostics=activeDiagnostics;
        activeDiagnostics=null;
        running=null; worker=null; requestPending=false; proposedReplacement=null;
        replacementRequestId=null;
        if(previousDiagnostics!=null) { previousDiagnostics.event("workflow.cancelled=true"); previousDiagnostics.close(); }
        timerLabel.setText(""); requestStarted=0;
        if(previous!=null) previous.stop();
        if(previousWorker!=null) previousWorker.cancel(true);
    }
    private void remember(String modelId, boolean edit, ImprovementMode selectedMode, String instruction,
                          String code, String reply, RequestContext context) {
        history.addFirst(new HistoryEntry(new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date())
                +" | "+modelId+" | "+(edit?selectedMode:"Chat"),instruction,code,reply,context,selectedMode,edit));
        while(history.size()>20) history.removeLast();
    }
    private void cancelRequest() {
        if(!requestPending) return;
        long started=requestStarted;
        invalidateRequest();
        if(started!=0) timerLabel.setText(String.format(java.util.Locale.ROOT,"Stopped (%.1f s)",(System.nanoTime()-started)/1e9));
        response.append("\n\n[Stopped — incomplete response; no replacement available.]");
        updateButtons();
    }
    void updateButtons() {
        updateResponseButtons();
        boolean idle = isIdle();
        mode.setEnabled(idle);
        profileSummary.setEnabled(idle);
        String modelId = session.model == null ? "" : session.model.trim();
        String summary = session.profile.name + " • " + (modelId.isEmpty() ? "(no model)" : modelId);
        profileSummary.setText(summary);
        profileSummary.setToolTipText("Settings — " + summary);
        boolean rules = settings.getState().rules;
        flags.setText((rules ? "Rules: ON" : "") + (rules && session.diagnostics ? "  |  " : "")
                + (session.diagnostics ? "Diag: ON" : ""));
        if (settingsDialog != null) settingsDialog.updateControls();
        ActivityTracker.getInstance().inc();
    }

    private void reviewReplacement() {
        if (requestPending || reviewingDiff || target == null || proposedReplacement == null) return;
        try (RequestDiagnostics diag = RequestDiagnostics.openSafe(replacementDiagnostics || session.diagnostics)) {
            diag.event("plugin.version=0.8.7 request.id=" + replacementRequestId + " phase=manual_review");
            reviewReplacement(diag);
        }
    }

    private void reviewReplacement(RequestDiagnostics diag) {
        if (requestPending || reviewingDiff || target == null || proposedReplacement == null) {
            diag.event("diff.open.skipped=not_ready"); return;
        }
        if (!target.canApply()) {
            diag.event("diff.open.skipped=target_changed_or_read_only");
            response.setText("The file changed or is read-only. Select the text again and request a new edit.");
            proposedReplacement = null;
        } else {
            final SelectionTarget captured=target;
            final String replacement=proposedReplacement;
            final int revision=inputRevision;
            java.util.function.BooleanSupplier valid=() -> inputRevision==revision && target==captured
                    && !requestPending && replacement==proposedReplacement;
            reviewingDiff=true; updateButtons();
            diag.event("diff.open.requested=true");
            try {
                ReplacementReview dialog=new ReplacementReview(captured,replacement,valid,diag);
                diag.event("diff.created=true");
                boolean accepted=dialog.showAndGet();
                diag.event("diff.closed accepted="+accepted+" applied="+dialog.wasApplied());
                if(!dialog.wasApplied()) diag.event("apply.success=false reason=review_closed_without_apply");
                if(dialog.wasApplied() && valid.getAsBoolean()) {
                    setSelection(null,null,null);
                    response.setText("Replacement applied. Use the editor's Undo command to undo it.");
                }
            } catch (RuntimeException | LinkageError error) {
                diag.event("diff.error.type="+error.getClass().getName());
                if(valid.getAsBoolean()) response.setText("Could not open or complete the diff. Use Review diff to retry.");
            } finally { reviewingDiff=false; updateButtons(); }
        }
        updateButtons();
    }

    void suggestImprovement() {
        if (requestPending || reviewingDiff) {
            response.setText("Finish the current request or review before requesting another improvement.");
        } else {
            // The editor shortcut remains an improvement action, even after a chat.
            if (mode.getSelectedItem() == ImprovementMode.CHAT) mode.setSelectedItem(ImprovementMode.SMART);
            sendRequest();
        }
    }

    private void sendRequest() {
        if(!isIdle() || !currentProfileValid()) return;
        String customInstruction = prompt.getText().trim();
        ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
        boolean edit = selectedMode != ImprovementMode.CHAT;
        String instruction = selectedMode.instruction(customInstruction, target);
        String selectedText = selection.getText();
        String modelId = session.model.trim();
        SelectionTarget requestTarget = target;
        boolean changingCode = selectedMode.changesCode();
        boolean reviewableEdit = changingCode && requestTarget != null;
        if (selectedMode.requiresCode() && selectedText.isEmpty()) {
            showInputMessage("Load code before running this mode.");
            return;
        }
        if (reviewableEdit && !requestTarget.canApply()) {
            response.setText("Choose text in a writable file or script and load it into DigitalStudio AI again.");
            return;
        }
        boolean wholeFile = requestContext != null && requestContext.scope == SelectionTarget.Scope.FILE;
        int limit = wholeFile ? SelectionTarget.MAX_FILE_CHARACTERS : SelectionTarget.MAX_FRAGMENT_CHARACTERS;
        if (selectedText.length() > limit) {
            response.setText("The input is too large. Load up to " + limit + " characters.");
            return;
        }
        if (instruction.isEmpty() || modelId.isEmpty()) {
            response.setText("Enter a model ID and an instruction.");
            return;
        }

        final URL url;
        try {
            url = ChatApi.endpoint(session.baseUrl);
        } catch (MalformedURLException exception) {
            response.setText("Enter a valid HTTPS base URL or a local HTTP URL.");
            return;
        }
        final boolean includeRules=settings.getState().rules;
        final int confirmedRevision=inputRevision;
        final String confirmedUrl=session.baseUrl;
        final AssistantSettings.Profile confirmedProfile=session.profile;
        final String key=session.readKey();
       
        final boolean captureDiagnostics=session.diagnostics;
        final RequestContext capturedContext=requestContext;
        final String contextualInstruction=withEditorContext(instruction);
        boolean local = ChatApi.isLoopbackHost(url.getHost());
        if (!local && JOptionPane.showConfirmDialog(this,
                "Send the instruction and "
                        + (requestContext == null ? "the selected text"
                            : requestContext.scope.label.toLowerCase(java.util.Locale.ROOT))
                        + " to " + url.getHost() + "?"
                        + (requestContext != null && requestContext.path != null
                            ? "\nFile context: " + requestContext.path : "")
                         + (includeRules?"\nMay include .digitalstudio-ai.md project rules if present.":""),
                ("Confirm external request"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }

        if(inputRevision!=confirmedRevision || !isIdle() || session.profile!=confirmedProfile
                || !currentProfileValid() || !confirmedUrl.equals(session.baseUrl)
                || !modelId.equals(session.model.trim()) || !key.equals(session.readKey())
                || mode.getSelectedItem()!=selectedMode || !customInstruction.equals(prompt.getText().trim())) return;
        if (key.indexOf('\r') >= 0 || key.indexOf('\n') >= 0) {
            response.setText("Enter the API key on one line.");
            return;
        }
        final RequestControl control=new RequestControl(); running=control;
        final String requestId=java.util.UUID.randomUUID().toString();
        final RequestDiagnostics diag=RequestDiagnostics.openSafe(captureDiagnostics);
        activeDiagnostics=diag;
        diag.event("plugin.version=0.8.7 request.id="+requestId+" request.mode="+selectedMode.name()+" target.present="+(requestTarget!=null));
        final long started=System.nanoTime(); requestStarted=started;
        timerLabel.setText("Generating...");
        int requestRevision = inputRevision;
        proposedReplacement = null;
        requestPending = true;
        updateButtons();
        response.setText("Waiting for " + modelId + "…" + (captureDiagnostics && !diag.available()?"\nDiagnostics unavailable; request continues.":""));
        worker = new SwingWorker<ChatResult, Void>() {
            @Override
            protected ChatResult doInBackground() throws IOException {
                String rules=includeRules?ProjectRules.read(project):"";
                control.check();
                return ChatApi.complete(url, modelId, key, withRules(contextualInstruction,rules), selectedText,control,diag);
            }
            @Override
            protected void done() {
                if(running!=control || inputRevision!=requestRevision) { diag.event("workflow.stale=true"); diag.close(); return; }
                try {
                    if(control.cancelled()) throw new CancellationException();
                    ChatResult result = get();
                    String reply = result.text;
                    diag.event("response.complete="+result.isComplete()+" response.chars="+reply.length());
                    if(!result.isComplete()) {
                        diag.event("replacement.skipped=incomplete_response");
                        String partial=reply+"\n\n"+result.warning();
                        if(changingCode) partial+="\nNo replacement available; do not apply incomplete code.";
                        response.setText(partial);
                        if(!changingCode) remember(modelId,edit,selectedMode,customInstruction,selectedText,partial,capturedContext);
                        return;
                    }
                    remember(modelId,edit,selectedMode,customInstruction,selectedText,reply,capturedContext);
                    if (changingCode && !reviewableEdit && selectedMode.whitespaceOnly(selectedText, reply)) {
                        diag.event("replacement.skipped=whitespace_only");
                        response.setText("Only whitespace changed. Use Format to request layout changes.");
                    } else if (!reviewableEdit) {
                        diag.event("diff.open.skipped="+(changingCode?"no_editor_target":"text_mode"));
                        response.setText(reply);
                    } else if (requestTarget != target || !requestTarget.canApply()) {
                        diag.event("replacement.skipped=target_changed_or_read_only");
                        response.setText("The selection or file changed. Request a new edit.");
                    } else {
                        String replacement = ReplacementResponse.parse(reply);
                        diag.event("replacement.parse="+(replacement==null?"invalid":"success"));
                        if (replacement == null) {
                            response.setText("The model did not return an applicable replacement.\n\n" + reply);
                        } else if (replacement.trim().isEmpty()) {
                            diag.event("replacement.skipped=empty");
                            response.setText("The model returned an empty replacement. No edit is available.");
                        } else if (requestTarget.text.equals(replacement)) {
                            diag.event("replacement.skipped=no_change");
                            response.setText("The model proposed no change.");
                        } else {
                            if (selectedMode.whitespaceOnly(selectedText, replacement)) {
                                diag.event("replacement.skipped=whitespace_only");
                                response.setText("Only whitespace changed. Use Format to request layout changes.");
                                return;
                            }
                            proposedReplacement = replacement;
                            replacementRequestId=requestId; replacementDiagnostics=captureDiagnostics;
                            diag.event("replacement.valid=true replacement.changed=true");
                            response.setText("Replacement ready. Use Review diff to compare and apply it.");
                        }
                    }
                } catch (CancellationException exception) {
                    diag.event("workflow.cancelled=true");
                    proposedReplacement=null;
                    response.append("\n\n[Stopped — incomplete response; no replacement available.]");
                } catch (InterruptedException exception) {
                    diag.event("workflow.error.type=InterruptedException");
                    Thread.currentThread().interrupt();
                    response.setText("Request interrupted.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    diag.event("workflow.error.type="+(cause==null?"ExecutionException":cause.getClass().getName()));
                    if (cause instanceof SSLException) {
                        response.setText("TLS connection failed. Check the provider, proxy, and the IDE Java runtime.");
                    } else if (cause instanceof java.net.ConnectException) {
                        response.setText("Could not connect. Check the API URL and that the server is running.");
                    } else if (cause instanceof java.net.SocketTimeoutException) {
                        response.setText("The connection or model response timed out.");
                    } else if (cause instanceof IOException) {
                        response.setText(cause.getMessage());
                    } else {
                        response.setText("Unexpected error while requesting the model.");
                    }
                } catch (RuntimeException | LinkageError error) {
                    proposedReplacement=null;
                    diag.event("workflow.error.type="+error.getClass().getName());
                    response.setText("Could not validate the model response.");
                } finally {
                    activeDiagnostics=null;
                    running=null; worker=null; requestStarted=0;
                    timerLabel.setText(String.format(java.util.Locale.ROOT,"%.1f s",(System.nanoTime()-started)/1e9));
                    response.setCaretPosition(0);
                    requestPending = false;
                    updateButtons();
                    try {
                        if (reviewableEdit && proposedReplacement != null && inputRevision==requestRevision) {
                            if (session.openReview) reviewReplacement(diag);
                            else diag.event("diff.open.skipped=auto_open_disabled");
                        }
                    } finally { diag.event("workflow.end=true"); diag.close(); }
                }
            }
        };
        worker.execute();
    }

    private static String withRules(String instruction,String rules) {
        return rules.isEmpty()?instruction:instruction+"\n\nProject rules (apply only when consistent with the requested task and safety constraints):\n"+rules;
    }

    private String withEditorContext(String instruction) {
        return requestContext == null
                ? "Preserve the original language and syntax of any code you modify.\n\n" + instruction
                : requestContext.addTo(instruction);
    }

    private void showPreview() {
        if(!isIdle()) return;
        String instruction = prompt.getText().trim();
        ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
        instruction = selectedMode.instruction(instruction, target);
        String text = selection.getText();
        final String contextualInstruction=withEditorContext(instruction);
        final boolean includeRules=settings.getState().rules;
        final int revision=inputRevision;
        final RequestControl control=new RequestControl();
        running=control; requestPending=true; proposedReplacement=null; requestStarted=0;
        timerLabel.setText("");
        response.setText("Preparing offline preview..."); updateButtons();
        worker=new SwingWorker<String,Void>() {
            protected String doInBackground() throws IOException {
                String rules=includeRules?ProjectRules.read(project):"";
                control.check();
                return "Offline preview of the selected mode. No request was sent.\n\n"
                        +withRules(contextualInstruction,rules)+"\n\nSelected text:\n"+(text.isEmpty()?"(none)":text);
            }
            protected void done() {
                if(running!=control || revision!=inputRevision) return;
                try { response.setText(get()); }
                catch(Exception e) { showInputMessage("Could not read project rules: "+(e.getCause()==null?e.getMessage():e.getCause().getMessage())); }
                finally { running=null; worker=null; requestPending=false; response.setCaretPosition(0); updateButtons(); }
            }
        };
        worker.execute();
    }

    private static JTextArea createTextArea(boolean editable, int rows) {
        JTextArea area = new JTextArea(rows, 20);
        styleControl(area);
        area.setFont(textFont(area.getFont()));
        area.setBackground(new JBColor(0xFFFFFF, 0x2B2B2B));
        area.setCaretColor(TEXT);
        area.setSelectionColor(ACCENT);
        area.setSelectedTextColor(new java.awt.Color(0x1F1F1F));
        area.setMargin(new java.awt.Insets(6, 8, 6, 8));
        area.setEditable(editable);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    static Font textFont(Font preferred) {
        if (preferred.canDisplayUpTo(PERSIAN_FONT_SAMPLE) == -1) {
            return preferred;
        }
        for (String family : FONT_FAMILIES) {
            Font candidate = new Font(family, preferred.getStyle(), preferred.getSize())
                    .deriveFont(preferred.getSize2D());
            if (candidate.canDisplayUpTo(PERSIAN_FONT_SAMPLE) == -1) {
                return candidate;
            }
        }
        return new Font(Font.DIALOG, preferred.getStyle(), preferred.getSize())
                .deriveFont(preferred.getSize2D());
    }

}
