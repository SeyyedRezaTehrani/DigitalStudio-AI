<div align="center">
  <img src="docs/media/brain.png" alt="DigitalStudio AI Logo" width="56" height="56" />
  <h1>DigitalStudio AI</h1>
  <p><b>AI Coding Assistant for Huawei DigitalStudio (Java 8 / Groovy / XML)</b></p>
  <p>
    <img src="https://img.shields.io/badge/Version-0.8.7-13C7F3?style=flat-square" alt="Version 0.8.7" />
    <img src="https://img.shields.io/badge/IDE-IC--171.3780.107-0086C9?style=flat-square" alt="IDE IC-171.3780.107" />
    <img src="https://img.shields.io/badge/Java-8-009EFF?style=flat-square" alt="Java 8" />
    <img src="https://img.shields.io/badge/Transport-JSON--only-6e7781?style=flat-square" alt="JSON-only" />
    <img src="https://img.shields.io/badge/API-OpenAI--Compatible-2EA44F?style=flat-square" alt="OpenAI-Compatible" />
  </p>
</div>

---

## Overview

**DigitalStudio AI** brings OpenAI-compatible LLMs (local Ollama, internal gateways, or cloud providers) directly into **Huawei DigitalStudio** with native side-by-side **Diff** review, single-command IDE **Undo**, embedded Groovy/CDATA script support, Persian **Code Review** with RTL HTML export, and strict security safeguards.

![DigitalStudio AI Panel Overview](docs/media/panel-overview.png)

## 🎬 Feature Demos

Illustrated workflows with sample responses. [Download the interactive HTML demo](docs/DigitalStudio-AI.html) and open it locally to explore the controls.

### 1. Unified Send, 5 Edit Modes, Native Diff, Apply & Undo
![Unified Send and Native Diff Demo](docs/media/diff-apply-demo.gif)

### 2. Persian Code Review & RTL HTML Report Export
![Persian Code Review and RTL HTML Export](docs/media/code-review-html.gif)

### 3. Embedded Script Editor, XML CDATA & Right-Click Submenu
![Embedded Script and XML CDATA Demo](docs/media/embedded-script-demo.gif)

### 4. Load ▾ Menu, Monaco/Web Editor Paste & Offline Prompt Preview
![Load Menu and Offline Prompt Preview Demo](docs/media/load-preview-demo.gif)

### 5. Profiles, Settings Dialog, `/models` Discovery & PasswordSafe
![Settings Dialog and Profiles Demo](docs/media/settings-profiles-demo.gif)

### 6. Stop Control, Session History, Project Rules & Diagnostics
![Stop Control, History and Diagnostics Demo](docs/media/safety-diagnostics-demo.gif)

### 7. Five edit modes in Groovy

![Five edit modes in Groovy](docs/media/edit-modes.gif)

### 8. Instruction, Code, Response and Chat

![Instruction, Code, Response and Chat](docs/media/workspace.gif)

### 9. Source, project tree and saved files

![Source, project tree and saved files](docs/media/file-scope.gif)

### 10. Manual diff, cancel, apply and Undo

![Manual diff, cancel, apply and Undo](docs/media/apply-undo.gif)

### 11. Profile lifecycle and credential storage

![Profile lifecycle and credential storage](docs/media/profiles.gif)

### 12. Validation and recovery

![Validation and recovery](docs/media/guards.gif)

### 13. Project rules, diagnostics and history

![Project rules, diagnostics and history](docs/media/diagnostics.gif)

## Quick Start

1. Download the release JAR or build from source on Windows by running `Build-Assistant.bat` or `.\Build-Assistant.ps1 -DigitalStudioHome "D:\DigitalStudio"` (outputs `build\DigitalStudio-AI.jar`).
2. In Huawei DigitalStudio, open **Settings → Plugins → Install plugin from disk…**, select `DigitalStudio-AI.jar`, and restart.
3. Open the **DigitalStudio AI** tool window on the right sidebar stripe and click **Settings** (gear icon) or the profile/model button.
4. Configure your OpenAI-compatible **API Base URL**, **Model ID**, and optional **API Key**, then click **Save profile**.
5. Select code in any editor, press `Ctrl+Alt+A` (or use **Load ▾** in the panel), choose a mode, and press `Ctrl+Enter`.

## Modes

