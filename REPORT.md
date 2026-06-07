# RaybanHermes — Technical Report

## Thesis
VisionClaw demonstrated Ray-Ban glasses → Gemini Live → OpenClaw. We asked: *why only one model?* RaybanHermes is a **model-agnostic realtime runtime for smart glasses** — the same glasses, hot-swappable "brains," and a pluggable agent layer.

## Architecture
**I/O layer (native, unavoidable).** The Meta DAT SDK provides camera frames; the glasses act as a Bluetooth audio device (5-mic array in, open-ear speakers out), brokered by the Meta AI app. There is no web/browser API for the glasses, so a thin Android client is mandatory — but it's the *only* native part.

**Brain layer (the framework).** A single Kotlin `RealtimeBackend` interface (`connect`, `sendAudio`, `sendVideoFrame`, `sendToolResponse`, streamed-audio + tool-call callbacks). Implementations:
- `GeminiLiveService` — Gemini Live (2.5 native-audio / 3.1), continuous ~1 fps video frames over the same socket.
- `OpenAIRealtimeService` — the OpenAI Realtime protocol, serving **both GPT Realtime 2/mini and Grok** (identical protocol, different base URL + key). Vision via discrete image snapshots injected on demand.

A model catalog (`REALTIME_MODELS`) drives runtime selection and per-provider voice lists; the active brain is rebuilt on each session start.

**Agent layer.** The realtime model is given an `execute` tool. Tool calls are routed over HTTP (OpenAI-compatible `/v1/chat/completions`) to a self-hosted **Hermes** agent; its reply is spoken back. `look` (snapshot vision) and `end_session` (auto hang-up) are handled locally on-device.

## Key insight
Gemini Live treats video as a first-class continuous stream (cheap per second, context-compressed); OpenAI/Grok Realtime take discrete image snapshots you control. The `RealtimeBackend` abstraction hides this difference so either approach runs on the same glasses with the same UI.

## What works (verified)
On a real Android phone + Ray-Ban glasses: live first-person vision, real-time voice with barge-in, runtime model + voice switching across all five models, and agent delegation to a self-hosted Hermes (round-trip verified). Phone-camera mode works identically without glasses.

## Challenges & solutions
- **DAT registration** is developer-mode-only and deep-links through the Meta AI app — the opaque "Error opening link" is simply Developer Mode being off.
- **Self-hosted Hermes** was localhost-bound + token-gated; we exposed it (bind `0.0.0.0`, firewall, token) and wired the key client-side.
- **Tool refusals** — the model treated a tool literally named `execute` as "run code on the device"; clarifying the prompt (delegate to a remote agent, never claim success without calling the tool) fixed delegation.
- Gemini audio+video sessions cap at ~2 minutes.

## Future work
Push-to-talk / wake word; non-blocking long-running tool calls with spoken progress check-ins; on-lens HUD for the Ray-Ban Display; an iOS client sharing the same backend.

## Stack
Kotlin · Jetpack Compose · Meta Wearables Device Access Toolkit (DAT) · OkHttp WebSockets · OpenAI Realtime (gpt-realtime-2 / mini) · Gemini Live API (2.5 / 3.1) · xAI Grok · Hermes agent (self-hosted, OpenAI-compatible).
