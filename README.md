# DigitalStudio AI 0.8.0

Install the release JAR using **Settings â†’ Plugins â†’ Install plugin from disk** and restart DigitalStudio. The release targets DigitalStudio build `IC-171.3780.107` and Java 8.

| Where | Commands |
| --- | --- |
| Source editor | **Send Selection to DigitalStudio AI** and **Send Whole File to DigitalStudio AI** |
| Embedded IntelliJ script editor | **Send Selection**, **Send Whole Script**, and **Suggest Improvement** in the right-click menu |
| Project tree or editor tab | **Send Whole File to DigitalStudio AI** |
| DigitalStudio AI panel | **Load open tab**, **Choose fileâ€¦**, and **Paste code** |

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

The right-click integration adds a **DigitalStudio AI** submenu to the embedded IntelliJ editorâ€™s registered action group. The existing editor actions are included when the plugin needs to build the popup. For browser editors such as Monaco, use the panel to load the open file or choose a saved file. Save browser edits before loading the whole file. For unsaved code, select it in the browser editor, copy it, then use **Paste code**. The panel uses the open tab as the language hint for pasted code. Monaco controls its own right-click menu. Suggestions for pasted text and files loaded without an IntelliJ text editor appear in **Response** for manual use. `Ctrl+Alt+I` gives the AI action priority inside embedded IntelliJ editors. In Source, the default keymap also assigns it to Auto-Indent Lines. To invoke **Suggest Improvement** there, use the **Tools** menu or configure another binding in **Settings â†’ Keymap**.

The plugin processes one file, script, or selection per request, up to 120,000 Java characters for files and 24,000 for scripts or fragments. Profile metadata is persisted; API keys use the IDE PasswordSafe policy.

To build from source on Windows, run `.\Build-Assistant.ps1` from the extracted source directory with a JDK that supports `--release 8` available on PATH. The script uses `D:\DigitalStudio\lib` by default. Pass `-DigitalStudioHome` to use another installation path. The result is `build\DigitalStudio-AI.jar`.

## 0.8.0 additions

- Select or add a named profile; explicitly click Save profile to persist URL, model and streaming preference. PasswordSafe credentials are scoped to profile ID and URL; persistence depends on the IDE password storage policy.
- Test Connection / Load Models performs GET /models and lets you select a returned model. A provider without /models may still support chat.
- Streaming supports OpenAI-style SSE; uncheck Streaming for providers that require non-streaming. Stop interrupts the local request and disables application of incomplete edits. Server-side generation may continue.
- History keeps up to 20 completed responses in panel memory; loading an entry restores text and instruction for manual re-send, never a stale editor replacement target.
- Use Project Rules is opt-in. The root .digitalstudio-ai.md is read as UTF-8 (32 KiB maximum), included in offline preview and disclosed in external request confirmation. Do not put secrets in this file.
- Open in Browser (HTML) produces a local, escaped RTL report with LTR fenced code blocks. It uses basic heading and code-block formatting, not a full Markdown engine. Temporary reports may remain if the IDE crashes.

## Validation status

Source reconstructed from the supplied 0.7.0 text export. Build against the actual DigitalStudio 171 libraries and test the IDE integration before deploying. No release JAR is included.
