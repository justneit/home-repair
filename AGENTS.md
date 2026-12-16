# AGENTS.md — Rules for AI coding agents

These rules are mandatory for every AI coding agent working on `home-repair`.
Read `README.md` for the stack, structure and commands.

## Project context

- Monorepo: `frontend/` (React + TypeScript + Vite) and `backend/` (Spring Boot 4, Java 21, Maven Wrapper).
- Backend is a modular monolith under `com.homerepair`: one package per business module
  (e.g. `com.homerepair.booking`), shared configuration in `com.homerepair.config`.
- Frontend is feature-based: business code goes in `src/features/<feature>/`; route-level pages in `src/pages/`;
  shared UI in `src/components/` (shadcn/ui in `src/components/ui/`); the Axios client is `src/services/api-client.ts`.
- Database: local MySQL 8 (`home_repair`), schema managed only by Flyway.
- Security: `backend/.../config/SecurityConfig.java` is a temporary setup. Authentication is NOT implemented yet.

## General development rules

- Inspect the existing codebase before making changes.
- Follow the established architecture and technology stack.
- Do not recreate or overwrite existing implementations unnecessarily.
- Do not introduce new dependencies without justification.
- Implement only the functionality requested by the developer.
- Do not modify unrelated modules.
- Preserve existing working functionality.
- Never commit secrets or sensitive configuration (`.env`, `.env.local`, real passwords, JWT secrets).
- Run relevant builds and tests after making changes:
  - Backend: `cd backend && ./mvnw verify` (tests + Spotless check). Fix formatting with `./mvnw spotless:apply`.
  - Frontend: `cd frontend && npm run lint && npm run format:check && npm test && npm run build`.
- Report errors, limitations, and incomplete implementations honestly.

## Frontend design system rules

- All frontend UI must follow `docs/design-system.md` (Deep Forest & Lime). Read it before building or
  changing any page or component.
- Use the design tokens in `frontend/src/styles/index.css` through Tailwind utilities; never hardcode colors
  (hex values or Tailwind palette classes like `bg-emerald-50`) in components. Add new tokens there first.
- Reuse `src/components/ui/*` and the shared brand components (`BrandLogo`, `PageHeader`, `IconTile`);
  signed-in pages render inside `AppShell`. Extend these instead of restyling per page.
- Lime (`highlight`) is reserved for the key CTA and selected/active states, always with dark text.
- Keep accessible contrast, visible focus states and keyboard navigation on every interactive element.

## Mandatory database migration rules

- Whenever creating or modifying a JPA entity that requires a database schema change, create a corresponding
  Flyway SQL migration in the same development task.
- Every database schema change must have a corresponding migration.
- Store all migration files in `backend/src/main/resources/db/migration/`.
- Use timestamp-based migration versions: `VyyyyMMddHHmmss__description.sql`
  (e.g. `V20261201153000__create_users_table.sql`).
- Ensure migration versions are unique.
- Coordinate migration ordering when multiple developers work in parallel.
- Check existing migrations before creating new ones.
- Ensure migration dependencies and foreign keys are valid (referenced tables must be created by an earlier migration).
- Never modify or delete previously applied migrations.
- Always create a new migration when changing an existing database schema.
- Keep JPA entities consistent with the database schema (Hibernate runs with `ddl-auto: validate`).
- Never use Hibernate automatic schema generation (`update`, `create`, `create-drop`) for the application database.
- Commit migration files together with their corresponding source code.
- Never require developers to manually create or modify business tables using MySQL Workbench.
- Verify that migrations execute successfully when Spring Boot starts.
- Never automatically delete, reset, or recreate a developer's database to resolve migration errors.
- Review migration ordering before merging feature branches.
- If a newly merged migration has a version lower than an already applied migration, identify and resolve the
  ordering issue safely (e.g. rename the not-yet-applied migration to a newer timestamp before merge, after
  confirming with the developer). Do not silently ignore the migration (do not enable `out-of-order` without
  agreement) and do not modify previously applied migrations.

## Team collaboration rules

- The project is developed by two full-stack developers.
- Both developers implement frontend and backend functionality.
- Work is divided by business modules rather than technology layers.
- Each developer works on a separate feature branch.
- Avoid unnecessary changes to shared files (`pom.xml`, `package.json`, `SecurityConfig`, `application*.yml`,
  `src/app/`, `src/styles/`).
- Coordinate API contracts and database relationships between dependent modules.
- Review migration ordering before merging branches.
- Never force-push or push directly to the `main` branch without authorization.
