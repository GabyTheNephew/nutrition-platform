# Nutrition Platform

Full-stack microservices platform for macronutrient tracking, personalized metabolic profiling, meal prep planning, shopping list cost estimation, and AI-assisted recipe generation.

**Live Application:** [https://nutrition-platform.me](https://nutrition-platform.me)  
**API Base URL:** `https://api.nutrition-platform.me/api` *(served via Cloudflare Tunnel to the local Docker Compose backend stack; available while the host machine and tunnel are running)*

---

## Overview

Nutrition Platform helps users calculate personalized caloric and macronutrient targets, browse a nutritional catalog, build reusable single-serving recipes, schedule weekly meal plans with aggregated shopping lists, and generate or refine meals with an LLM constrained to real catalog items.

Key engineering highlights:
- **Distributed Microservices Architecture:** 6 Spring Boot services orchestrated via Netflix Eureka and exposed through a reactive Spring Cloud Gateway (WebFlux / Netty).
- **Zero-Trust Security & RBAC:** Auth0 OAuth2/OIDC JWT validation (issuer and audience checks) at both the gateway and every downstream microservice, Bearer Token Relay on OpenFeign calls, Auth0 `permissions`-based RBAC (`create:foods`, `update:foods`, `delete:foods`), and per-user data isolation via JWT `sub` to prevent BOLA/IDOR vulnerabilities.
- **Gateway Hardening:** Eureka discovery locator disabled to prevent route/filter bypass, dynamic CORS configuration, and a custom in-memory sliding-window rate limiter (`AiRateLimitFilter`) protecting `/api/ai/**` (5 req/60s) and `/api/**` (60 req/60s) with `Retry-After` and `X-RateLimit-*` headers.
- **Modern Angular Frontend:** Standalone components, Signals, Smart/Dumb component separation, SWR-style in-memory caching with in-flight request deduplication in `FoodApiService` (5-minute stale time, invalidated on admin CRUD mutations), and route/UI guards driven by Access Token permissions.
- **DevSecOps CI Pipeline:** GitHub Actions workflow running Gitleaks secret scanning, Maven builds with JUnit 5/Mockito unit tests, Angular production builds (Node 22), Trivy filesystem and container image scanning, and multi-target Docker image publishing to GHCR.

---

## Screenshots

### 1. Personalized Onboarding & Metabolic Profiling

A 4-step wizard captures biometrics, fitness goal and activity level, medical conditions, and dietary restrictions, then computes BMI, BMR (Mifflin-St Jeor), TDEE, caloric target, and daily macronutrient breakdown on the server.

| Step 1 - Biometrics | Step 2 - Goal & Activity |
| :---: | :---: |
| ![Onboarding Step 1 - Biometrics](docs/screenshots/onboarding-1-biometrics.png) | ![Onboarding Step 2 - Goal and Activity](docs/screenshots/onboarding-2-goal-activity.png) |

| Step 3 - Health & Diet | Step 4 - Metabolic Summary |
| :---: | :---: |
| ![Onboarding Step 3 - Health and Diet](docs/screenshots/onboarding-3-health-diet.png) | ![Onboarding Step 4 - Metabolic Summary](docs/screenshots/onboarding-4-summary.png) |

### 2. Food Catalog

Nutritional values per 100g with instant search, dominant macronutrient filters (`All`, `Protein`, `Carbs`, `Fat`), and color-coded macro classification badges. Users with admin write permissions also have access to the `/admin/foods` CRUD panel.

![Food Catalog](docs/screenshots/food-catalog.png)

### 3. AI Recipe Generator (AI Chef)

Generates 3 single-serving recipe options calibrated to the active user's profile and meal calorie budget using real items from the food catalog, with an interactive chat workflow for recipe refinement and direct saving to the user's recipe library.

![AI Recipe Generator](docs/screenshots/ai-recipe-generator.png)

---

## Architecture

```text
Browser (Angular SPA)
  |  HTTPS (nutrition-platform.me)
  v
Cloudflare Pages  <--->  Auth0 (OAuth2 / OIDC + RBAC Access Tokens)
  |
  |  HTTPS Bearer JWT (api.nutrition-platform.me)
  v
Cloudflare Tunnel (cloudflared)
  |
  v
gatewayserver (:8080)  [Spring Cloud Gateway / WebFlux / Netty]
  - JWT Issuer + Audience Validation
  - Dynamic CORS + Exposed Rate-Limit Headers
  - AiRateLimitFilter (5 req/min /api/ai/**, 60 req/min /api/**)
  - Discovery Locator Disabled
  |
  +---> eurekaserver (:8761) [Service Registry]
  |
  +---> food-catalog-service (:8081) ---+
  |                                     |
  +---> meal-prep-service (:8082) ------+--> Neon PostgreSQL 16 (sslmode=require)
  |       (Feign + Token Relay ->       |    (or local postgres:16-alpine)
  |        food-catalog-service)        |
  |                                     |
  +---> user-service (:8084) -----------+
  |
  +---> ai-recipe-service (:8083)
          (Feign + Token Relay -> user-service & food-catalog-service)
          --> OpenAI-compatible LLM API (Groq via AI_BASE_URL)
```

### Services Overview

| Service | Port | Responsibility |
| :--- | :--- | :--- |
| `eurekaserver` | `8761` | Netflix Eureka service discovery registry. |
| `gatewayserver` | `8080` | Reactive API Gateway, JWT verification, CORS, and sliding-window rate limiting. |
| `food-catalog-service` | `8081` | Food CRUD, search, dominant macro filtering, automatic calorie/macro calculation (`@PrePersist` / `@PreUpdate`), RBAC via `@PreAuthorize`, and base `DataSeeder`. |
| `meal-prep-service` | `8082` | User-scoped recipes and calendar-based weekly meal plans, shopping list ingredient aggregation, grocery price history, and BOLA/IDOR ownership checks. |
| `ai-recipe-service` | `8083` | Structured generation of 3 single-serving recipes and conversational refinement constrained to the food catalog and user profile, with server-side macro recalculation. |
| `user-service` | `8084` | User profile persistence and `NutritionCalculatorService` (BMI, BMR via Mifflin-St Jeor, TDEE, goal pace adjustments, protein/fat per kg, 30g minimum carb floor). |

---

## Tech Stack

- **Backend:** Java 21, Spring Boot, Spring Cloud (Gateway WebFlux, Netflix Eureka, OpenFeign), Spring Security OAuth2 Resource Server, Spring Data JPA / Hibernate, Jakarta Bean Validation, Lombok
- **Frontend:** Angular (Standalone Components, Signals, Reactive & Template-driven Forms, RxJS), SCSS, Auth0 Angular SDK
- **Database:** PostgreSQL 16 (Neon managed PostgreSQL in the current hybrid setup; local `postgres:16-alpine` available via Docker profile)
- **AI Integration:** OpenAI-compatible Chat Completions API (configured for Groq via `AI_BASE_URL`) with JSON-mode structured output and domain guardrails
- **Auth & Security:** Auth0 (OAuth2/OIDC, RBAC permissions), JWT Bearer Token Relay, BOLA/IDOR ownership enforcement, custom rate limiting
- **DevOps & Hosting:** Docker & Docker Compose (multi-stage and multi-target Dockerfiles with JVM heap limits), GitHub Actions, Gitleaks, Trivy, GHCR, Cloudflare Pages, Cloudflare Tunnel, Caddy (prepared in `docker-compose.prod.yaml` and `Caddyfile`)
- **Testing:** JUnit 5, Mockito

---

## API Endpoints

All endpoints are routed through `gatewayserver` (`:8080` locally or `https://api.nutrition-platform.me` in hybrid mode) and require a valid Auth0 Bearer Access Token.

### Food Catalog (`/api/foods`)
| Method | Endpoint | Access / Notes |
| :--- | :--- | :--- |
| `GET` | `/api/foods` | List all food items (`read:foods`). |
| `GET` | `/api/foods/{id}` | Get a single food item by UUID. |
| `GET` | `/api/foods/search?query=...` | Case-insensitive partial name search. |
| `GET` | `/api/foods/dominant/{macroCategory}` | Filter by `PROTEIN`, `CARBOHYDRATE`, or `FAT`. |
| `POST` | `/api/foods` | Create a food item (`create:foods` permission required). |
| `PUT` | `/api/foods/{id}` | Update a food item (`update:foods` permission required). |
| `DELETE` | `/api/foods/{id}` | Delete a food item (`delete:foods` permission required). |

### User Profile (`/api/user-profile`)
| Method | Endpoint | Access / Notes |
| :--- | :--- | :--- |
| `POST` | `/api/user-profile` | Create profile for authenticated user (`jwt.getSubject()`). |
| `GET` | `/api/user-profile/active` | Fetch authenticated user's profile (alias: `/me`). |
| `PUT` | `/api/user-profile/{id}` | Update own profile (rejects cross-user access with `403`). |
| `DELETE` | `/api/user-profile/{id}` | Delete own profile (rejects cross-user access with `403`). |

### Recipes & Meal Plans (`/api/recipes`, `/api/meal-plans`)
| Method | Endpoint | Access / Notes |
| :--- | :--- | :--- |
| `GET` | `/api/recipes` | List recipes owned by the authenticated user. |
| `GET` | `/api/recipes/{id}` | Get a single owned recipe. |
| `POST` | `/api/recipes` | Create a recipe; macros computed via Feign call to `food-catalog-service`. |
| `PUT` | `/api/recipes/{id}` | Update an owned recipe and recalculate macros. |
| `DELETE` | `/api/recipes/{id}` | Delete an owned recipe. |
| `GET` | `/api/meal-plans` | List meal plans owned by the authenticated user. |
| `GET` | `/api/meal-plans/{id}` | Get a single owned meal plan. |
| `POST` | `/api/meal-plans` | Create a date-validated weekly meal plan. |
| `DELETE` | `/api/meal-plans/{id}` | Delete an owned meal plan. |
| `GET` | `/api/meal-plans/{id}/shopping-list` | Aggregate ingredient quantities and estimate cost in RON. |
| `POST` | `/api/meal-plans/prices` | Record grocery reference price per 100g. |

### AI Recipe Generator (`/api/ai`)
| Method | Endpoint | Access / Notes |
| :--- | :--- | :--- |
| `POST` | `/api/ai/generate-recipes` | Generate 3 single-serving recipes calibrated to profile and catalog (rate-limited: 5 req/60s). |
| `POST` | `/api/ai/**` | Conversational recipe refinement endpoint (`refineRecipe`, rate-limited: 5 req/60s). |

---

## Repository Structure

```text
nutrition-platform/
├── .github/workflows/ci.yml        # CI & DevSecOps pipeline
├── backend/
│   ├── pom.xml                     # Parent Maven aggregator
│   ├── eurekaserver/               # Service Discovery (:8761)
│   ├── gatewayserver/              # Reactive API Gateway (:8080)
│   ├── food-catalog-service/       # Food Catalog (:8081)
│   ├── meal-prep-service/          # Recipes, Meal Plans & Shopping List (:8082)
│   ├── ai-recipe-service/          # LLM Recipe Generator & Chat (:8083)
│   └── user-service/               # Metabolic Profile Calculator (:8084)
├── frontend/                       # Angular SPA (standalone + Signals)
├── scripts/
│   └── seed-foods.sql              # Idempotent SQL seed (50 foods + sample prices)
├── docs/screenshots/               # README screenshots
├── docker-compose.yaml             # Default backend stack (with optional profiles)
├── docker-compose.prod.yaml        # Future VPS deployment with Caddy reverse proxy
├── Caddyfile                       # TLS & reverse proxy config for VPS deployment
└── README.md
```

---

## Getting Started Locally

### Prerequisites
- Docker Desktop (with Docker Compose)
- Java 21 & Maven 3.9+ (for running unit tests locally)
- Node.js 22+ & npm (for running the Angular dev server locally)
- An Auth0 tenant configured with an API audience, RBAC enabled, `Add Permissions in the Access Token` enabled, and permissions (`read:foods`, `create:foods`, `update:foods`, `delete:foods`)
- A Groq (or compatible OpenAI API) key for `ai-recipe-service`
- A PostgreSQL 16 database (Neon or local Docker container)

### 1. Clone the repository

```bash
git clone [https://github.com/GabyTheNephew/nutrition-platform.git](https://github.com/GabyTheNephew/nutrition-platform.git)
cd nutrition-platform
```

### 2. Configure environment variables

Create a `.env` file in the repository root (never commit this file):

```env
# PostgreSQL (Neon JDBC format; omit for local-db profile fallback)
DB_URL=jdbc:postgresql://<your-neon-host>/neondb?sslmode=require
DB_USER=<your-db-user>
DB_PASSWORD=<your-db-password>
SHOW_SQL=false

# Auth0
AUTH0_ISSUER_URI=https://<your-tenant>[.auth0.com/](https://.auth0.com/)
AUTH0_AUDIENCE=[https://api.nutrition-platform.com](https://api.nutrition-platform.com)

# CORS (comma-separated allowed origins)
FRONTEND_URL=http://localhost:4200,[https://nutrition-platform.me](https://nutrition-platform.me)

# AI Provider
AI_API_KEY=<your-groq-api-key>
AI_BASE_URL=[https://api.groq.com/openai](https://api.groq.com/openai)
```

If connecting to Neon, keep the JDBC URL without embedded `user:password@` credentials and remove `&channel_binding=require` if present (`?sslmode=require` is sufficient).

### 3. Run the backend stack with Docker Compose

- **Using Neon PostgreSQL (default):**
  ```bash
  docker compose up -d --build
  ```
- **Using a local PostgreSQL 16 container instead** (comment out `DB_URL`, `DB_USER`, and `DB_PASSWORD` in `.env` first):
  ```bash
  docker compose --profile local-db up -d --build
  ```
- **Optional containerized frontend (Nginx on port `4200`):**
  ```bash
  docker compose --profile local-ui up -d --build frontend
  ```

Verify service registration at `http://localhost:8761` (Eureka dashboard). All five backend clients (`GATEWAYSERVER`, `FOOD-CATALOG-SERVICE`, `MEAL-PREP-SERVICE`, `AI-RECIPE-SERVICE`, `USER-SERVICE`) should report status `UP`.

### 4. Seed the food catalog (optional)

After Hibernate creates the schema on first startup, execute `scripts/seed-foods.sql` in your PostgreSQL console (e.g., Neon SQL Editor) to populate 50 common food items (with calculated calories and dominant macros) and 50 reference prices in RON per 100g. The script is idempotent (`ON CONFLICT (name) DO NOTHING`).

### 5. Run the Angular frontend locally

```bash
cd frontend
npm ci
npm start
```

Open `http://localhost:4200`. In development mode, Angular uses `src/environments/environment.development.ts` pointing to `http://localhost:8080/api`.

### 6. Expose the local API via Cloudflare Tunnel (optional hybrid setup)

```bash
cloudflared tunnel run nutrition-api
```

Verify the HTTPS tunnel reaches `gatewayserver` (expect `401 Unauthorized` without a JWT):

```bash
curl -i [https://api.nutrition-platform.me/api/foods](https://api.nutrition-platform.me/api/foods)
```

---

## Testing

Run all backend unit tests from the repository root (no running database, Eureka, or Auth0 instance required):

```bash
mvn -f backend/pom.xml test -B
```

Included JUnit 5 / Mockito unit test suites:
- `AiRateLimitFilterTest` (`gatewayserver`): sliding window enforcement, dynamic `Retry-After`, per-user and `/api/ai/**` vs `/api/**` bucket isolation, preflight/non-API bypass, and `CF-Connecting-IP` fallback.
- `NutritionCalculatorServiceTest` (`user-service`): BMI category boundaries, Mifflin-St Jeor BMR, TDEE, goal pace multipliers, 30g minimum carbohydrate floor, and null pace fallback.
- `FoodItemServiceImplTest` (`food-catalog-service`): duplicate name validation on create/update, self-name preservation, missing-ID delete error, and search trimming.
- `MealPlanServiceTest` (`meal-prep-service`): date range validation, multi-serving shopping list aggregation and cost estimation, and cross-user ownership rejection (`AccessDeniedException`).

The 6 default `@SpringBootTest` context-load stubs are annotated with `@Disabled` in CI because they depend on external services (PostgreSQL, Eureka, Auth0, and LLM API keys).

---

## CI/CD Pipeline

The workflow in `.github/workflows/ci.yml` runs on pushes and pull requests to `main` (with concurrency cancellation for superseded runs):

1. **Secret Scanning:** Gitleaks (`gitleaks/gitleaks-action@v2`) scans repository history for leaked credentials.
2. **Backend Build & Test:** Maven compiles, executes unit tests, packages all 6 services (`mvn -f backend/pom.xml clean package -B`), and uploads compiled JARs as an artifact (`backend-jars`).
3. **Frontend Build:** Node 22 runs `npm ci` and `npm run build -- --configuration production`.
4. **Trivy Filesystem Scan:** Scans dependencies offline using the cached Maven repository (`TRIVY_OFFLINE_SCAN: 'true'`).
5. **Docker Build, Image Scan & Publish:** Builds each microservice using the multi-target Dockerfile (`target: ci-runtime`, reusing the uploaded JARs without hitting Maven Central again), scans each image with Trivy, and pushes tagged images to GitHub Container Registry (`ghcr.io`) on `main`.

Frontend deployments are handled automatically by Cloudflare Pages on pushes to `main`.

---

## Planned Improvements

- Move backend microservices from the local laptop + Cloudflare Tunnel to a dedicated VPS/VM using the existing `docker-compose.prod.yaml` and `Caddyfile` (or automate local deployments via a self-hosted runner).
- Add Flyway database migrations instead of relying on Hibernate `ddl-auto: update`.
- Add deterministic allergen and medical contraindication filtering in `food-catalog-service` before passing catalog items to the LLM.
- Add Angular unit tests (`ng test`) to the CI pipeline.
- Enforce Trivy strict gating (`exit-code: '1'` with `ignore-unfixed: true`) once all fixable `CRITICAL`/`HIGH` findings are resolved.

---

## Medical Disclaimer

Metabolic calculations (BMI, BMR, TDEE) and AI-generated meal recommendations provided by this application are strictly for informational and educational purposes. They do not constitute medical diagnosis, treatment, or prescription. Consult a qualified physician or registered dietitian before making significant dietary changes, especially if you have diagnosed health conditions or allergies.