package digitalstudio.ai;

import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBScrollPane;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

final class SettingsDialog extends DialogWrapper {
    private final AssistantPanel panel;
    private final AssistantPanel.ProfileSession session;
    private final AssistantSettings settings;
    private final JComboBox<String> profiles = new JComboBox<>();
    private final List<AssistantSettings.Profile> visibleProfiles = new ArrayList<>();
    private final JTextField baseUrl = new JTextField(32);
    private final JTextField model = new JTextField(32);
    private final JPasswordField apiKey = new JPasswordField(32);
    private final JCheckBox useRules = new JCheckBox("Use Project Rules");
    private final JCheckBox openReview = new JCheckBox("Open diff when ready");
    private final JCheckBox diagnostics = new JCheckBox("Request diagnostics (no code or keys)");
    private final JButton addProfile = new JButton("+ Profile");
    private final JButton deleteProfile = new JButton("- Profile");
    private final JButton saveProfile = new JButton("Save profile");
    private final JButton test = new JButton("Test Connection / Load Models");
    private final JTextArea status = new JTextArea(3, 32);
    private boolean refreshing;

    SettingsDialog(AssistantPanel panel, AssistantPanel.ProfileSession session) {
        super(panel, true);
        this.panel = panel;
        this.session = session;
        this.settings = session.settings;
        setTitle("DigitalStudio AI Settings");
        setOKButtonText("Close");
        refreshFields();

        profiles.addActionListener(event -> {
            int index = profiles.getSelectedIndex();
            if (!refreshing && !session.busy && index >= 0) {
                showStatus("");
                panel.loadProfile(visibleProfiles.get(index));
            }
        });
        AssistantPanel.watchText(baseUrl, () -> {
            if (refreshing) return;
            session.baseUrl = baseUrl.getText();
            session.setKey(new char[0]);
            apiKey.setText("");
            showStatus("API URL changed. Re-enter the key for this URL if required.");
        });
        AssistantPanel.watchText(model, () -> {
            if (refreshing) return;
            session.model = model.getText();
            panel.updateButtons();
        });
        AssistantPanel.watchText(apiKey, () -> {
            if (!refreshing) session.setKey(apiKey.getPassword());
        });
        useRules.addActionListener(event -> {
            settings.getState().rules = useRules.isSelected();
            panel.updateButtons();
        });
        openReview.addActionListener(event -> {
            session.openReview = openReview.isSelected();
            panel.updateButtons();
        });
        diagnostics.addActionListener(event -> {
            session.diagnostics = diagnostics.isSelected();
            panel.updateButtons();
        });
        addProfile.addActionListener(event -> createProfile());
        deleteProfile.addActionListener(event -> deleteProfile());
        saveProfile.addActionListener(event -> saveProfile());
        test.addActionListener(event -> testConnection());
        init();
        updateControls();
    }

    @Override
    protected JComponent createCenterPanel() {
        JPanel form = new JPanel(new GridBagLayout());
        addField(form, 0, "Active profile", profiles);
        addField(form, 1, "API base URL", baseUrl);
        addField(form, 2, "Model ID", model);
        addField(form, 3, "API key (optional for local providers)", apiKey);

        JPanel profileActions = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        profileActions.add(addProfile);
        profileActions.add(deleteProfile);
        profileActions.add(saveProfile);
        profileActions.add(test);
        form.add(profileActions, fullRow(4));

        JPanel options = new JPanel();
        options.setLayout(new BoxLayout(options, BoxLayout.Y_AXIS));
        options.add(useRules);
        options.add(openReview);
        options.add(diagnostics);
        JButton logs = new JButton("Open diagnostics folder");
        logs.addActionListener(event -> openDiagnosticsFolder());
        options.add(logs);
        form.add(options, fullRow(5));

        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setFont(AssistantPanel.textFont(status.getFont()));
        status.getAccessibleContext().setAccessibleName("Settings status");
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.add(form, BorderLayout.NORTH);
        center.add(new JBScrollPane(status), BorderLayout.CENTER);
        return center;
    }

    @Override
    protected Action[] createActions() {
        return new Action[]{getOKAction()};
    }

