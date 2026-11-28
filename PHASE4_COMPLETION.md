# PHASE4_COMPLETION.md — Auto-complete the converted packs with the textures that 1.8 never had

> Add this file to the workspace folder next to `PLAN_FINAL.md`. It ADDS tasks C11–C14 and **overrides the "Out of scope: drawing new textures" line of PLAN_FINAL.md for Phase 4 only**. Everything else in PLAN_FINAL.md still applies.
>
> **Run Phase 4 only after** (1) the `pack.mcmeta` problem is solved and the pilot packs show as compatible in game, and (2) you replied "PILOT PASSED". Test it first on `meow`, then on the other packs.

---

## 1. What this phase does

The converted packs only contain what the original 1.8 pack painted (for example Meow has about 195 block and 85 item textures). Everything that appeared after 1.8 — new woods, deepslate, copper, netherite gear, new items — falls back to vanilla and looks out of place.

Phase 4 **generates the missing textures automatically** in the style of each pack, using only deterministic Python (Pillow, NumPy). No external image generator is used, so results are reproducible and nothing is invented from nowhere: every new texture is the **vanilla 1.21.11 texture re-graded** with the pack's own look.

**Output per pack (two zips, originals untouched)**
- `out/<Name>_Extras_1.21.11.zip` — only the generated files. Put it **below** the main pack in the pack list.
- `out/<Name>_Complete_1.21.11.zip` — converted pack + generated files merged. Generated files **never overwrite** a converted file.

**Forge:** both zips are plain resource packs, identical for Vanilla, Forge, NeoForge and Fabric. Nothing in them is loader-specific. The only loader-dependent part is the `optifine/` folder (sky, CTM, random mobs), which needs a mod that reads it; that is unchanged from the previous phases.

**Mod textures (optional later):** textures of other mods live under `assets/<modid>/`. They are NOT part of this phase. If you want a pack to restyle a Forge mod, give Antigravity that mod's jar and ask for a separate task (see section 7).

---

## 2. Scope rules

| Generate | Do NOT generate (leave vanilla) |
|---|---|
| `textures/block/**` | mob entity textures (except armor) |
| `textures/item/**` | GUI sprites, fonts, particles, paintings |
| armor `entity/equipment/**` for materials that have a reference pair | `optifine/**` (sky, CTM, lightmaps) |
| `.png.mcmeta` for animated textures (copied from vanilla) | models, sounds, language files |

A texture is generated only if the pack has no converted file for it and the vanilla jar has one. If no suitable reference pair exists, skip it and list it.

---

## 3. Method: "re-grade vanilla with the pack's style"

For every texture T that vanilla has and the pack lacks:

1. **Find reference pairs.** A pair is `(V, P)` where V is the vanilla 1.21.11 texture and P is the pack's converted texture at the same path. Exclude animated, tinted (grass, leaves, water, foliage) and translucent textures.
2. **Choose pairs for T** (up to 5): same folder (`block` or `item`), highest overlap of name tokens (`planks`, `log`, `door`, `sword`, `pickaxe`, `ore`, `terracotta`, `wool`, `glass`, `stone`, `helmet`…); fall back to all pairs of the folder.
3. **Measure the pack's style** in Lab color space, averaged over the chosen pairs: lightness shift `dL = mean(P.L) - mean(V.L)`, contrast ratio `kL = std(P.L) / std(V.L)`, chroma ratio `kC = mean chroma(P) / mean chroma(V)`, and the median number of unique colors `N` in the pack's textures of that family.
4. **Apply to T, keeping its hue:**
   `L' = mT.L + (L - mT.L) * kL + dL`
   `a' = a * kC`, `b' = b * kC`
   Clamp to the valid range, convert back to RGB, **preserve alpha exactly**.
5. **Quantize** to about `N` colors (median-cut) so the result has the pack's flat or detailed look.
6. **Resolution:** if the pack is 32x or higher, upscale T by an integer factor with nearest-neighbor before step 3. Never resample smoothly.
7. **Animated vanilla textures:** copy the `.png.mcmeta`, process the whole strip as one image; if the strip is not square-frames compatible, skip and list it.

Because the hue of T is kept, cherry planks stay pinkish, copper stays orange, netherite stays dark — only the pack's lightness, contrast, saturation and color count change.

---

## 4. Tasks (append to PLAN_FINAL.md Part D)

### C11 — Gap analysis

```
TASK C11. For each pack in scope:
1. Read work/vanilla_manifest.json and the converted pack in work/<slug>/final/
   (or out/<Name>_1.21.11.zip).
2. Write reports/<slug>_gap.csv with every vanilla texture path that the pack does
   not contain, plus: category (block|item|armor|other), animated yes/no, tinted
   yes/no, translucent yes/no, action (GENERATE|SKIP) and the reason.
3. Apply the scope rules of PHASE4_COMPLETION.md section 2. Do not hard-code lists
   of new blocks/items: derive everything from the manifest.
4. Print counts per category and action.
```

