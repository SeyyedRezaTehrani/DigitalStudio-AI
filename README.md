# DigitalStudio AI 0.8.7 — Unified Send & Diff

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

The first two shortcuts load text for review. Open **Settings** from the toolbar gear or the profile/model label. Select a profile and enter the OpenAI-compatible API URL and model. Use **Save profile** to persist those fields and the API key according to the IDE PasswordSafe policy.

Choose **Improvement Mode** above the workspace. Enter a request in **Instruction** and use **Send to model** or press `Ctrl+Enter` there. Instructions are optional for code modes, and Chat / Ask AI requires an instruction and can run without code. The read-only **Code** tab shows the loaded text and its character count. Drag the divider to resize **Response**. Open **Load ▾** for **Load Open Tab**, **Choose File…**, **Paste Code**, or **Preview Prompt (Offline)**. Use **Copy** and **HTML** on the right of the **Response** header. The editor Suggest Improvement action uses the same request path and switches Chat to Smart Improve when needed.

| Mode | Purpose |
| --- | --- |
| Smart Improve (default) | Request a substantive change. The plugin suppresses suggestions that differ only in whitespace. |
| Format | Request layout changes. |
| Refactor | Simplify code while preserving behavior. |
| Optimize | Reduce unnecessary work. |
| Fix Bugs | Correct defects with clear expected behavior. |
| Code Review | Display findings and tests in Persian by default, without opening a diff. |
| Chat / Ask AI | Free-form question, optional loaded code, text only. |

The model receives Groovy-specific guidance for DigitalStudio APIs, numeric precision and service contracts when the language is Groovy. **Open diff when ready** in **Settings** controls whether the comparison opens automatically.

The unified **Send to model** and editor **Suggest improvement** action give the model the editor scope, language, and project-relative file path when available. The file name is used outside the project root. For a virtual embedded document, the context can use the single selected host file and uses Groovy when the embedded editor reports Grace or exposes no language. Internal editor names such as `BsOperationEditor` appear as editor metadata. A selection inside an XML script CDATA section is also identified as Groovy. **Load > Preview Prompt (Offline)** shows this context before sending. Only the text loaded in the panel is included as code.

The script command captures only the embedded document and rejects an XML container. The plugin checks that the document remains writable and unchanged before applying the proposed replacement. **Apply replacement** edits the captured document as one IDE command, which supports the editor's Undo. Use DigitalStudio's usual save workflow for the form.

The right-click integration adds a **DigitalStudio AI** submenu to the embedded IntelliJ editor’s registered action group. The existing editor actions are included when the plugin needs to build the popup. For browser editors such as Monaco, use the panel to load the open file or choose a saved file. Save browser edits before loading the whole file. For unsaved code, select it in the browser editor, copy it, then use **Paste code**. The panel uses the open tab as the language hint for pasted code. Monaco controls its own right-click menu. Suggestions for pasted text and files loaded without an IntelliJ text editor appear in **Response** for manual use. `Ctrl+Alt+I` gives the AI action priority inside embedded IntelliJ editors. In Source, the default keymap also assigns it to Auto-Indent Lines. To invoke **Suggest Improvement** there, use the **Tools** menu or configure another binding in **Settings → Keymap**.

The plugin processes one file, script, or selection per request, up to 120,000 Java characters for files and 24,000 for scripts or fragments. Profile metadata is persisted; API keys use the IDE PasswordSafe policy.

To build from source on Windows, extract the ZIP and run `Build-Assistant.bat` from the extracted source directory. You can also run `.\Build-Assistant.ps1` from the extracted source directory with a JDK that supports `--release 8` available on PATH. The script uses `D:\DigitalStudio\lib` by default. Pass `-DigitalStudioHome` to use another installation path. The result is `build\DigitalStudio-AI.jar`.

## Historical changes (0.8.0–0.8.5)

Streaming descriptions below refer to older releases only.

### 0.8.0 additions

- Select or add a named profile; explicitly click Save profile to persist URL, model and streaming preference. PasswordSafe credentials are scoped to profile ID and URL; persistence depends on the IDE password storage policy.
- Test Connection / Load Models performs GET /models and lets you select a returned model. A provider without /models may still support chat.
- Streaming supports OpenAI-style SSE; uncheck Streaming for providers that require non-streaming. Stop interrupts the local request and disables application of incomplete edits. Server-side generation may continue.
- History keeps up to 20 completed responses in panel memory; loading an entry restores text and instruction for manual re-send, never a stale editor replacement target.
- Use Project Rules is opt-in. The root .digitalstudio-ai.md is read as UTF-8 (32 KiB maximum), included in offline preview and disclosed in external request confirmation. Do not put secrets in this file.
- Open in Browser (HTML) produces a local, escaped RTL report with LTR fenced code blocks. It uses basic heading and code-block formatting, not a full Markdown engine. Temporary reports may remain if the IDE crashes.

