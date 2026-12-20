# Security Architecture

1. **API Key Protection**: Secrets stored securely via Android Keystore and encrypted preferences. Never logged or exposed.
2. **Permission Boundaries**: Explicit user consent requested for dangerous permissions (Microphone, Camera, Accessibility Service, Screen Projection).
3. **Sensitive Action Verification**: Mandatory user confirmation prompts before executing critical device or system actions.
4. **Emergency Stop**: Global kill switch to instantly halt any active agent task or automation sequence.
