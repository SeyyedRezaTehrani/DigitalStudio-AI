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
    private final JButton requestEdit = new JButton("Suggest improvement");
    private final JButton review = new JButton("Review diff");
    private final JComboBox<ImprovementMode> mode = new JComboBox<>(ImprovementMode.values());
    private final Project project;
    private final AssistantSettings settings = AssistantSettings.instance();
    private AssistantSettings.Profile profile;
    private String loadedProfileUrl;
    private final JComboBox<String> profiles = new JComboBox<>();
    private final JCheckBox diagnostics = new JCheckBox("SSE diagnostics (no code or keys)");
    private final JCheckBox streaming = new JCheckBox("Streaming", true);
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
    private StreamingRequest running;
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
        fields.add(streaming); fields.add(useRules);
        fields.add(diagnostics);
        JButton logs = new JButton("Open diagnostics folder");
        logs.addActionListener(e -> {
            try {
                java.nio.file.Files.createDirectories(SseDiagnostics.folder());
                java.awt.Desktop.getDesktop().open(SseDiagnostics.folder().toFile());
            } catch (Exception ex) { showInputMessage("Diagnostics folder: " + SseDiagnostics.folder()); }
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
        send.addActionListener(event -> sendRequest(false));
        requestEdit.addActionListener(event -> sendRequest(true));
        review.addActionListener(event -> reviewReplacement());
        updateButtons();
        preview.addActionListener(event -> showPreview());
        JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        controls.add(preview);
        controls.add(send); controls.add(stop); controls.add(historyButton);
        stop.addActionListener(e -> cancelRequest());
        historyButton.addActionListener(e -> showHistory());
        JPanel editControls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        editControls.add(requestEdit);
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
            boolean reviewing = mode.getSelectedItem() == ImprovementMode.REVIEW;
            requestEdit.setText(reviewing ? "Run code review" : "Suggest improvement");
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
        requestEdit.setToolTipText(target == null ? "Show a suggested replacement in Response."
                : "Review a diff and apply the replacement to the editor.");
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
        baseUrl.setText(p.url); model.setText(p.model); streaming.setSelected(p.streaming); apiKey.setText("");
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
        final AssistantSettings.Profile p=profile; final boolean stream=streaming.isSelected();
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
                try { boolean cleaned=get(); p.url=url; loadedProfileUrl=url; p.model=modelId; p.streaming=stream;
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
        StreamingRequest previous=running;
        SwingWorker<?,?> previousWorker=worker;
        running=null; worker=null; requestPending=false; proposedReplacement=null;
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
        boolean idle=!requestPending && !profileBusy;
        profiles.setEnabled(idle); saveProfile.setEnabled(idle); addProfile.setEnabled(idle); deleteProfile.setEnabled(idle && settings.getState().profiles.size()>1); test.setEnabled(idle);
        baseUrl.setEnabled(idle); model.setEnabled(idle); apiKey.setEnabled(idle); streaming.setEnabled(idle); useRules.setEnabled(idle);
        stop.setEnabled(requestPending); historyButton.setEnabled(idle); html.setEnabled(!requestPending);
        mode.setEnabled(idle); diagnostics.setEnabled(idle);
        openReview.setEnabled(idle && target != null && mode.getSelectedItem() != ImprovementMode.REVIEW);
        send.setEnabled(idle);
        preview.setEnabled(idle);
        requestEdit.setEnabled(idle && !selection.getText().isEmpty());
        review.setEnabled(idle && target != null && proposedReplacement != null);
    }

    private void reviewReplacement() {
        if (requestPending || target == null || proposedReplacement == null) {
            return;
        }
        if (!target.canApply()) {
            response.setText("The file changed or is read-only. Select the text again and request a new edit.");
            proposedReplacement = null;
        } else {
            final SelectionTarget captured=target;
            final String replacement=proposedReplacement;
            final int revision=inputRevision;
            java.util.function.BooleanSupplier valid=() -> inputRevision==revision && target==captured
                    && !requestPending && replacement==proposedReplacement;
            if(new ReplacementReview(captured,replacement,valid).showAndGet() && valid.getAsBoolean()) {
                setSelection(null,null,null);
                response.setText("Replacement applied. Use the editor's Undo command to undo it.");
            }
        }
        updateButtons();
    }

    void suggestImprovement() {
        if (requestPending) {
            response.setText("Wait for the current request to finish, then choose Suggest improvement.");
        } else {
            sendRequest(true);
        }
    }

    private void sendRequest(boolean edit) {
        if(requestPending || profileBusy || !currentProfileValid()) return;
        String customInstruction = prompt.getText().trim();
        ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
        String instruction = edit ? selectedMode.instruction(customInstruction, target) : customInstruction;
        String selectedText = selection.getText();
        String modelId = model.getText().trim();
        SelectionTarget requestTarget = target;
        boolean changingCode = edit && selectedMode != ImprovementMode.REVIEW;
        boolean reviewableEdit = changingCode && requestTarget != null;
        if (edit && selectedText.isEmpty()) {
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
        final boolean stream=streaming.isSelected();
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
                || !currentProfileValid() || !confirmedUrl.equals(baseUrl.getText())) return;
        if (key.indexOf('\r') >= 0 || key.indexOf('\n') >= 0) {
            response.setText("Enter the API key on one line.");
            return;
        }
        final StreamingRequest control=new StreamingRequest(); running=control;
        final long started=System.nanoTime(); requestStarted=started;
        timerLabel.setText("Generating...");
        int requestRevision = inputRevision;
        proposedReplacement = null;
        requestPending = true;
        updateButtons();
        response.setText("Waiting for " + modelId + "…");
        worker = new SwingWorker<ChatResult, String>() {
            private boolean first=true;
            private final StringBuffer received=new StringBuffer();
            @Override
            protected ChatResult doInBackground() throws IOException {
                String rules=includeRules?ProjectRules.read(project):"";
                control.check();
                try (SseDiagnostics diag = SseDiagnostics.open(captureDiagnostics)) {
                    return ChatApi.complete(url, modelId, key, withRules(contextualInstruction,rules), selectedText,stream,control,piece -> { received.append(piece); publish(piece); }, diag);
                }
            }
            @Override protected void process(List<String> chunks) {
                if(running!=control || inputRevision!=requestRevision || control.cancelled()) return;
                if(first) { response.setText(""); first=false; }
                for(String chunk:chunks) response.append(chunk);
            }

            @Override
            protected void done() {
                if(running!=control || inputRevision!=requestRevision) return;
                try {
                    if(control.cancelled()) throw new CancellationException();
                    ChatResult result = get();
                    String reply = result.text;
                    if(!result.isComplete()) {
                        String partial=reply+"\n\n"+result.warning();
                        if(changingCode) partial+="\nNo replacement available; do not apply incomplete code.";
                        response.setText(partial);
                        if(!changingCode) remember(modelId,edit,selectedMode,customInstruction,selectedText,partial,capturedContext);
                        return;
                    }
                    remember(modelId,edit,selectedMode,customInstruction,selectedText,reply,capturedContext);
                    if (changingCode && !reviewableEdit && selectedMode.whitespaceOnly(selectedText, reply)) {
                        response.setText("Only whitespace changed. Use Format to request layout changes.");
                    } else if (!reviewableEdit) {
                        response.setText(reply);
                    } else if (requestTarget != target || !requestTarget.canApply()) {
                        response.setText("The selection or file changed. Request a new edit.");
                    } else {
                        String replacement = ReplacementResponse.parse(reply);
                        if (replacement == null) {
                            response.setText("The model did not return an applicable replacement.\n\n" + reply);
                        } else if (replacement.trim().isEmpty()) {
                            response.setText("The model returned an empty replacement. No edit is available.");
                        } else if (requestTarget.text.equals(replacement)) {
                            response.setText("The model proposed no change.");
                        } else {
                            if (selectedMode.whitespaceOnly(selectedText, replacement)) {
                                response.setText("Only whitespace changed. Use Format to request layout changes.");
                                return;
                            }
                            proposedReplacement = replacement;
                            response.setText("Replacement ready. Use Review diff to compare and apply it.");
                        }
                    }
                } catch (CancellationException exception) {
                    proposedReplacement=null;
                    response.append("\n\n[Stopped — incomplete response; no replacement available.]");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    response.setText("Request interrupted.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    if(!changingCode && received.length()>0) {
                        response.setText(received.toString()+"\n\n[Incomplete response: connection or provider error.]");
                    } else if (cause instanceof SSLException) {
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
                } finally {
                    running=null; worker=null; requestStarted=0;
                    timerLabel.setText(String.format(java.util.Locale.ROOT,"%.1f s",(System.nanoTime()-started)/1e9));
                    response.setCaretPosition(0);
                    requestPending = false;
                    updateButtons();
                }
                if (reviewableEdit && proposedReplacement != null && openReview.isSelected()) {
                    reviewReplacement();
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
        if(requestPending || profileBusy) return;
        String instruction = prompt.getText().trim();
        if (!selection.getText().isEmpty()) {
            ImprovementMode selectedMode = (ImprovementMode) mode.getSelectedItem();
            instruction = selectedMode.instruction(instruction, target);
        }
        String text = selection.getText();
        final String contextualInstruction=withEditorContext(instruction);
        final boolean includeRules=useRules.isSelected();
        final int revision=inputRevision;
        final StreamingRequest control=new StreamingRequest();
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
