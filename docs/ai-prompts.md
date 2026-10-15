# AI prompt template (Work Plan 8.2)

```
Project: AgriTech Connect (Java 25 + Spring Boot 4.1 + Spring Modulith, React + TypeScript, PostgreSQL + PostGIS).
Module: [module name, e.g. marketplace]
Story ATC-[id]: As a [role], I want [goal] so that [benefit].
Acceptance criteria: [paste the list]
Today's task: [the exact task from the day-by-day plan]
Existing code: [paste related entity/service/component]
Rules: follow our module structure (public API + events + internal), validate all input, check permission on the server,
put all visible text in i18n files (si/en; add the key to the Tamil file too), write unit tests.
First give a short plan. Then write the code. List any assumptions.
```

## Rules (Work Plan 8.3)
- You own the code the AI writes. Read and understand it before committing.
- Never paste passwords, API keys, server logins, real user data or private farm locations into an AI tool.
- Never let AI invent agricultural values: fertilizer amounts, pesticide doses, prices or weather.
- Check security in AI code: server-side permission check, input validation, no SQL built from strings, safe file handling.
- Keep each change small and focused on today's task. Stuck for 20 minutes? Ask a teammate.
