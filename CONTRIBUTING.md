# Contributing to TeamFlow

Thank you for contributing to TeamFlow. Please follow these engineering, security, and quality conventions.

## Development Workflow

1. **Prerequisites:** Java 21 LTS, Maven 3.9+, Node.js 22+, PostgreSQL 16 (or Docker Compose).
2. **Environment:** Copy `.env.example` to `.env` (`cp .env.example .env`) and replace `JWT_SECRET` with a >= 32-byte random hex string (`openssl rand -hex 32`). Never commit `.env` or secrets.
3. **Run Backend (`dev` or `dev,demo` profile):**
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo
   ```
4. **Run Frontend:**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

## Engineering Standards

- **Backend (Java 21 / Spring Boot 3.4):**
  - Constructor injection, thin controllers, business logic in `@Service` beans.
  - Never return JPA entities from REST controllers; map explicitly to response DTOs.
  - Enforce workspace membership and `WorkspacePermission` checks server-side via `WorkspaceAuthorizationService`.
  - Never edit previously applied Flyway SQL migrations (`V1`–`V6`); always create a new versioned `V<N>__description.sql`.
- **Frontend (React 18 / TypeScript Strict / Tailwind):**
  - Strictly typed contracts in `src/types/api.ts`; zero `any` bypasses.
  - Validate user input with Zod schemas (`src/lib/validation/`) and React Hook Form.
  - Never use `dangerouslySetInnerHTML`; render user text through `SafeMarkdown`.
  - Ensure interactive controls are keyboard-accessible and maintain light/dark contrast.

## Pre-PR Verification Checklist

Run all checks locally before opening a pull request:

```bash
# Backend unit, WebMvc & JaCoCo coverage
cd backend
mvn -B test jacoco:report

# Frontend lint, format, unit tests & production build
cd ../frontend
npm run lint
npm run format:check
npm run test:coverage
npm run build
```

For full multi-user E2E verification with live PostgreSQL + backend + `vite preview`:
```bash
cd frontend
npm run test:e2e
```
