# Attribution and changes

This unofficial patch targets [Matter Manipulator 0.0.51-GTNH](https://github.com/GTNewHorizons/MatterManipulator/tree/0.0.51-GTNH), originally by RecursivePineapple and maintained by GT New Horizons contributors.

On 2026-12-30, zhitian111 adapted the ProjectRed integration from [GTNH change 9d76ed6](https://github.com/GTNewHorizons/MatterManipulator/commit/9d76ed6e8ec87da8f55404893ea3b5ebe6912759) by Luca (@Luca-Guettinger) and RecursivePineapple. Changes for GTNH 2.8.4 include multipart material accounting, support checks, incremental placement, circuit assembly line imprint handling and the offline patch generator. The generator modifies BlockAnalyzer, PendingBlock and PendingBuild in a local copy of the original JAR.

On 2026-12-31, the generator was extended to modify GTAnalysisResult so adjacent laser and data pipes refresh when MM restores hatch facing.

Also on 2026-12-31, per-tool data stick copying was added for physical GregTech data access hatches. The generator now updates MMState, ItemMatterManipulator and Messages to expose the copy setting and appends a server-bound toggle without renumbering existing messages.

On 2026-12-31 the PendingBuild patch was extended to bound work between paid placement groups, share material extraction within a build call and avoid redundant multipart synchronization.

On 2026-12-31, circuit assembly line copies were updated to apply GT alignment and covers when imprint stock is missing and to plan missing covers against the final facing.

The patch sources and build tools are distributed under GNU LGPL version 3. See LICENSE and COPYING. The original game, mod JARs and compiled game interfaces are not included.