    private static void addField(JPanel form, int row, String name, JComponent field) {
        JLabel label = new JLabel(name);
        label.setLabelFor(field);
        GridBagConstraints left = new GridBagConstraints();
        left.gridy = row;
        left.anchor = GridBagConstraints.LINE_START;
        left.insets = new Insets(3, 0, 3, 8);
        form.add(label, left);

        GridBagConstraints right = new GridBagConstraints();
        right.gridx = 1;
        right.gridy = row;
        right.weightx = 1;
        right.fill = GridBagConstraints.HORIZONTAL;
        right.insets = new Insets(3, 0, 3, 0);
        form.add(field, right);
    }

    private static GridBagConstraints fullRow(int row) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.gridwidth = 2;
        constraints.anchor = GridBagConstraints.LINE_START;
        constraints.insets = new Insets(5, 0, 0, 0);
        return constraints;
    }

    void refreshFields() {
        refreshing = true;
        try {
            visibleProfiles.clear();
            visibleProfiles.addAll(settings.getState().profiles);
            profiles.removeAllItems();
            for (AssistantSettings.Profile profile : visibleProfiles) {
                profiles.addItem(profile.name);
            }
            profiles.setSelectedIndex(visibleProfiles.indexOf(session.profile));
            baseUrl.setText(session.baseUrl);
            model.setText(session.model);
            useRules.setSelected(settings.getState().rules);
            openReview.setSelected(session.openReview);
            diagnostics.setSelected(session.diagnostics);
        } finally {
            refreshing = false;
        }
        refreshKey();
    }

    void refreshKey() {
        refreshing = true;
        char[] key = session.copyKey();
        try {
            apiKey.setText(new String(key));
        } finally {
            Arrays.fill(key, '\0');
            refreshing = false;
        }
    }

    void updateControls() {
        boolean idle = !session.busy;
        for (Component control : new Component[]{profiles, baseUrl, model, apiKey, addProfile,
                saveProfile, test, useRules, openReview, diagnostics}) {
            control.setEnabled(idle);
        }
        deleteProfile.setEnabled(idle && settings.getState().profiles.size() > 1);
        setOKActionEnabled(idle);
        getCancelAction().setEnabled(idle);
    }

    void showStatus(String message) {
        status.setText(message);
        status.setCaretPosition(0);
    }

    private void createProfile() {
        if (session.busy) return;
        String name = JOptionPane.showInputDialog(baseUrl, "Profile name:");
        if (name == null || name.trim().isEmpty() || session.busy || !beginMutation()) return;
        try {
            AssistantSettings.Profile profile = new AssistantSettings.Profile();
            profile.name = name.trim();
            settings.getState().profiles.add(profile);
            panel.loadProfile(profile);
            showStatus("Profile added.");
        } finally {
            settings.endProfileMutation();
        }
    }

    private void saveProfile() {
        if (session.busy || !panel.currentProfileValid()) return;
        final String url = session.baseUrl.trim();
        final String modelId = session.model.trim();
        final String key = session.readKey();
        try {
            ChatApi.endpoint(url);
        } catch (MalformedURLException ex) {
            showStatus("Invalid API URL.");
            return;
        }
        if (!validateKey(key) || !beginMutation()) return;
        final AssistantSettings.Profile profile = session.profile;
        final String oldUrl = profile.url;
        panel.setProfileBusy(true);
        showStatus("Saving profile…");
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() {
                CredentialStore.write(profile.id, url, key);
                if (!oldUrl.equals(url)) {
                    try {
                        CredentialStore.write(profile.id, oldUrl, "");
                    } catch (RuntimeException ex) {
                        return false;
                    }
                }
                return true;
            }

            @Override
            protected void done() {
                try {
                    boolean cleaned = get();
                    profile.url = url;
                    session.loadedUrl = url;
                    profile.model = modelId;
                    showStatus(cleaned ? "Profile saved using PasswordSafe policy."
                            : "Profile saved, but old credential cleanup failed. Remove the old entry in the IDE password store.");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showStatus("PasswordSafe could not save the key. Profile not saved.");
                } catch (ExecutionException ex) {
                    showStatus("PasswordSafe could not save the key. Profile not saved.");
                } finally {
                    settings.endProfileMutation();
                    panel.setProfileBusy(false);
                }
            }
        }.execute();
    }

    private void deleteProfile() {
        if (session.busy || !panel.currentProfileValid() || settings.getState().profiles.size() <= 1) return;
        final AssistantSettings.Profile profile = session.profile;
        if (JOptionPane.showConfirmDialog(baseUrl, "Delete profile " + profile.name + " and its stored API key?",
                "Delete profile", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        if (session.busy || session.profile != profile || !panel.currentProfileValid()
                || settings.getState().profiles.size() <= 1 || !beginMutation()) return;
        final String oldUrl = profile.url;
        panel.setProfileBusy(true);
        showStatus("Deleting profile…");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                CredentialStore.write(profile.id, oldUrl, "");
                return null;
            }

            @Override
            protected void done() {
                boolean deleted = false;
                try {
                    get();
                    settings.getState().profiles.remove(profile);
                    deleted = true;
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showStatus("Could not remove stored credential. Profile retained.");
                } catch (ExecutionException ex) {
                    showStatus("Could not remove stored credential. Profile retained.");
                } finally {
                    settings.endProfileMutation();
                    if (!deleted) panel.setProfileBusy(false);
                }
                if (deleted) {
                    panel.loadProfile(settings.active());
                    showStatus("Profile deleted.");
                }
            }
        }.execute();
    }

    private boolean beginMutation() {
        if (settings.beginProfileMutation()) return true;
        showStatus("Another window is updating a profile. Retry when it finishes.");
        return false;
    }

    private boolean validateKey(String key) {
        if (!key.contains("\n") && !key.contains("\r")) return true;
        showStatus("Invalid API key.");
        return false;
    }

    private void testConnection() {
        if (session.busy || !panel.currentProfileValid()) return;
        final String confirmedUrl = session.baseUrl;
        final AssistantSettings.Profile confirmedProfile = session.profile;
        final URL endpoint;
        try {
            endpoint = ChatApi.endpoint(confirmedUrl);
        } catch (MalformedURLException ex) {
            showStatus("Invalid API URL.");
            return;
        }
        final String key = session.readKey();
        if (!validateKey(key)) return;
        if (!ChatApi.isLoopbackHost(endpoint.getHost()) && JOptionPane.showConfirmDialog(baseUrl,
                "Send API credentials to " + endpoint.getHost() + " for /models?",
                "Confirm", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        if (session.busy || session.profile != confirmedProfile || !panel.currentProfileValid()
                || !confirmedUrl.equals(session.baseUrl) || !key.equals(session.readKey())) return;
        final int revision = panel.inputRevision();
        panel.setProfileBusy(true);
        showStatus("Testing connection…");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws IOException {
                return ChatApi.models(endpoint, key);
            }

            @Override
            protected void done() {
                try {
                    String list = get();
                    if (revision != panel.inputRevision()) {
                        showStatus("Connection result discarded because the loaded input changed.");
                        return;
                    }
                    if (!panel.profileMatchesStored()) {
                        showStatus("Profile changed in another window. Select the profile again to reload.");
                        return;
                    }
                    showStatus("Connection successful.\nAvailable models:\n" + list);
                    if (!list.trim().isEmpty()) {
                        String[] models = list.trim().split("\n");
                        Object chosen = JOptionPane.showInputDialog(baseUrl, "Choose model", "Available models",
                                JOptionPane.PLAIN_MESSAGE, null, models, models[0]);
                        if (chosen == null || revision != panel.inputRevision()) return;
                        if (panel.profileMatchesStored()) {
                            model.setText(chosen.toString());
                        } else {
                            showStatus("Profile changed in another window. Select the profile again to reload.");
                        }
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showStatus("Connection test interrupted.");
                } catch (ExecutionException ex) {
                    if (revision == panel.inputRevision()) {
                        showStatus("Connection test failed: "
                                + (ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage()));
                    }
                } finally {
                    panel.setProfileBusy(false);
                }
            }
        }.execute();
    }

    private void openDiagnosticsFolder() {
        try {
            Files.createDirectories(RequestDiagnostics.folder());
            Desktop.getDesktop().open(RequestDiagnostics.folder().toFile());
        } catch (Exception ex) {
            showStatus("Diagnostics folder: " + RequestDiagnostics.folder());
        }
    }
}
