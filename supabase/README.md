# LinkUp server (Supabase)

This folder is a standard Supabase CLI project: run CLI commands from the repository root.

- `functions/` — Edge Functions (Deno / TypeScript), shared code in `functions/_shared/`
- `migrations/` — database schema, applied in filename order
- `config.toml` — Supabase CLI config

Secrets (encryption keys, SMTP, Cloudinary, TURN, etc.) live only in **Supabase → Edge Functions → Secrets**,
never in this repository.

Deploy one function: `supabase functions deploy <name> --project-ref <ref>`
