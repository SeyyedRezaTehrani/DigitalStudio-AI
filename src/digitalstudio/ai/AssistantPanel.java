package digitalstudio.ai;

import com.intellij.openapi.project.Project;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.net.ssl.SSLException;

final class AssistantPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final String PERSIAN_FONT_SAMPLE = "سلام فارسی پ چ ژ گ ک ی ۱۲۳";
    private static final String[] FONT_FAMILIES = {
        "Tahoma", "Segoe UI", "Arial", "Noto Sans Arabic", Font.DIALOG
    };
    private final JTextArea selection = createTextArea(false, 5);
    private final JTextArea prompt = createTextArea(true, 4);
    private final JTextArea response = createTextArea(false, 8);
    private final JTextField baseUrl = new JTextField("http://127.0.0.1:11434/v1");
    private final JTextField model = new JTextField();
    private final JPasswordField apiKey = new JPasswordField();
    private final JButton send = new JButton("Send to model");
    private final JButton preview = new JButton("Preview (offline)");
    private final JButton review = new JButton("Review diff");
    private final JComboBox<ImprovementMode> mode = new JComboBox<>(ImprovementMode.values());
    private final Project project;
    private final AssistantSettings settings = AssistantSettings.instance();
    private AssistantSettings.Profile profile;
    private String loadedProfileUrl;
    private final JComboBox<String> profiles = new JComboBox<>();
    private final JCheckBox diagnostics = new JCheckBox("Request diagnostics (no code or keys)");
    private final JCheckBox useRules = new JCheckBox("Use Project Rules");
    private final JButton stop = new JButton("Stop");
    private final JButton historyButton = new JButton("History");
    private final JButton html = new JButton("Open in Browser (HTML)");
    private final JButton saveProfile = new JButton("Save profile");
    private final JButton addProfile = new JButton("+ Profile");
    private final JButton deleteProfile = new JButton("- Profile");
    private final JButton test = new JButton("Test Connection / Load Models");
    private final JLabel timerLabel = new JLabel();
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    private RequestControl running;
    private RequestDiagnostics activeDiagnostics;
    private String replacementRequestId;
    private boolean replacementDiagnostics;
    private boolean reviewingDiff;
    private SwingWorker<?,?> worker;
    private final java.util.List<AssistantSettings.Profile> visibleProfiles = new java.util.ArrayList<>();
    private boolean loadingProfile;
    private boolean profileBusy;
    private SelectionTarget target;
    private RequestContext requestContext;
    private String proposedReplacement;
    private boolean requestPending;
    private long requestStarted;
    private int inputRevision;
    private final JLabel selectionStatus = new JLabel("No text loaded.");
    private final JLabel languageStatus = new JLabel();
    private final JCheckBox openReview = new JCheckBox("Open diff when ready", true);

    AssistantPanel(Project project) {
        super(new BorderLayout(0, 8));
        this.project = project;
        setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        JPanel selectionSection = textSection("File or selection to send", selection);
        JPanel selectionDetails = new JPanel();
        selectionDetails.setLayout(new BoxLayout(selectionDetails, BoxLayout.Y_AXIS));
        selectionDetails.add(selectionStatus);
        selectionDetails.add(languageStatus);
        languageStatus.setVisible(false);
        selectionSection.add(selectionDetails, BorderLayout.SOUTH);
        JPanel apiSettings = new JPanel(new GridLayout(0, 1, 0, 3));
        addField(apiSettings, "Active profile", profiles);
        addField(apiSettings, "API base URL", baseUrl);
        addField(apiSettings, "Model ID", model);
        addField(apiSettings, "API key (optional for local providers)", apiKey);
        fields.add(apiSettings);
        JPanel profileControls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING,4,0));
        profileControls.add(addProfile); profileControls.add(deleteProfile); profileControls.add(saveProfile); profileControls.add(test);
        fields.add(profileControls);
        fields.add(useRules);
        fields.add(diagnostics);
        JButton logs = new JButton("Open diagnostics folder");
        logs.addActionListener(e -> {
            try {
                java.nio.file.Files.createDirectories(RequestDiagnostics.folder());
                java.awt.Desktop.getDesktop().open(RequestDiagnostics.folder().toFile());
            } catch (Exception ex) { showInputMessage("Diagnostics folder: " + RequestDiagnostics.folder()); }
        });
        fields.add(logs);
        useRules.setSelected(settings.getState().rules);
        useRules.addActionListener(e -> settings.getState().rules=useRules.isSelected());
        profiles.addActionListener(e -> { if(!loadingProfile && profiles.getSelectedIndex()>=0) loadProfile(visibleProfiles.get(profiles.getSelectedIndex())); });
        addProfile.addActionListener(e -> createProfile());
        deleteProfile.addActionListener(e -> deleteProfile());
        baseUrl.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { clearKey(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { clearKey(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { clearKey(); }
            private void clearKey() { apiKey.setText(""); }
        });
        saveProfile.addActionListener(e -> saveProfile());
        test.addActionListener(e -> testConnection());
        refreshProfiles(settings.active());
        fields.add(Box.createVerticalStrut(8));
        fields.add(selectionSection);
        if (project != null) {
            PanelFileInput input = new PanelFileInput(project, this);
            JPanel inputControls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
            addInputButton(inputControls, "Load open tab", "Load the open file. Web editors use the saved copy.", input::openTab);
            addInputButton(inputControls, "Choose file…", "Choose a local text file.", input::chooseFile);
            addInputButton(inputControls, "Paste code", "Load code you copied from the editor.", input::pasteCode);
            fields.add(inputControls);
        }
        fields.add(Box.createVerticalStrut(8));
        fields.add(textSection("Instruction", prompt));
        fields.add(Box.createVerticalStrut(8));
        send.addActionListener(event -> sendRequest());
        review.addActionListener(event -> reviewReplacement());
        updateButtons();
        preview.addActionListener(event -> showPreview());
        JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        controls.add(preview);
        controls.add(send); controls.add(stop); controls.add(historyButton);
        stop.addActionListener(e -> cancelRequest());
        historyButton.addActionListener(e -> showHistory());
        JPanel editControls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        editControls.add(review);
        JPanel modeControls = new JPanel(new BorderLayout(6, 0));
        JLabel modeLabel = new JLabel("Improvement Mode");
        modeLabel.setLabelFor(mode);
        modeControls.add(modeLabel, BorderLayout.WEST);
        modeControls.add(mode, BorderLayout.CENTER);
        mode.addActionListener(event -> {
            if (proposedReplacement != null) {
                proposedReplacement = null;
                response.setText("");
            }
            updateButtons();
        });
        fields.add(modeControls);
        fields.add(controls);
        fields.add(editControls);
        fields.add(openReview);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(fields, BorderLayout.NORTH);
        JPanel responseSection=textSection("Response", response);
        JPanel responseControls=new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING,4,0));
        JButton copy=new JButton("Copy response");
        copy.addActionListener(e -> { java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(response.getText()),null); });
        html.addActionListener(e -> { try { HtmlReviewExporter.open(response.getText()); } catch(Exception ex) { JOptionPane.showMessageDialog(this,"Could not open report: "+ex.getMessage()); } });
        responseControls.add(copy); responseControls.add(html); responseControls.add(timerLabel);
        responseSection.add(responseControls,BorderLayout.SOUTH);
        content.add(responseSection, BorderLayout.CENTER);
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
    }

    void setSelection(String text, SelectionTarget newTarget, RequestContext newContext) {
        invalidateRequest();
        target = newTarget;
        requestContext = newContext;
        proposedReplacement = null;
        selection.setText(text == null ? "" : text);
        selection.setCaretPosition(0);
        updateButtons();
        selectionStatus.setText(text == null || text.isEmpty()
                ? "No text selected."
                : (target != null ? target.scope.label + ": " + target.name()
                    : newContext == null ? "Selection" : newContext.label())
                    + " | Characters: " + text.codePointCount(0, text.length()));
        boolean showLanguage = newContext != null && newContext.language != null;
        languageStatus.setVisible(showLanguage);
        languageStatus.setText(showLanguage ? "Language: " + newContext.language : "");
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

    private static void addInputButton(JPanel controls, String label, String tooltip, Runnable action) {
        JButton button = new JButton(label);
        button.setToolTipText(tooltip);
        button.addActionListener(event -> action.run());
        controls.add(button);
    }

    private static void addField(JPanel fields, String name, JComponent input) {
        JLabel label = new JLabel(name);
        label.setLabelFor(input);
        fields.add(label);
        fields.add(input);
    }

    private void refreshProfiles(AssistantSettings.Profile selected) {
        loadingProfile=true;
        profiles.removeAllItems();
        visibleProfiles.clear();
        visibleProfiles.addAll(settings.getState().profiles);
        for(AssistantSettings.Profile p:visibleProfiles) profiles.addItem(p.name);
        profiles.setSelectedIndex(visibleProfiles.indexOf(selected));
        loadingProfile=false; loadProfile(selected);
    }
    private void loadProfile(AssistantSettings.Profile p) {
        if (!settings.getState().profiles.contains(p)) { refreshProfiles(settings.active()); return; }
        profile=p; loadedProfileUrl=p.url; settings.getState().active=p.id;
        proposedReplacement=null;
        baseUrl.setText(p.url); model.setText(p.model); apiKey.setText("");
        final String loadedUrl=p.url;
        profileBusy=true; updateButtons();
        new SwingWorker<String,Void>() {
            protected String doInBackground() { return CredentialStore.read(p.id,loadedUrl); }
            protected void done() {
                try { if(profile==p && loadedUrl.equals(baseUrl.getText())) apiKey.setText(get()); }
                catch(Exception e) { showInputMessage("PasswordSafe unavailable. Enter the key for this session."); }
                finally { profileBusy=false; updateButtons(); }
            }
        }.execute();
    }
    private void createProfile() {
        if(requestPending || profileBusy) return;
        String name=JOptionPane.showInputDialog(this,"Profile name:");
        if(name==null||name.trim().isEmpty()||requestPending||profileBusy) return;
        AssistantSettings.Profile p=new AssistantSettings.Profile(); p.name=name.trim();
        settings.getState().profiles.add(p); refreshProfiles(p);
    }
    private boolean currentProfileValid() {
        if(profile!=null && settings.getState().profiles.contains(profile)
                && java.util.Objects.equals(loadedProfileUrl,profile.url)) return true;
        refreshProfiles(settings.active());
        showInputMessage("Profile changed in another window. Reloaded; please retry.");
        return false;
    }
    private void saveProfile() {
        if(requestPending || profileBusy || !currentProfileValid()) return;
        final String url=baseUrl.getText().trim(), modelId=model.getText().trim(), key=readKey();
        try { ChatApi.endpoint(url); } catch(Exception e) { showInputMessage("Invalid API URL."); return; }
        if(key.contains("\n")||key.contains("\r")) { showInputMessage("Invalid API key."); return; }
        final AssistantSettings.Profile p=profile;
        if(!settings.getState().profiles.contains(p)) { refreshProfiles(settings.active()); return; }
        final String oldUrl=p.url;
        if(!settings.beginProfileMutation()) { showInputMessage("Another window is updating a profile. Retry when it finishes."); return; }
        profileBusy=true; updateButtons();
        new SwingWorker<Boolean,Void>() {
            protected Boolean doInBackground() {
                CredentialStore.write(p.id,url,key);
                if(!oldUrl.equals(url)) {
                    try { CredentialStore.write(p.id,oldUrl,""); }
                    catch(RuntimeException e) { return false; }
                }
                return true;
            }
            protected void done() {
                try { boolean cleaned=get(); p.url=url; loadedProfileUrl=url; p.model=modelId;
                    showInputMessage(cleaned?"Profile saved using PasswordSafe policy.":"Profile saved, but old credential cleanup failed. Remove the old entry in the IDE password store."); }
                catch(Exception e) { showInputMessage("PasswordSafe could not save the key. Profile not saved."); }
                finally { settings.endProfileMutation(); profileBusy=false; updateButtons(); }
            }
        }.execute();
    }
    private void deleteProfile() {
        if(requestPending || profileBusy || !currentProfileValid() || settings.getState().profiles.size()<=1) return;
        final AssistantSettings.Profile p=profile;
        if(!settings.getState().profiles.contains(p)) { refreshProfiles(settings.active()); return; }
        if(JOptionPane.showConfirmDialog(this,"Delete profile "+p.name+" and its stored API key?",
                "Delete profile",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION) return;
        if(requestPending || profileBusy || profile!=p || !currentProfileValid()
                || settings.getState().profiles.size()<=1) return;
        if(!settings.beginProfileMutation()) { showInputMessage("Another window is updating a profile. Retry when it finishes."); return; }
        final String oldUrl=p.url;
        profileBusy=true; updateButtons();
        new SwingWorker<Void,Void>() {
            protected Void doInBackground() { CredentialStore.write(p.id,oldUrl,""); return null; }
            protected void done() {
                try { get(); }
                catch(Exception e) {
                    showInputMessage("Could not remove stored credential. Profile retained.");
                    profileBusy=false; updateButtons(); return;
                } finally { settings.endProfileMutation(); }
                settings.getState().profiles.remove(p);
                apiKey.setText("");
                profileBusy=false;
                refreshProfiles(settings.active());
                showInputMessage("Profile deleted."); // loadProfile owns profileBusy now.

            }
        }.execute();
    }
    private String readKey() {
        char[] chars=apiKey.getPassword(); try { return new String(chars).trim(); } finally { Arrays.fill(chars,'\0'); }
    }
    private void testConnection() {
        if(requestPending || profileBusy || !currentProfileValid()) return;
        final URL endpoint;
        try { endpoint=ChatApi.endpoint(baseUrl.getText()); } catch(Exception e) { showInputMessage("Invalid API URL."); return; }
        final String confirmedUrl=baseUrl.getText();
        final AssistantSettings.Profile confirmedProfile=profile;
        final String key=readKey();
        if(key.contains("\n")||key.contains("\r")) { showInputMessage("Invalid API key."); return; }
        if(!ChatApi.isLoopbackHost(endpoint.getHost()) && JOptionPane.showConfirmDialog(this,"Send API credentials to "+endpoint.getHost()+" for /models?","Confirm",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION) return;
        if(profileBusy || requestPending || profile!=confirmedProfile || !currentProfileValid() || !confirmedUrl.equals(baseUrl.getText())) return;
        final int testRevision=inputRevision;
        profileBusy=true; updateButtons();
        new SwingWorker<String,Void>() {
            protected String doInBackground() throws IOException { return ChatApi.models(endpoint,key); }
            protected void done() {
                try { String list=get(); if(testRevision!=inputRevision) return; showInputMessage("Connection successful.\nAvailable models:\n"+list);
                    if(!list.trim().isEmpty()) { String[] models=list.trim().split("\n"); Object chosen=JOptionPane.showInputDialog(AssistantPanel.this,"Choose model","Available models",JOptionPane.PLAIN_MESSAGE,null,models,models[0]); if(chosen!=null && testRevision==inputRevision) model.setText(chosen.toString()); }
                } catch(Exception e) { if(testRevision==inputRevision) showInputMessage("Connection test failed: "+(e.getCause()==null?e.getMessage():e.getCause().getMessage())); }
                finally { profileBusy=false; updateButtons(); }
            }
        }.execute();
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
    private void updateButtons() {
        boolean idle=!requestPending && !profileBusy && !reviewingDiff;
        profiles.setEnabled(idle); saveProfile.setEnabled(idle); addProfile.setEnabled(idle); deleteProfile.setEnabled(idle && settings.getState().profiles.size()>1); test.setEnabled(idle);
        baseUrl.setEnabled(idle); model.setEnabled(idle); apiKey.setEnabled(idle); useRules.setEnabled(idle);
        stop.setEnabled(requestPending); historyButton.setEnabled(idle); html.setEnabled(!requestPending);
        mode.setEnabled(idle); diagnostics.setEnabled(idle);
        ImprovementMode selectedMode=(ImprovementMode) mode.getSelectedItem();
        openReview.setEnabled(idle && target != null && selectedMode.changesCode());
        send.setToolTipText(selectedMode.changesCode() ? (target == null ? "Return code for manual review (no editor target)." : "Request a replacement and open the diff when ready.") : "Display a textual response without modifying the editor.");
        send.setEnabled(idle);
        preview.setEnabled(idle);
        review.setEnabled(idle && target != null && proposedReplacement != null);
    }

    private void reviewReplacement() {
        if (requestPending || reviewingDiff || target == null || proposedReplacement == null) return;
        try (RequestDiagnostics diag = RequestDiagnostics.openSafe(replacementDiagnostics || diagnostics.isSelected())) {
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
        if(requestPending || reviewingDiff || profileBusy || !currentProfileValid()) return;
        String customInstruction = prompt.getText().trim();
        ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
        boolean edit = selectedMode != ImprovementMode.CHAT;
        String instruction = selectedMode.instruction(customInstruction, target);
        String selectedText = selection.getText();
        String modelId = model.getText().trim();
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
            url = ChatApi.endpoint(baseUrl.getText());
        } catch (MalformedURLException exception) {
            response.setText("Enter a valid HTTPS base URL or a local HTTP URL.");
            return;
        }
        final boolean includeRules=useRules.isSelected();
        final int confirmedRevision=inputRevision;
        final String confirmedUrl=baseUrl.getText();
        final AssistantSettings.Profile confirmedProfile=profile;
        final String key=readKey();
       
        final boolean captureDiagnostics=diagnostics.isSelected();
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

        if(inputRevision!=confirmedRevision || requestPending || profileBusy || profile!=confirmedProfile
                || !currentProfileValid() || !confirmedUrl.equals(baseUrl.getText())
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
                            if (openReview.isSelected()) reviewReplacement(diag);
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
        if(requestPending || profileBusy || reviewingDiff) return;
        String instruction = prompt.getText().trim();
        ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
        instruction = selectedMode.instruction(instruction, target);
        String text = selection.getText();
        final String contextualInstruction=withEditorContext(instruction);
        final boolean includeRules=useRules.isSelected();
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

    private static JPanel textSection(String title, JTextArea area) {
        JPanel section = new JPanel(new BorderLayout(0, 4));
        JLabel label = new JLabel(title);
        label.setLabelFor(area);
        section.add(label, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setMinimumSize(new Dimension(100, 50));
        section.add(scroll, BorderLayout.CENTER);
        return section;
    }

    private static JTextArea createTextArea(boolean editable, int rows) {
        JTextArea area = new JTextArea(rows, 20);
        area.setFont(textFont(area.getFont()));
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
