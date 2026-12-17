package digitalstudio.ai;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Dimension;

final class AssistantPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JTextArea selection = createTextArea(false, 5);
    private final JTextArea prompt = createTextArea(true, 4);
    private final JTextArea response = createTextArea(false, 8);
    private final JLabel selectionStatus = new JLabel("Select code in the editor and use Send Selection to DigitalStudio AI.");

    AssistantPanel() {
        super(new BorderLayout(0, 8));
        setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        JPanel selectionSection = textSection("Selected text", selection);
        selectionSection.add(selectionStatus, BorderLayout.SOUTH);
        fields.add(selectionSection);
        fields.add(Box.createVerticalStrut(8));
        fields.add(textSection("Instruction", prompt));
        fields.add(Box.createVerticalStrut(8));
        JButton preview = new JButton("Preview (offline)");
        preview.addActionListener(event -> showPreview());
        JPanel controls = new JPanel(new BorderLayout());
        controls.add(preview, BorderLayout.WEST);
        fields.add(controls);
        add(fields, BorderLayout.NORTH);
        add(textSection("Response preview", response), BorderLayout.CENTER);
    }

    void setSelection(String text) {
        selection.setText(text == null ? "" : text);
        selection.setCaretPosition(0);
        selectionStatus.setText(text == null || text.isEmpty()
                ? "No text selected."
                : "Characters selected: " + text.codePointCount(0, text.length()));
        response.setText("");
        prompt.requestFocusInWindow();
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
