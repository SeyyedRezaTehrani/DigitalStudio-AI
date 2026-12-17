# DigitalStudio AI 0.7.0

Install the release JAR using **Settings → Plugins → Install plugin from disk** and restart DigitalStudio. The release targets DigitalStudio build `IC-171.3780.107` and Java 8.

| Where | Commands |
| --- | --- |
| Source editor | **Send Selection to DigitalStudio AI** and **Send Whole File to DigitalStudio AI** |
| Embedded IntelliJ script editor | **Send Selection**, **Send Whole Script**, and **Suggest Improvement** in the right-click menu |
| Project tree or editor tab | **Send Whole File to DigitalStudio AI** |
| DigitalStudio AI panel | **Load open tab**, **Choose file…**, and **Paste code** |

In an embedded editor, click inside the script before using a shortcut.

| Default shortcut | Action |
| --- | --- |
| `Ctrl+Alt+A` | Load the selection into the AI panel |
| `Ctrl+Alt+Shift+A` | Load the embedded script document into the AI panel |
| `Ctrl+Alt+I` | Request an improvement for the selection or the whole script |

The first two shortcuts load text for review. Configure an OpenAI-compatible API URL and model, then choose **Send to model** or **Suggest improvement**. **Improvement Mode** controls the improvement button and its shortcut. Instructions are optional for these modes. **Send to model** uses the free-form instruction. With code loaded, **Preview (offline)** shows the selected mode prompt.

| Mode | Purpose |
| --- | --- |
| Smart Improve (default) | Request a substantive change. The plugin suppresses suggestions that differ only in whitespace. |
| Format | Request layout changes. |
| Refactor | Simplify code while preserving behavior. |
| Optimize | Reduce unnecessary work. |
| Fix Bugs | Correct defects with clear expected behavior. |
| Code Review | Display findings and tests in Persian by default, without opening a diff. |

The model receives Groovy-specific guidance for DigitalStudio APIs, numeric precision and service contracts when the language is Groovy. **Open diff when ready** controls whether the comparison opens automatically.

Both **Send to model** and **Suggest improvement** give the model the editor scope, language, and project-relative file path when available. The file name is used outside the project root. For a virtual embedded document, the context can use the single selected host file and uses Groovy when the embedded editor reports Grace or exposes no language. Internal editor names such as `BsOperationEditor` appear as editor metadata. A selection inside an XML script CDATA section is also identified as Groovy. **Preview (offline)** shows this context before sending. Only the text loaded in the panel is included as code.

The script command captures only the embedded document and rejects an XML container. The plugin checks that the document remains writable and unchanged before applying the proposed replacement. **Apply replacement** edits the captured document as one IDE command, which supports the editor's Undo. Use DigitalStudio's usual save workflow for the form.

The right-click integration adds a **DigitalStudio AI** submenu to the embedded IntelliJ editor’s registered action group. The existing editor actions are included when the plugin needs to build the popup. For browser editors such as Monaco, use the panel to load the open file or choose a saved file. Save browser edits before loading the whole file. For unsaved code, select it in the browser editor, copy it, then use **Paste code**. The panel uses the open tab as the language hint for pasted code. Monaco controls its own right-click menu. Suggestions for pasted text and files loaded without an IntelliJ text editor appear in **Response** for manual use. `Ctrl+Alt+I` gives the AI action priority inside embedded IntelliJ editors. In Source, the default keymap also assigns it to Auto-Indent Lines. To invoke **Suggest Improvement** there, use the **Tools** menu or configure another binding in **Settings → Keymap**.

The plugin processes one file, script, or selection per request, up to 120,000 Java characters for files and 24,000 for scripts or fragments. API settings are held in memory for the panel session.

To build from source on Windows, run `.\Build-Assistant.ps1` from the extracted source directory with a JDK that supports `--release 8` available on PATH. The script uses `D:\DigitalStudio\lib` by default. Pass `-DigitalStudioHome` to use another installation path. The result is `build\DigitalStudio-AI.jar`.
