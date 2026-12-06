# `infra/`

> [!NOTE]
> Our staging to production migration script is located [here](https://github.com/Patina-Network/codebloom/blob/main/.ci/scripts/copy-prod-db/index.ts#L118).

[`clean-stg-db.SQL`](./clean-stg-db.SQL) is a SQL script used to clean and scramble staging data after copying the production database.

This directory contains the Dockerfile used to build the main Codebloom image, which is then uploaded to [hub.docker.com/r/tahminator/codebloom](https://hub.docker.com/r/tahminator/codebloom).

The image is then deployed to our Kubernetes cluster (docs WIP).

There is a Bun Shell script which helps us manage the workflow for deployments across production and staging, which can be found at [`.ci/scripts/redeploy/index.ts`](../.ci/scripts/redeploy/index.ts).
