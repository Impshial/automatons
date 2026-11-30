# Courtyard follow-up — in progress

Request: `reference/courtyard-0.11.0/REQUEST.txt`. Baseline is clean commit
`884fe19` (installed/released 0.10.1), not the historical expansion prompt.
No AGENTS.md exists in this repository or its ancestors.

Planned work: versioned courtyard geometry and exports; paid Hammer terrain
operations; persisted whole-tree construction cleanup; garden coverage and
eligible flower planting; synchronized Guardington combat eyes; vanilla GUI
styling; current behavior tests, packaged client evidence, handbook and release.

Existing completed Lumina sites must retain their original template identity.
The old runtime blueprint is retained as `luminariton_tower_courtyard_v1.json`.
No player-world migration or automatic demolition is authorized.

User changes after the attached prompt: Builders no longer need or place climbing
blocks. They clear overhead foliage and the identified obstructing tree from
stable construction-perimeter footing, with the same bounds and permissions.
Previously placed supports are recovered. The later Lumberton request adds removal
of natural leaves blocking timber access; player-placed/protected leaves are retained.
Builder construction actions now have a four-tick interval (previously two),
halving the maximum construction rate. These changes supersede the attachment's
climbing-support requirement.

Verification and installation of this update are pending. Use the established
offline Java 17 Gradle wrapper, `tools/test_release.ps1`, and disposable
`tools/instance_smoke.py --isolated --worksite-review` client workflow. Check the
live instance at installation time; previous closed-game messages are historical.

Implemented: exact courtyard and exports; actual paid soil/water work; whole-tree
journal and restored world-data claims; 180 production planting cells in every
rotation; 19 eligible vanilla flowers and gated compatibility fixtures; synchronized
combat eyes; shared vanilla GUI panels and fitted screens; mixed Runnerton freight;
full Builder loads and cleanup; Find Worker; Collector-to-Tank transfer; solid purple
tank frame; wand-dropped filled tanks.

The first 21-case focused suite passed. The first full regression attempt revealed
wide-guard cornering and natural-leaf access recovery issues, plus two tests needing
updated batching/whole-tree fixture assumptions. That failed run was stopped and
preserved as `build/courtyard-first-regression.log`; it is not release evidence.
Corrections now include cardinal paths for wide guards, recovery of stalled foliage
targets, a mature-batch capacity test and natural leaf volume clearing. A 25-case
targeted rerun is in progress. Full regression and the final packaged client review
must pass before installation. The interrupted first client copy is
`build/packaged-smoke/20261027-154034`, also not release evidence.

Asset checks currently pass 237 JSON resources, 58 texture dimensions, all 14 worker
appearances (including unassigned), 40 handbook pages and five installer tests.
All ten imports validate their native cells against their manifests. Only the
Luminariton layout changes; the original completed-site template is retained.

Version is now 0.11.0. GitHub pushes remain authorized. No live game files have been
replaced during this update. Final release archives, verification record and push
are still pending.

Latest follow-ups implemented (verification in progress): construction couriers
reserve project-specific incoming amounts, prefer the Builder Shed, deliver to
real site chests, and prevent duplicate Builder loads through reload. Huntertons
roam six chunks (96 blocks) from the HOME PEDESTAL, not the Hunting Totem; their
status names prey. Native Animal subclasses remain eligible, including modded
passive animals, with existing pet/baby/livestock protection. Camouflage uses
Forge visibility to reduce initial hostile spotting by 25%, not ongoing combat.
All professions, including directly attacked Guards, can seek nearby enclosed
door buildings. The bounded loaded-only search includes player-built houses.
DoorSafety guards normal OpenDoorGoal, courier door handling and shelter doors;
hostiles within 16 blocks outside prevent reopening and prolong shelter.

25 original focused tests passed again. The next 28/30 case runs exposed three
new fixture issues: the courier source was initially itself reserved for an
unfinished warehouse; completed warehouses require authored double chests and
completion metadata; the Hunter roaming fixture needed its real home binding.
Those fixtures are corrected. Roaming, camouflage and physical shelter tests
passed in the 30-case run; only the two warehouse fixture tests failed. The latest
31-case focused run includes door-hold and all-profession retreat checks.
The second full attempt still had intermittent wide-Guard corner and dark-oak
approach failures and was stopped; neither failed full attempt is release evidence.
Wide navigation now uses vanilla multi-block node centering and tight turn arrival;
Lumbertons reconsider blocked cuts and prioritize reachable trunk/leaf access.
No installation, release archive, commit or push for 0.11.0 yet.

The 31-case focused run completed successfully. The next full run reproduced the
Guard east-route and generated dark-oak failures. Saved-world inspection located
the Guard at a dirt-path node: the custom wide-body follower compared rounded
temporary Y with the path node rather than actual feet Y. It now uses actual feet.
The dark-oak worker had claimed a diagonal crown branch as loose wood because
discovery searched six neighbors while full-tree inspection searched 26. Discovery
now follows the same bounded corner-connected logs. Generated-species tests assert
that every discovered branch resolves to the complete rooted tree. These fixes
still require a fresh run after the current test process exits.

The full run also exposed the old Builder enclosure fixture: eight touching
one-log trunks now correctly fail whole-tree identity. The escape fixture uses
soil and unsupported natural foliage, retaining its authored-beam and no-teleport
assertions. It is included in the next 32-case focused suite.