## 0.8.1 stability and security update

- Loading another selection or file immediately cancels and detaches the old request. Stale streaming, preview and completion callbacks cannot update the new request. Stop retains the displayed partial text; the provider may continue processing remotely.
- Changing the API URL clears the key field, even when changing back; re-enter the intended key. Saving a changed URL writes the new credential before removing the old entry. A failed cleanup produces a warning. Delete Profile confirms removal and removes the credential before deleting metadata; the last profile cannot be deleted. Credential mutations are serialized across panels. PasswordSafe behavior still depends on IDE policy and availability.
- Both streaming and non-streaming replies require explicit `finish_reason: stop` for a replacement. `[DONE]` alone is not sufficient. Incomplete text is displayed with a warning and cannot be applied, including when a provider omits the finish reason. Chat and Code Review preserve token-limited text. For compatibility, disable Streaming if your provider does not implement SSE.
- Replacement JSON must contain exactly one string property `replacement`, with no duplicate/extra fields or trailing content. Empty replacements are rejected. The selected document and request must remain current when Apply is clicked. This is structural validation, not a proof of Groovy correctness.
- Project rules are read off the Swing EDT for both requests and preview; the confirmation discloses possible inclusion before the file is read. Reading errors prevent sending. Rules are UTF-8, max 32 KiB, and must be regular files, not links.
- HTML line endings are normalized. Local temporary reports are scheduled for deletion after 30 minutes and on normal JVM exit; failed exports are cleaned immediately where possible. Files may remain after a crash or deletion failure; save a separate copy if needed.
- Double-click `Build-Assistant.bat` in the extracted source directory. The old JAR is removed before compilation and the new JAR is published only after packaging and archive validation. Output remains `build\DigitalStudio-AI.jar`.
- Optional regression tests (no external API calls): `.\Build-Assistant.ps1 -RunTests` or `Build-Assistant.bat "D:\DigitalStudio" --test`. Test classes are not included in the plugin JAR.

## Validation status

This redesign compiles for Java 8 against IntelliJ Community build `IC-171.3780.107`. JAR packaging and JSON-only requests were checked locally. Use the DigitalStudio installation on Windows to verify the toolbar, splitter, profile and URL changes, then open a native diff, apply a replacement and undo it in the editor.

The supplied source snapshot omits the original regression test files. Run the build without `--test` unless you have restored the `tests` directory. VALIDATION.md records the checks for the previous 0.8.7 baseline.

## 0.8.2 provider compatibility

Completion reasons `stop` and `length` are now case-insensitive in both streaming and non-streaming results. Missing or unknown reasons still cannot authorize replacement. All 0.8.1 safeguards remain unchanged.

## Author

**Reza Tehrani**
- GitHub: [SeyyedRezaTehrani](https://github.com/SeyyedRezaTehrani)
- Email: [rezatehrani72@gmail.com](mailto:rezatehrani72@gmail.com)

## 0.8.3 diagnostic build
Enable SSE diagnostics in the panel, reproduce the error, and open the diagnostics folder. Logs contain structural metadata only, not request text, URLs, credentials or response text. Logging is off by default and each request has its own log (512 KiB cap). Delete logs manually when no longer needed. The strict SSE parser is intentionally unchanged to reproduce the failure.

## 0.8.4 diagnostic retention
Logs keep the first 128 KiB and a bounded rolling tail within 512 KiB. The tail is written when the request closes normally or with an error. Reproduce the issue and wait for the request to finish or stop before sharing the log. A crash may lose buffered tail data. The strict SSE parser remains unchanged.

## 0.8.5 streaming compatibility

Accepts empty trailing terminal choices with matching (or absent/null) finish reason, including usage metadata. Additional content, unexpected role, nonzero choice index, tool/function/reasoning fields and conflicting finish reasons remain rejected. The original terminal reason is retained. Diagnostics are unchanged apart from the acceptance marker.

## 0.8.6 JSON-only

All chat requests send `stream: false` and accept JSON only. The Streaming checkbox and profile preference are removed. Stop, background requests, Diff, Apply, history and opt-in request diagnostics remain. The full response is displayed after receipt; canceled requests do not provide partial streamed text. Old diagnostic files remain untouched.

## 0.8.7 Unified Send & Diff

All requests remain JSON-only. The five edit modes open native Diff automatically for a complete, valid, changed replacement and a current writable target (unless Open diff when ready is unchecked). Pasted/manual-only code returns text. Review and Chat never modify code. Apply always requires user confirmation; a declined dialog leaves Review diff available.

Opt-in request diagnostics now record release, random request ID, mode, response length/completion, replacement validation, skipped reasons, diff creation/visibility/closure, and apply outcome. A later manual Review diff creates a separate request log with the same request ID. No prompt, code, replacement, API key, URL or raw exception message is logged. File creation failures do not block requests. Diagnostic writes are bounded but use local synchronous file I/O.
