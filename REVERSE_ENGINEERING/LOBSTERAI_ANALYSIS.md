# LobsterAI Repository Analysis

## 1. Overview & Architecture
LobsterAI (https://github.com/netease-youdao/LobsterAI) is an advanced multi-agent framework developed by NetEase Youdao, emphasizing structured task planning, parallel agent collaboration, and robust tool execution workflows.

## 2. Core Modules & Directory Structure
- `orchestrator/`: Central task planner and dispatcher.
- `agents/`: Specialized worker agents (Research, Writing, Coding).
- `memory/`: Shared blackboard memory across agents.

## 3. Key Algorithms & Internal Workflows
- **Hierarchical Planning**: Breaks down complex user requests into directed acyclic graphs (DAG) of sub-tasks assigned to specialized worker agents with result verification.

## 4. Porting Assessment for Android
- **Directly Reusable Concepts**: Multi-agent task graph decomposition, state synchronization, agent communication protocols.
- **Android Adaptation**: Implement lightweight agent dispatchers in Kotlin running on background Coroutines managed by WorkManager or ViewModel scopes.
