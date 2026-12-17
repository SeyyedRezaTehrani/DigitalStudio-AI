package digitalstudio.ai;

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
    private SelectionTarget target;
    private RequestContext requestContext;
    private String proposedReplacement;
    private boolean requestPending;
    private final JLabel selectionStatus = new JLabel("Use the editor or Project context menu.");
    private final JCheckBox openReview = new JCheckBox("Open diff when ready", true);

    AssistantPanel() {
        super(new BorderLayout(0, 8));
        setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        JPanel selectionSection = textSection("File or selection to send", selection);
        selectionSection.add(selectionStatus, BorderLayout.SOUTH);
        JPanel apiSettings = new JPanel(new GridLayout(0, 1, 0, 3));
        addField(apiSettings, "API base URL", baseUrl);
        addField(apiSettings, "Model ID", model);
        addField(apiSettings, "API key (optional for local providers)", apiKey);
        fields.add(apiSettings);
        fields.add(Box.createVerticalStrut(8));
        fields.add(selectionSection);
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
        controls.add(send);
        JPanel editControls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        editControls.add(requestEdit);
        editControls.add(review);
        editControls.add(openReview);
        fields.add(controls);
        fields.add(editControls);
        add(fields, BorderLayout.NORTH);
        add(textSection("Response", response), BorderLayout.CENTER);
    }

    void setSelection(String text, SelectionTarget newTarget, RequestContext newContext) {
        target = newTarget;
        requestContext = newContext;
        proposedReplacement = null;
        updateButtons();
        selection.setText(text == null ? "" : text);
        selection.setCaretPosition(0);
        selectionStatus.setText(text == null || text.isEmpty()
                ? "No text selected."
                : (target == null ? "Selection" : target.scope.label + ": " + target.name())
                    + " | Characters: " + text.codePointCount(0, text.length())
                    + (newContext != null && newContext.language != null ? " | " + newContext.language : ""));
        selectionStatus.setToolTipText(newContext == null ? null : newContext.path);
        if (!requestPending) {
            response.setText("");
        }
        prompt.requestFocusInWindow();
    }

    private static void addField(JPanel fields, String name, JComponent input) {
        JLabel label = new JLabel(name);
        label.setLabelFor(input);
        fields.add(label);
        fields.add(input);
    }

    private void updateButtons() {
        send.setEnabled(!requestPending);
        preview.setEnabled(!requestPending);
        requestEdit.setEnabled(!requestPending && target != null);
        review.setEnabled(!requestPending && target != null && proposedReplacement != null);
    }

    private void reviewReplacement() {
        if (target == null || proposedReplacement == null) {
            return;
        }
        if (!target.canApply()) {
            response.setText("The file changed or is read-only. Select the text again and request a new edit.");
            proposedReplacement = null;
        } else if (new ReplacementReview(target, proposedReplacement).showAndGet()) {
            setSelection(null, null, null);
            response.setText("Replacement applied. Use the editor's Undo command to undo it.");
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
        String customInstruction = prompt.getText().trim();
        String instruction = edit && customInstruction.isEmpty()
                ? "Improve readability and maintainability. Preserve behavior, public interfaces, and file format."
                : customInstruction;
        String selectedText = selection.getText();
        String modelId = model.getText().trim();
        SelectionTarget requestTarget = target;
        if (edit && (requestTarget == null || !requestTarget.canApply())) {
            response.setText("Choose text in a writable file or script and load it into DigitalStudio AI again.");
            return;
        }
        if (selectedText.length() > SelectionTarget.MAX_FILE_CHARACTERS) {
            response.setText("The input is too large for this demo. Select up to "
                    + SelectionTarget.MAX_FILE_CHARACTERS + " characters.");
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
        boolean local = "localhost".equalsIgnoreCase(url.getHost())
                || "127.0.0.1".equals(url.getHost()) || "[::1]".equals(url.getHost());
        if (!local && JOptionPane.showConfirmDialog(this,
                "Send the instruction and "
                        + (requestTarget == null ? "the selected text"
                            : requestTarget.scope.label.toLowerCase(java.util.Locale.ROOT))
                        + " to " + url.getHost() + "?"
                        + (requestContext != null && requestContext.path != null
                            ? "\nFile context: " + requestContext.path : ""),
                "Confirm external request", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }

        char[] password = apiKey.getPassword();
        String key = new String(password).trim();
        Arrays.fill(password, '\0');
        if (key.indexOf('\r') >= 0 || key.indexOf('\n') >= 0) {
            response.setText("Enter the API key on one line.");
            return;
        }
        String requestInstruction = edit
                ? (requestTarget.scope == SelectionTarget.Scope.FILE
                    ? "Improve the supplied file. Return the complete file, including unchanged sections. "
                    : requestTarget.scope == SelectionTarget.Scope.SCRIPT
                        ? "Improve the supplied script. Return the complete script without any surrounding XML. "
                        : "Rewrite only the selected fragment. ")
                  + "Return a JSON object with exactly one string field named replacement. "
                  + "Put the complete replacement text in that field, preserving indentation as appropriate. "
                  + "Do not include explanations or Markdown.\n\nInstruction:\n" + instruction
                : instruction;
        String contextualInstruction = withEditorContext(requestInstruction);
        proposedReplacement = null;
        requestPending = true;
        updateButtons();
        response.setText("Waiting for " + modelId + "…");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws IOException {
                return ChatApi.complete(url, modelId, key, contextualInstruction, selectedText);
            }

            @Override
            protected void done() {
                try {
                    String reply = get();
                    if (!edit) {
                        response.setText(reply);
                    } else if (requestTarget != target || !requestTarget.canApply()) {
                        response.setText("The selection or file changed. Request a new edit.");
                    } else {
                        String replacement = ReplacementResponse.parse(reply);
                        if (replacement == null) {
                            response.setText("The model did not return an applicable replacement.\n\n" + reply);
                        } else if (requestTarget.text.equals(replacement)) {
                            response.setText("The model proposed no change.");
                        } else {
                            proposedReplacement = replacement;
                            response.setText("Replacement ready. Use Review diff to compare and apply it.");
                        }
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    response.setText("Request interrupted.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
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
                } finally {
                    response.setCaretPosition(0);
                    requestPending = false;
                    updateButtons();
                }
                if (edit && proposedReplacement != null && openReview.isSelected()) {
                    reviewReplacement();
                }
            }
        }.execute();
    }

    private String withEditorContext(String instruction) {
        return requestContext == null
                ? "Preserve the original language and syntax of any code you modify.\n\n" + instruction
                : requestContext.addTo(instruction);
    }

    private void showPreview() {
        String instruction = prompt.getText().trim();
        if (instruction.isEmpty()) {
            response.setText("Enter an instruction to create a preview.");
            prompt.requestFocusInWindow();
            return;
        }
        String text = selection.getText();
        response.setText("Offline preview. No request was sent.\n\n"
                + withEditorContext(instruction) + "\n\n"
                + "Selected text:\n" + (text.isEmpty() ? "(none)" : text));
        response.setCaretPosition(0);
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
