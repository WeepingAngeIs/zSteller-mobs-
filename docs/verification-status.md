# Verification status — hosted execution in progress

Date: 2026-11-30.

| Item | Actual status |
| --- | --- |
| Repository | `WeepingAngeIs/zSteller-mobs-`, public |
| Approved isolated branch | `codex/stellar-mobs-20261130` |
| Default branch at inspection | `main`, `4cb454a574d50da0549e9c3d6d9987d8d1c0c6ac` |
| Source and test harness | Reviewed and uploaded to the approved isolated branch |
| Archived pack/config research | Completed for the relevant 1.0.14 configs; newer server-log version evidence also inspected |
| Real existing-mob saves | Not supplied or found in the inspected pack archive |
| Static review | Source/API inspection and Git whitespace checks only |
| Local Java/Gradle/Minecraft builds or tests | None; prohibited by the task |
| Hosted build/test run | First run [46569515608](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46569515608), results pending |
| Production test JAR | Pending successful hosted build and verification |
| UI/miniboss screenshots | Pending real hosted client capture and inspection |
| Installation, default-branch merge, release or cutover | None |

Automatic approval review rejected the `git push` because it would make the new source, tests, documentation and workflow publicly available in the supplied repository. The review interpreted the task's no-publication instruction as prohibiting that upload, despite the requested isolated branch and hosted GitHub Actions testing.

No alternate API, repository, paid runner, local build, or indirect upload was used to bypass that rejection. Remote inspection after the rejection still showed only the original `main` branch.

Anya subsequently explicitly authorized the narrow public source/workflow push to `codex/stellar-mobs-20261130` and the existing free GitHub-hosted build/tests. A new disclosure review found no embedded secrets, real player/world data, private raw logs, copied assets, archives or dependencies. The terminal lacked GitHub login credentials; the connected GitHub account successfully created the approved branch with the reviewed source. No approval rejection was bypassed.

The first permitted hosted run must resolve compilation/API issues, then establish mechanics, inventory and visual evidence before a JAR is described as tested. Test source is not a pass. Full Unyielding pack compatibility and legacy-save migration remain separate cutover gates even after synthetic hosted scenarios succeed.
