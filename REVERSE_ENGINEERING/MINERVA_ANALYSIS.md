# Minerva Repository Analysis

## 1. Overview & Architecture
Minerva (https://github.com/kidandcat/minerva) is an AI agent system focusing on memory retrieval, context augmentation, and dynamic knowledge synthesis.

## 2. Core Modules & Directory Structure
- `memory/`: Vector embedding storage and semantic retrieval engine.
- `retrieval/`: RAG pipelines and context ranking algorithms.
- `agents/`: Conversational agent wrappers.

## 3. Key Algorithms & Internal Workflows
- **Semantic Memory Indexing**: Chunks conversation history and user notes, computes embeddings, and retrieves relevant context prior to LLM inference.

## 4. Porting Assessment for Android
- **Directly Reusable Concepts**: RAG memory architecture, preference weighting.
- **Android Adaptation**: Implement local embedding cache and Room database storage with local FTS (Full-Text Search) and vector indexing for fast offline recall.
