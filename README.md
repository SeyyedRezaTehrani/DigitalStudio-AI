# DigitalStudio AI 0.6.1

Install the release JAR using **Settings → Plugins → Install plugin from disk** and restart DigitalStudio. The release targets DigitalStudio build `IC-171.3780.107` and Java 8.

| Where | Commands |
| --- | --- |
| Source editor | **Send Selection to DigitalStudio AI** and **Send Whole File to DigitalStudio AI** |
| Embedded IntelliJ script editor | **Send Selection**, **Send Whole Script**, and **Suggest Improvement** in the right-click menu |
| Project tree | **Send Whole File to DigitalStudio AI** |

In an embedded editor, click inside the script before using a shortcut.

| Default shortcut | Action |
| --- | --- |
| `Ctrl+Alt+A` | Load the selection into the AI panel |
| `Ctrl+Alt+Shift+A` | Load the embedded script document into the AI panel |
| `Ctrl+Alt+I` | Request an improvement for the selection or the whole script |

The first two shortcuts load text for review. Configure an OpenAI-compatible API URL and model, then choose **Send to model** or **Suggest improvement**. A blank improvement instruction requests readability improvements that preserve behavior. **Open diff when ready** controls whether the comparison opens automatically.

Both **Send to model** and **Suggest improvement** give the model the editor scope, language, and project-relative file path when available. The file name is used outside the project root. For a virtual embedded document, the context can use the single selected host file and defaults to Groovy when the editor has no language. A selection inside an XML script CDATA section is also identified as Groovy. **Preview (offline)** shows this context before sending. Only the text loaded in the panel is included as code.

The script command captures only the embedded document and rejects an XML container. The plugin checks that the document remains writable and unchanged before applying the proposed replacement. **Apply replacement** edits the captured document as one IDE command, which supports the editor's Undo. Use DigitalStudio's usual save workflow for the form.

The right-click integration uses the embedded IntelliJ editor’s configured action group and adds the DigitalStudio AI actions. A browser-based or other non-IntelliJ editor needs its own integration. `Ctrl+Alt+I` gives the AI action priority inside embedded IntelliJ editors. In Source, the default keymap also assigns it to Auto-Indent Lines. To invoke **Suggest Improvement** there, use the **Tools** menu or configure another binding in **Settings → Keymap**.

The plugin processes one file, script, or selection per request, up to 24,000 Java characters. API settings are held in memory for the panel session.

To build from source on Windows, run `.\Build-Assistant.ps1` from the extracted source directory with a JDK that supports `--release 8` available on PATH. The script uses `D:\DigitalStudio\lib` by default. Pass `-DigitalStudioHome` to use another installation path. The result is `build\DigitalStudio-AI.jar`.
