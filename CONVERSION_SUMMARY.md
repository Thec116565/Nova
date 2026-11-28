# Phase 1 Pilot Conversion Summary

## Packs in Scope
1. **Meow (12_Meow_100Sud.zip)** -> `out/Meow_1.21.11.zip`
2. **Miku Sky (05_HatsuneMiku_Sky_NSFW.zip)** -> `out/MikuSky_1.21.11.zip`

## Results Overview

| Metric | Meow | Miku Sky |
|---|---|---|
| Target Minecraft Version | 1.21.11 (Format 75) | 1.21.11 (Format 75) |
| Original Files in Zip | 549 | 13 (nested wrapper) |
| Converted Files in Output Zip | 412 | 7 |
| Cleaned Junk Files | 25 (Thumbs.db, ._*, empty dirs) | 0 |
| Dropped Models / Duplicate Sounds | 3 (bed_foot, bed_head, root sounds.json) | 0 |
| Needs Manual Review | 93 (78 B5 entities, 15 legacy GUI/atlases) | 0 |
| Unmatched Legacy Assets | 21 (13 block/item textures, 8 entities) | 0 |
| QA Status | PASS | PASS |

## Known Risks & Pre-Existing Defects
1. **Meow**:
   - `sky4.properties` references `./starfield01.png` and `sky5.properties` references `./starfield02.png`. Both files were already missing in the original pack (pre-existing defect). Logged in `reports/meow_sky_preexisting_missing.csv`.
   - Semi-transparent pixels detected in the 15 stained glass block textures (76.56% semi-transparent alpha). Logged in `reports/meow_alpha_warnings.csv`.
2. **Miku Sky**:
   - `sky1.properties` references `./cloud2.png`. The image was missing in the original pack (pre-existing defect). Logged in `reports/miku_sky_sky_preexisting_missing.csv`.
