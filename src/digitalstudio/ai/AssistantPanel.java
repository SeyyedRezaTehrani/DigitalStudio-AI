package digitalstudio.ai;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import javax.net.ssl.SSLException;

final class AssistantPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JTextArea selection = createTextArea(false, 5);
    private final JTextArea prompt = createTextArea(true, 4);
    private final JTextArea response = createTextArea(false, 8);
    private final JTextField baseUrl = new JTextField("http://127.0.0.1:11434/v1");
    private final JTextField model = new JTextField();
    private final JPasswordField apiKey = new JPasswordField();
    private final JButton send = new JButton("Send to model");
    private final JButton preview = new JButton("Preview (offline)");
    private final JLabel selectionStatus = new JLabel("Select code in the editor and use Send Selection to DigitalStudio AI.");

    AssistantPanel() {
        super(new BorderLayout(0, 8));
        setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        JPanel selectionSection = textSection("Selected text", selection);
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
        send.addActionListener(event -> sendRequest());
        preview.addActionListener(event -> showPreview());
        JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 0));
        controls.add(preview);
        controls.add(send);
        fields.add(controls);
        add(fields, BorderLayout.NORTH);
        add(textSection("Response", response), BorderLayout.CENTER);
    }

    void setSelection(String text) {
        selection.setText(text == null ? "" : text);
        selection.setCaretPosition(0);
        selectionStatus.setText(text == null || text.isEmpty()
                ? "No text selected."
                : "Characters selected: " + text.codePointCount(0, text.length()));
        if (send.isEnabled()) {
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

    private void sendRequest() {
        String instruction = prompt.getText().trim();
        String selectedText = selection.getText();
        String modelId = model.getText().trim();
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
                "Send the instruction and selected text to " + url.getHost() + "?",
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
        send.setEnabled(false);
        preview.setEnabled(false);
        response.setText("Waiting for " + modelId + "…");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws IOException {
                return ChatApi.complete(url, modelId, key, instruction, selectedText);
            }

            @Override
            protected void done() {
                try {
                    response.setText(get());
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
                    send.setEnabled(true);
                    preview.setEnabled(true);
                }
            }
        }.execute();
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
                + "Instruction:\n" + instruction + "\n\n"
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
        area.setEditable(editable);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }
}
