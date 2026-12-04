# Verified main image packaging

The maintained application CI builds and smoke-tests both local Docker images. On a push to protected main, or an explicit dispatch on main, the same two jobs export those already-built images. Pull requests and forks do not export trial image archives. No registry login, production credentials, live data or automatic deployment is involved.

Artifacts have three-day retention and are named by full source SHA. Each contains the gzip-compressed Docker archive, its SHA-256 file and a metadata file with SOURCE_SHA, CHECKOUT_SHA, IMAGE, IMAGE_ID, CI_RUN_ID and CI_RUN_ATTEMPT. The source SHA must match the checked-out commit before packaging. Image identity comes from Docker; the frontend also embeds the checked-out revision.

## Operator acceptance

An artifact is not release approval. Verify the run belongs to this repository, the run head equals the chosen main revision, the complete application workflow is successful and the corresponding security review is accepted. Select both exact-SHA artifacts from the same run. If jobs were rerun, verify each recorded attempt and artifact identity. Verify the GitHub artifact digest and extracted archive checksum. Validate metadata as data, never source it as shell code. After Docker load, compare the loaded image ID with IMAGE_ID.

Run the database migration-inventory preflight, back up PostgreSQL and attachments, verify restore in isolation, preserve old image tags, and replace only the intended application containers. Check backend health, frontend HTTP, financial data and sibling services. Do not enable public registration. Older PR-specific archive metadata used PR_HEAD_SHA; it is historical, not the current format.

The [private trial guide](INSTABOX-TRIAL-ID.md) records prior deployment evidence. Current gates remain in [issue 49](https://github.com/man612/Kasana/issues/49). GitHub [artifact retention](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/remove-workflow-artifacts) limits retained copies; retain independent rollback images and backups.
