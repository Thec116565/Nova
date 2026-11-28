# PROMPTS.md — Messages to send, in order

> Send **one block at a time**. The detailed specification of every task (C0–C10) is in `PLAN_FINAL.md` Part D; these messages only tell the agent which tasks to run on which packs.
> If the agent stops or runs out of quota, send: `Continue from reports/STATUS.md; do not redo finished tasks.`

**Before you start (checklist)**
1. Folder `Resource_Packs_Bundle` (plain ASCII path, not inside OneDrive) contains `PLAN_FINAL.md`, `PROMPTS.md`, `PUT_1.21.11.jar_HERE.txt`, `1.21.11.jar` (you add it) and the subfolder `packs\` with the 12 zips.
2. Open that folder in Antigravity (File → Open Folder).
3. Do not unzip the packs.

---

## MESSAGE 0 (optional, recommended) — External review

Send to Gemini Argon 4 **with PLAN_FINAL.md attached**, before Message 1.

```
You are a senior Minecraft Java resource-pack and modding engineer. Review the
attached PLAN_FINAL.md (convert 12 resource packs from 1.8.x to Java 1.21.11).
Do NOT rewrite it. For each item give AGREE / DISAGREE / UNSURE, a one-line
reason and ONE source URL (official wiki, OptiFine or mod documentation).

1. Part D, C4 items 4-9 (sky, colormap/color.properties, lightmap, random mob,
   font): are the target folders, key names and conventions right for 1.21.11?
   Is the legacy custom lightmap still read? Are legacy font width .properties
   still read?
2. Part D, C5: is the CIT name/lore matching syntax right, and is removing the
   1.8-style "display" block from sword models right?
3. Part B2: re-check the glass and glass-pane CTM mapping and the pane texture
   names.
4. Is anything missing compared with the earlier plans summarised in Part G?
5. Which mods read assets/minecraft/optifine/ on 1.21.11 (Fabric, NeoForge,
   Forge)? Mark UNSURE per mod when you cannot verify.

Output: a table ID | verdict | reason | source; then at most 10 required fixes with
exact replacement text; then a final verdict: "safe to run pilot", "run after
fixes" or "do not run".
Do not invent facts. Do not comment on the artwork content of the packs.
```

---

## MESSAGE 1 — Phase 1: Pilot (meow + miku_sky), everything in one go

```
Read PLAN_FINAL.md completely, then PROMPTS.md. Apply Part D "C0 - Master rules"
exactly. Slug map and layout are in C0 and in Part H.

PHASE 1 - PILOT. Scope: ONLY "meow" (packs/12_Meow_100Sud.zip) and "miku_sky"
(packs/05_HatsuneMiku_Sky_NSFW.zip). Do not touch the other 10 packs.

Run these tasks in order WITHOUT waiting for me between them:
C1, C2, C3, C4, C5, C6, C7, C8, C9 (part A only), C10.
- Skip the Riru diff (C2 steps 6-7) and the Riru merge (C9 part B): no Riru pack is
  in scope.
- Skip CIT (C5.A): none in scope. Do the meow bed models (C5.B.2).
- C4.4: pre-existing missing sky images must be logged, not created.
- Stop early ONLY if: the jar is missing, a [VERIFY] item blocks the next task and
  cannot be resolved, or a decision from me is required.

When C10 is done STOP. Print: paths of out/Meow_1.21.11.zip and
out/MikuSky_1.21.11.zip; the contents of reports/qa_meow.md and
reports/qa_miku_sky.md; the pre-existing defects list
(reports/*_sky_preexisting_missing.csv). Then wait for "PILOT PASSED".
```

---

## MESSAGE 2 — Phase 2: Riru base + removal test (hutao + herta)

Send only after you tested the two pilot zips in game.

```
PILOT PASSED. [If I attached feedback or screenshots, fix the scripts first and
regenerate the two pilot zips.]

PHASE 2 - RIRU BASE AND REMOVAL TEST. Scope: "hutao" (full) and "herta" (diff
only). The other two Riru variants wait for Phase 3.

1. Run C2 for hutao, hutao_nsfw, yae_miko and herta up to the CRC32 diff
   (steps 1-7): produce stage1 for all four and reports/riru_family_diff.csv, but
   build diff/ and convert ONLY herta's diff.
2. Run C3..C8 on "hutao" in full and on "herta"'s diff/ (resolve references
   against herta/diff UNION converted hutao). Record every hutao path change in
   work/hutao/path_map.json.
3. CTM: apply C4.1-C4.3 (glass and glass panes). CIT: apply C5.A; keep it disabled
   in assets/minecraft/_disabled/cit/ unless the new syntax is verified.
4. Run C9 part B for "herta": copy converted(hutao); delete every target file whose
   status is "removed" or "changed" via path_map.json FIRST; overlay
   converted(herta/diff). Report how many files were removed through
   path_map.json (herta should have about 110 fewer item files than hutao).
5. Run C10 for hutao and herta.

STOP after packaging out/HuTao_1.21.11.zip and out/Herta_1.21.11.zip. Print their
qa_*.md and the CTM reports (ctm_unmapped, ctm_conflicts, ctm_missing_tiles).
Wait for "PHASE 2 PASSED".
```

---

## MESSAGE 3 — Phase 3: everything else

Send only after Phase 2 passed.

```
PHASE 2 PASSED.

PHASE 3 - REMAINING PACKS. Scope: hutao_nsfw, yae_miko (diff only, merged via
C9.B), and full conversions of avery, lunar_private, cerulean, dragonfruit,
dewier, zen32x. Process one pack at a time, smallest first: avery, cerulean,
dewier, zen32x, lunar_private, dragonfruit, then the two Riru variants. After each
pack write its status to reports/STATUS.md.

Pack-specific reminders (details in PLAN_FINAL.md):
- yae_miko: also convert mcpatcher/anim -> optifine/anim (C4.9).
- lunar_private, dragonfruit: duplicate CTM sets (C2.4); CTM rules without
  matchBlocks/matchTiles (C4.2); lunar_private "Grey Glass/glass.properties" is
  ambiguous - log and skip.
- avery: one CTM rule without match keys (C4.2); random mobs (C4.7).
- cerulean, dragonfruit: random mobs with the UV hard-coded list (C4.7); cerulean
  legacy shader is deleted (C6.5).
- dewier: sword models and 1.8 "display" blocks (C5.B.1); lang file (C6.3); font
  stays in font_pending/ (C4.8).
- zen32x: many ._* junk files (C2.2); 105 ogg and sounds (C6.2); bed and ladder
  models (C5.B.2); font in font_pending/.
- All packs: apply the entity hard-coded list (B5) and the aspect-ratio rule (C7).

Finish with C10 for every pack of this phase, write CONVERSION_SUMMARY.md covering
all 12 packs and IN_GAME_TEST_CHECKLIST.md, then STOP and print every zip in out/
and the paths of all qa_*.md.
```
