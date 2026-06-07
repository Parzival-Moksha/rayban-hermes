# RaybanHermes 🕶️⚕️

Turn Meta Ray-Ban smart glasses into a hands-free, **model-agnostic** real-time AI assistant: see through the glasses, talk to it naturally, and let it delegate real-world tasks to an agent — all hands-free.

Built for **START Hack Vienna 2026** — the HOIV / Proximata *"Ray-Ban Meta × VisionClaw"* track.

## What it does
- **Live vision + voice** — streams the glasses (or phone) camera + mic to a realtime speech-to-speech model and talks back through the glasses' open-ear speakers. Barge-in supported (talk over it to interrupt).
- **Swappable brains** (the framework) — choose the realtime model at runtime, all behind one `RealtimeBackend` interface, with voices filtered per provider:
  - **Gemini Live 2.5 / 3.1** — native continuous video
  - **GPT Realtime 2 / mini** — OpenAI Realtime
  - **Grok** — OpenAI-compatible (URL swap)
- **Agent delegation** — an `execute` tool hands tasks to a **Hermes** agent (OpenAI-compatible endpoint) for web search, live info, and actions, spoken back hands-free.
- **Tools** — `look` (on-demand snapshot vision), `end_session` ("goodbye" → auto hang-up).

## Architecture (short)
```
Ray-Ban glasses ──BT (Meta DAT SDK + Meta AI app)──▶ Android app ──WebSocket──▶ realtime model
                                                          │ execute tool
                                                          └──HTTP──▶ Hermes agent
```
The glasses are an I/O device (no web API), so a thin native Android client is required. Everything intelligent is a swappable cloud/self-hosted brain + agent. See [REPORT.md](REPORT.md).

Built on Meta's Wearables Device Access Toolkit (DAT) `CameraAccess` sample.

## Build & run
1. Open `android/` in **Android Studio**.
2. Copy `Secrets.kt.example` → `Secrets.kt` (same folder) and fill in your keys (OpenAI and/or Gemini required; Grok + Hermes optional).
3. The DAT SDK ships via GitHub Packages — add a classic PAT with `read:packages` to `android/local.properties` as `github_token=...`.
4. On your Android phone: install the **Meta AI app**, pair the glasses, enable **Developer Mode** (Meta AI → Settings → App version → tap 5×).
5. Run on the phone. Use **Start on Phone** (no glasses needed) or **Connect my glasses → Start Streaming**, then tap the **AI** button. Switch model/voice in ⚙️ Settings.

## License
MIT — see [LICENSE](LICENSE).
