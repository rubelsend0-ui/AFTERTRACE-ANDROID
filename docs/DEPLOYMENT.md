# Deployment (Render)

## Blueprint (recommended)

`render.yaml` at the repository root defines both services. In Render: **New → Blueprint → connect the repo → Apply**. Render creates:

* `aftertrace-api` — Docker web service built from `backend/Dockerfile`
* `aftertrace-db` — managed PostgreSQL
* `AFTERTRACE_SECRET_KEY` — generated automatically
* `DATABASE_URL` — injected from the database

Then set in the dashboard (never in git):

| Variable | Value |
|---|---|
| `AI_API_KEY` | provider key, or leave empty to use only the on-device engine |
| `REDIS_URL` | optional; enables shared rate limiting across instances |

Health check path: `/health`. Region: `singapore` (closest to Indian users among Render regions).

## Manual deployment

```bash
cd backend
docker build -t aftertrace-api .
docker run -p 8000:8000 \
  -e AFTERTRACE_SECRET_KEY=$(openssl rand -hex 32) \
  -e AFTERTRACE_ENV=production \
  -e DATABASE_URL=postgresql+psycopg2://user:pass@host:5432/aftertrace \
  -e AI_API_KEY=sk-... \
  aftertrace-api
```

The image runs `alembic upgrade head` before starting uvicorn, so a fresh database is always current and a rollback is a redeploy of the previous image.

## Migrations

```bash
alembic upgrade head          # apply
alembic downgrade -1          # roll back one revision
alembic revision --autogenerate -m "message"   # after changing models
alembic current               # what is applied
```

The initial revision (`2d9f104fd558`) creates: `users`, `user_settings`, `refresh_tokens`, `collections`, `tags`, `memories`, `memory_tags`, `recent_searches`.

## Environment parity

| Concern | Development | Production |
|---|---|---|
| Database | SQLite file or local Postgres | Render Postgres |
| Docs UI | `/docs` enabled | disabled |
| Table creation | `Base.metadata.create_all` on startup | Alembic only |
| HSTS header | off | on |
| Log level | INFO | INFO (no bodies, no tokens) |

## Backups and recovery

1. Render's managed Postgres takes daily snapshots (retained per plan). Verify the retention window in the dashboard.
2. Before a risky migration: `pg_dump "$DATABASE_URL" > backup-$(date +%F).sql`.
3. Restore: `psql "$DATABASE_URL" < backup-YYYY-MM-DD.sql`, then `alembic stamp head` if the dump predates a migration.
4. Client-side: memories are cached in Room, so a backend outage degrades to offline use rather than data loss. Sync resumes from the retry queue.

## Scaling notes

* The API is stateless apart from Redis-backed rate limiting; scale horizontally by raising instance count.
* `uvicorn --workers 2` in the container command is a starting point; tune to vCPU count.
* Database indexes already cover the hot paths: `(user_id, created_at)`, `(user_id, updated_at)`, `(user_id, domain)`, `content_hash`.

## Rollback

1. Deploy the previous image tag (Render keeps build history).
2. If the previous release used an older schema, `alembic downgrade` to that revision **before** switching traffic.
3. Confirm `/health` reports `{"status":"ok"}`.
