# Nova V2 performance design

## Understanding and scope

- Nova V2 is a separate performance-focused branch of NovaClient 1.8.9.
- The target system is an i5-14450HX and RTX 5050, with 2–3 GB allocated to Minecraft.
- The acceptance target is an average of at least 1000 FPS in the same crowded PvP scene at FHD, render distance 12, and no shaders, for both 16x and 32x resource packs.
- Authentication and gameplay behavior are explicit non-goals.
- No Badlion source code or assets are copied; optimizations are independently implemented from general performance principles.
- Runtime acceptance must be measured on the target machine; source changes and a successful build do not prove the FPS target.

## Measurement plan

Use the same scene and settings for all runs. Warm up for 30 seconds, then measure for 60 seconds; repeat three times for each resource pack. Record average FPS, frame-time lows, CPU/GPU usage, and RAM usage. Enable the FPS HUD's rolling average as a live check, but score the exact 60-second measurement interval separately so warm-up frames do not leak into the result. Do not claim acceptance unless both packs pass and the client remains stable.

## Implementation approach

- Add a low-allocation rolling 60-second average based on game-loop frame durations.
- Avoid recounting every active particle for every particle insertion; reconcile the cached count once per particle update and use the affected list's size delta between updates.
- Reuse read-only module views and a fixed-size scoreboard buffer to reduce per-frame allocations.
- Profile entity and tile-entity culling before changing their behavior. Preserve player visibility and PvP presentation.
- Give V2 a distinct artifact name so it cannot overwrite the original release.

## Decision log

| Decision | Alternatives considered | Reason |
| --- | --- | --- |
| Measure first and optimize narrow hotspots | Broad render rewrite or visual reductions | Reduces regression risk and keeps PvP presentation intact. |
| Keep auth and gameplay unchanged | Offline identity or gameplay modifications | Explicitly outside the performance-only scope. |
| Keep the 260 frame-limit setting | Change it based on the numeric value alone | Minecraft 1.8.9 uses 260 as the maximum/unlimited sentinel; verified from the local 1.8.9 bytecode. |
| Require target-machine runtime measurements | Treat source review/build as proof | FPS depends on the real scene, client setup, GPU driver, and resource pack. |
