# Conzyx Repository Reverse-Engineering Analysis

## 1. Overview & Identity
- **Repository**: `https://github.com/sunmughan/Conzyx`
- **Author**: Sunmughan Swamy
- **License**: MIT License
- **Platform & Stack**: Android-native AI Mobile IDE & engineering workstation written in **Kotlin**, **Jetpack Compose**, and Gradle (coroutines/flows + pure-JVM unit tests).
- **Application ID Pattern**: `com.codeair.mhe` (ships in Online on-demand runtime edition and Offline bundled toolchain edition).

## 2. Reverse-Engineered Architecture & Core Source Modules
| Module / Source File (Conzyx) | Responsibility | Key Pattern |
|---|---|---|
| `workspace/SafeFileOps.kt` | Atomic, crash-safe file writes and modifications inside the project workspace. | Staging temp-file + atomic rename + `OperationResult` honesty contract. |
| `workspace/GlobalSearchEngine.kt` | Fast workspace-wide text and regex search (plus replace). | Line-indexed regex matching with bounded snippets and safe edits. |
| `workspace/FileOperationsController.kt` | Workspace directory CRUD, multi-tab lifecycle, pinned tabs, and state recovery. | Transaction-safe file operations preventing data loss on Android process death. |
| `ui/CodeEditorScreen.kt` | Mobile code editor with multi-tab bar, touch-optimized coding toolbar, and universal command palette. | Persistent tab state + bracket/comment/indent toolbar helpers. |
| `runtime/WorkspaceSemanticIndex.kt` | Parses source files to index classes, functions, imports, and symbols. | Lightweight local-first AST/symbol extraction supporting editor outlines and AI context. |
| `context/RankedContextPipeline.kt` | Ranks indexed snippets and symbols by relevance before sending prompts to AI models. | Relevance scoring pipeline reducing token cost and improving patch accuracy. |
| `lsp/LspManager.kt` | Language Server Protocol client integration for intelligent code navigation. | Decoupled protocol bridge keeping UI responsive. |
| `runtime/TerminalSessionController.kt` & `RuntimeExecutionService.kt` | Rootless Linux userspace (Ubuntu 20.04 ARM64 via PRoot) + real-time **dangerous command interception**. | Blocks destructive patterns (`rm -rf /`, fork bombs, disk wipes) before execution. |
| `agent/AgentChatController.kt` | Autonomous AI coding chat & multi-agent engineering teams. | Multi-provider AI gateway + budget checks prior to job dispatch. |
| `github/GitHubWorkflowEngine.kt` | Issue triage, branch/PR flows, workflow dispatch, and CI run status polling. | Verified real GitHub API/CLI integration with per-job cost estimates and 30-day caps. |

```text
[Conzyx Compose UI: CodeEditorScreen + Command Palette]
          │
          ├──► FileOperationsController ──► SafeFileOps (Atomic Staging)
          ├──► GlobalSearchEngine (Literal / Regex Search & Replace)
          ├──► WorkspaceSemanticIndex ──► RankedContextPipeline ──► AgentChatController
          ├──► TerminalSessionController ──► DangerousCommandGuard ──► PRoot / Sandboxed Shell
          └──► GitHubWorkflowEngine ──► GitHub REST / Actions Status + Cost/Budget Guard
```

## 3. IRONMAN Native Android Adaptation
| Conzyx Capability | IRONMAN Implementation | Notes |
|---|---|---|
| `SafeFileOps` + `OperationResult` | `com.example.ide.SafeFileOps` & `OperationResult` | Atomic temp-file write + rename + path-traversal blocking. |
| `GlobalSearchEngine` | `com.example.ide.GlobalSearchEngine` | Literal & regex workspace search + atomic Replace All. |
| `WorkspaceSemanticIndex` & `RankedContextPipeline` | `com.example.ide.WorkspaceSemanticIndex` & `RankedContextPipeline` | Extracts symbols across Kotlin/Java/Python/JS/TS/MD/JSON and injects top-ranked context into Gemini AI coding prompts. |
| `DangerousCommandGuard` | `com.example.ide.DangerousCommandGuard` | Real-time safety engine returning `ALLOW` / `WARN` / `BLOCK` on shell commands before execution. |
| `CodeEditorScreen` + Touch Toolbar + Command Palette | `com.example.ui.screens.ConzyxIdeScreen` | Multi-tab JetBrains Mono editor, pin/close tabs, coding symbol bar, Command Palette modal, and inline AI Explain/Refactor copilot. |
| `TerminalSessionController` | Sandboxed workspace shell inside `ConzyxIdeScreen` | Executes real workspace commands (`ls`, `cat`, `touch`, `rm`, `grep`, `find`, `budget`, etc.) guarded by `DangerousCommandGuard`. **Honest boundary**: full PRoot Ubuntu ARM64 rootfs binary tarball is not bundled inside this lightweight APK. |
| `GitHubWorkflowEngine` + Budget Controls | `com.example.ide.GitHubWorkflowClient` & `CostBudgetGuard` | Real OkHttp lookup of `GET /repos/{owner}/{repo}/actions/runs` + browser repo launch + rolling 30-day AI cost budget meter. |

## 4. Security & Integrity Principles Preserved
- **MIT License Respect**: Independent clean-room Kotlin implementation inspired by Conzyx's documented architecture.
- **Honesty Contract**: Every file, search, command, and GitHub API operation returns verified `OperationResult` success/failure states—never mocked results.
- **Zero Broad Storage Permissions**: Imports files exclusively via Android's `OpenDocument` SAF picker inside app-private workspace storage.
- **Safety First**: Dangerous shell commands are intercepted before running; API keys remain strictly encrypted in Android Keystore (`SecureKeyVault`).