| Mode | Purpose & Behavior |
| --- | --- |
| **Smart Improve** *(default)* | Smallest high-confidence substantive improvement; suppresses whitespace-only diffs. |
| **Format** | Adjusts spacing, indentation, and line wrapping while preserving all tokens and comments. |
| **Refactor** | Simplifies control flow, clarifies local names, and removes duplication with identical behavior. |
| **Optimize** | Reduces repeated computation or allocation while preserving precision and service call semantics. |
| **Fix Bugs** | Fixes demonstrated defects (nulls, boundaries, arithmetic) with clear expected behavior. |
| **Code Review** | Severity-ordered findings, failure examples, and tests (Persian by default) with RTL **HTML** export; never modifies code. |
| **Chat / Ask AI** | Free-form Q&A with optional loaded code context; text-only, never modifies editor files. |

## Shortcuts & Entry Points

| Shortcut / Location | Action |
| --- | --- |
| `Ctrl+Alt+A` | Send selection to DigitalStudio AI panel (Source & Embedded editors) |
| `Ctrl+Alt+Shift+A` | Send whole embedded script document to DigitalStudio AI panel |
| `Ctrl+Alt+I` | Suggest improvement immediately (prioritized inside embedded editors) |
| `Ctrl+Enter` | Send instruction to model (inside the panel's **Instruction** box) |
| **Source / Project Tree / Editor Tab** | Right-click → *Send Selection* or *Send Whole File to DigitalStudio AI* |
| **Embedded Script Editor** | Right-click → **DigitalStudio AI** submenu (*Send Selection*, *Send Whole Script*, *Suggest Improvement*) |
| **DigitalStudio AI Panel** | **Load ▾** → *Load Open Tab*, *Choose File…*, *Paste Code*, *Preview Prompt (Offline)* |

## Privacy, Validation & Safety

- **Explicit Scope:** Only the explicitly loaded selection, embedded script (up to 24,000 chars), or file (up to 120,000 chars) is sent.
- **External Confirmation:** Non-localhost endpoints always prompt for explicit user confirmation before sending.
- **Strict JSON Replacement:** Editor edits require explicit `finish_reason: stop` and a strict single-property `{"replacement": "..."}` JSON object; stale or read-only documents are rejected.
- **PasswordSafe Storage:** API keys use IntelliJ `PasswordSafe` scoped per profile ID & URL, and clear automatically if the URL changes.
- **Opt-in Project Rules:** Reads root `.digitalstudio-ai.md` off the Swing EDT (UTF-8, regular file, max 32 KiB; see [`examples/.digitalstudio-ai.md`](examples/.digitalstudio-ai.md)).
- **Structural Diagnostics:** Opt-in logs under `~/.digitalstudio-ai/diagnostics` (512 KiB head+tail cap) record structural workflow events only—never code, prompts, URLs, or API keys.

<details>
<summary><b>Version History (0.8.0 – 0.8.7)</b></summary>

- **0.8.7 — Unified Send, Diff & Native UI:** 5-icon native toolbar + `Load ▾` menu, `Copy`/`HTML` response header actions, dedicated `Settings` dialog, 7 modes including `Chat / Ask AI`, automatic native Diff, and opt-in request-to-apply diagnostics.
- **0.8.6 — JSON-only Transport:** Switched all requests to `stream: false` JSON-only mode while retaining Stop control, history, Diff, and diagnostics.
- **0.8.5 — Streaming Compatibility:** Accepted empty trailing terminal metadata while rejecting unexpected content or conflicting finish reasons.
- **0.8.4 — Diagnostic Retention:** Bounded 128 KiB head and rolling tail retention within 512 KiB cap.
- **0.8.3 — Diagnostic Build:** Added opt-in structural logging with zero source code, prompts, URLs, or credentials logged.
- **0.8.2 — Provider Compatibility:** Case-insensitive handling of `stop` and `length` finish reasons.
- **0.8.1 — Stability & Security:** Auto-cancel in-flight requests on new selection, Delete Profile, PasswordSafe cleanup on URL change, off-EDT project rules reading, and strict JSON replacement validation.
- **0.8.0 — Initial Feature Suite:** Named profiles, PasswordSafe storage, `/models` connection test, Stop control, History, Project Rules, and RTL HTML export.

</details>

---

## Author

**Reza Tehrani**
- GitHub: [SeyyedRezaTehrani](https://github.com/SeyyedRezaTehrani)
- Email: [rezatehrani72@gmail.com](mailto:rezatehrani72@gmail.com)