### C12 — Style pairs and style stats

```
TASK C12. For each pack in scope:
1. Build reports/<slug>_pairs.csv: every (vanilla path, pack path) pair of
   converted textures whose path exists in the manifest. Exclude animated, tinted
   and translucent textures.
2. For each GENERATE target in reports/<slug>_gap.csv choose up to 5 reference
   pairs (same folder, best name-token overlap, else all pairs of the folder).
3. Compute dL, kL, kC and N in Lab color space as in PHASE4_COMPLETION.md section 3.
   Save them in work/<slug>/style_stats.json per target and per family.
4. Targets with fewer than 2 usable pairs: mark SKIP (reason: no reference) and
   keep vanilla.
```

### C13 — Generate

```
TASK C13. For each GENERATE target of each pack in scope:
1. Load the vanilla texture from work/vanilla/ (never from memory).
2. Apply steps 4-7 of PHASE4_COMPLETION.md section 3 with the stats from C12. Use
   scripts/generate_extras.py with Pillow and NumPy only. No external image model,
   no network access.
3. Save under work/<slug>/extras/assets/minecraft/textures/... using exactly the
   vanilla path. Copy the vanilla .png.mcmeta when the texture is animated.
4. Log every file to reports/<slug>_generated.csv (path, reference pairs used,
   dL, kL, kC, N).
5. Never touch the converted files.
```

### C14 — Package and review sheet

```
TASK C14. For each pack in scope:
1. out/<Name>_Extras_1.21.11.zip: pack.mcmeta (same as the main pack) +
   generated files only.
2. out/<Name>_Complete_1.21.11.zip: converted pack + generated files; if a path
   exists in both, keep the CONVERTED file.
3. reports/<slug>_extras_contact_sheet.png: grid of up to 120 samples, each row =
   vanilla texture | generated texture | nearest reference pack texture, each
   upscaled x8 with nearest-neighbor, labeled by file name. Create several sheets
   if needed.
4. QA: every generated path exists in the manifest; every PNG opens; sizes equal
   the vanilla size times an integer factor; alpha channel identical to vanilla
   (before upscaling); no converted file overwritten; pack.mcmeta valid.
5. Append to reports/qa_<slug>.md: generated count, skipped (no reference) count,
   and the path of the contact sheets.
6. STOP. Print the zip paths and the sheet paths; wait for my review.
```

---

## 5. Message to send to Antigravity

> Send after "PILOT PASSED" and after the `pack.mcmeta` issue is solved. Do the pilot pack first.

```
Read PLAN_FINAL.md and PHASE4_COMPLETION.md. PHASE 4 overrides the "do not draw
new textures" line of PLAN_FINAL.md for this phase only.

PHASE 4 - COMPLETION, step 1. Scope: ONLY "meow". Run C11, C12, C13, C14 in order
without waiting between tasks; log each task in reports/STATUS.md. Do not touch
the other packs. Do not modify out/Meow_1.21.11.zip.
When C14 is done, STOP and print: the two new zip paths, the number of generated
and skipped textures, and the paths of the contact sheets. Wait for my review.
```

After you review `Meow_Complete_1.21.11.zip` in game and the contact sheets, send:

```
PHASE 4 STEP 1 PASSED. Run C11-C14 for the remaining packs, one pack at a time,
smallest first, logging each pack in reports/STATUS.md. Skip miku_sky (sky only).
STOP at the end and print every new zip and sheet path.
```

---

## 6. Honest limits

- The result is a **re-graded vanilla texture**, not hand-drawn pixel art. It matches the pack's lightness, contrast, saturation and color count, but not its drawing style (patterns, outlines). Expect "close enough to blend", not "as if the original author painted it".
- Packs with a very distinct look (heavy outlines, patterned textures) will blend less well.
- Textures that depend on 3D layout (mobs, GUI, particles, paintings) are intentionally left vanilla.
- Check the contact sheets before using the Complete packs. Any texture you dislike can be deleted from the Extras zip without affecting the rest.
- The generated textures are derived from the original authors' work. Use them for yourself and do not redistribute them without the authors' permission.

---

## 7. Optional later: Forge mod textures

If you want a pack to restyle a mod (for example a gun or tech mod):
1. Put that mod's jar in the workspace.
2. Ask Antigravity to extract `assets/<modid>/textures/**` and write the same gap/pairs/generate steps, using the pack's converted textures as style references.
3. Output a separate `<Name>_<ModName>_Addon.zip`, so it can be turned on only when the mod is installed.
This needs the exact mod jar and version; send them when you are ready.
