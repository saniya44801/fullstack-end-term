# Fractional Real Estate Investment Portal

A web-based fractional real estate investment platform that allows users to invest in properties by purchasing units instead of buying an entire property. Brokers can submit properties, administrators can review and approve listings, and investors can fund investments through a wallet. When a fully funded property is sold, the platform distributes the sale proceeds to investors according to their ownership.

> **Academic project:** Full Stack Development – End-Term Project

---

## Table of Contents

- [Project Overview](#project-overview)
- [Key Features](#key-features)
- [Team Members and Contributions](#team-members-and-contributions)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Application Workflow](#application-workflow)
- [Backend Architecture](#backend-architecture)
- [Database Design](#database-design)
- [API Overview](#api-overview)
- [Getting Started](#getting-started)
- [Demo Accounts](#demo-accounts)
- [Testing and Verification](#testing-and-verification)
- [Project Structure](#project-structure)

---

## Project Overview

Traditional real estate investment often requires a large amount of capital and limits participation to people who can afford an entire property. This project addresses that limitation through **fractional ownership**.

A property is divided into smaller units. Investors can purchase a portion of the available units, track their holdings, and receive a proportional share of the proceeds when the property is sold.

The platform supports three user roles:

| Role | Description |
|---|---|
| **ADMIN** | Reviews property submissions, approves or rejects listings, and accesses reconciliation information. |
| **BROKER** | Creates and manages property listings, submits properties for approval, and initiates sale settlement for eligible properties. |
| **INVESTOR** | Browses eligible properties, manages wallet funds, purchases units, and views holdings and payouts. |

The backend is implemented as a Spring Boot application, with a browser-based frontend built using HTML, CSS, and vanilla JavaScript.

## Key Features

### Property listing and approval
- Brokers can create property drafts and update eligible listings.
- Brokers submit properties for administrative review.
- Administrators can approve or reject submitted properties.
- Property listings support search and filtering by keyword, city, property type, and price range.
- Property lifecycle is managed through explicit states.

### Wallet and transaction ledger
- Investors can view their wallet balance.
- Investors can deposit funds into their wallet.
- Wallet activity is recorded in a transaction ledger.
- Idempotency keys help prevent duplicate processing of retried requests.

### Fractional investment
- Investors can purchase units of listed properties.
- Investment amounts are calculated from the property's unit price.
- The platform updates investor holdings and property units sold.
- Investment records and corresponding ledger entries are maintained.

### Sale settlement and payouts
- A fully funded property can be settled as sold by its broker or an administrator.
- Sale proceeds are allocated among investors according to the units they hold.
- Payout calculation uses cent-level precision and a largest-remainder approach to handle rounding.
- Sale settlement is transactional and supports idempotent request replay.

### Portfolio and reconciliation
- Investors can view their wallet balance, property holdings, and portfolio totals.
- Brokers and administrators can view payout details for a settled property.
- Administrators can inspect reconciliation data to verify units, escrow balance, investment totals, and payouts.

---

## Team Members and Contributions

| Module | Team Member | Major Responsibilities |
|---|---|---|
| **M1 – Core Foundation** | **Manav Gupta** | Application foundation, user and role model, authentication, JWT security, shared configuration, common error handling, database foundation and integration contracts. |
| **S1 – Property Management** | **Saniya** | Property creation and updates, property search, broker property views, property submission, admin approval/rejection, and property state workflow. |
| **S2 – Wallet & Investment** | **Shivam Jha** | Wallet balance and deposits, transaction ledger, investment processing, idempotency handling, holdings updates, and wallet/holding integration adapters. |
| **S3 – Sale & Portfolio** | **Sahil Chaudhary** | Property sale settlement, deterministic payout calculation, payout records, investor portfolio, and admin reconciliation. |

### Module responsibilities at a glance

| Module | Main area | Primary outcome |
|---|---|---|
| M1 | Core application | Secure, shared application foundation |
| S1 | Property workflow | Approved and investable property listings |
| S2 | Wallet and investment | Traceable funding and fractional ownership |
| S3 | Sale and portfolio | Correct distribution of sale proceeds and ownership summaries |

---

## Technology Stack

| Layer | Technologies |
|---|---|
| Language | Java 17 |
| Backend framework | Spring Boot 3.3.5 |
| API | Spring Web (REST) |
| Authentication and authorization | Spring Security, JWT |
| Persistence | Spring Data JPA, JDBC |
| Database | PostgreSQL 15 |
| Database migrations | Flyway |
| Request validation | Jakarta Bean Validation / Spring Validation |
| API documentation | Springdoc OpenAPI / Swagger UI |
| Frontend | HTML5, CSS3, JavaScript (vanilla) |
| Build and dependency management | Apache Maven |
| Testing | Spring Boot Test, JUnit, Testcontainers |
| Containerization for database | Docker Compose |

---

## System Architecture

The application follows a layered Spring Boot architecture. The browser frontend communicates with REST controllers. Controllers delegate business operations to services, which use repositories and integration ports to access persistence and other modules.

```mermaid
flowchart TB
    U[Users: Admin, Broker, Investor]
    FE[Browser Frontend<br/>HTML, CSS, Vanilla JavaScript]
    API[REST API Layer<br/>Spring Boot Controllers]
    SEC[Spring Security<br/>JWT Authentication & Role Authorization]
    SVC[Service Layer<br/>Business Rules and Transactions]
    PORT[Common Integration Ports<br/>Property, Wallet/Ledger, Holdings]
    DATA[Repository Layer<br/>Spring Data JPA and JDBC]
    DB[(PostgreSQL Database)]
    MIG[Flyway Migrations]

    U --> FE
    FE -->|HTTP / JSON + JWT| API
    API --> SEC
    SEC --> SVC
    SVC --> PORT
    SVC --> DATA
    PORT --> DATA
    DATA --> DB
    MIG --> DB
```

### Architecture layers

| Layer | Responsibility |
|---|---|
| Frontend | Provides role-oriented pages and sends REST requests to the backend. |
| Controller | Exposes API endpoints and handles request/response mapping. |
| Security | Validates JWTs and enforces role-based access. |
| Service | Implements business rules, validation, and transactional workflows. |
| Integration ports/adapters | Keep module dependencies explicit and reduce coupling between modules. |
| Repository | Reads and writes application data using JPA and JDBC. |
| Database | Stores users, properties, wallets, ledger entries, investments, holdings, and payouts. |
| Flyway | Applies versioned database schema migrations. |

## Application Workflow

### Property lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PENDING_APPROVAL: Broker submits
    PENDING_APPROVAL --> LISTED: Admin approves
    PENDING_APPROVAL --> REJECTED: Admin rejects
    REJECTED --> DRAFT: Broker edits
    REJECTED --> PENDING_APPROVAL: Broker resubmits
    LISTED --> FUNDED: All units sold
    FUNDED --> SOLD: Sale settlement
    SOLD --> [*]
```

`FUNDED` and `SOLD` are downstream states managed by the investment and sale workflows. `SOLD` is the terminal property state.

### Investment workflow

```mermaid
sequenceDiagram
    actor Investor
    participant UI as Frontend
    participant API as Spring Boot API
    participant Service as Investment Service
    participant DB as PostgreSQL

    Investor->>UI: Select property and number of units
    UI->>API: Submit investment request + JWT
    API->>Service: Validate investor and request
    Service->>DB: Check property availability and wallet funds
    Service->>DB: Record investment and ledger entries
    Service->>DB: Update wallet and investor holdings
    DB-->>Service: Commit transaction
    Service-->>API: Investment result
    API-->>UI: JSON response
```

### Sale and payout workflow

```mermaid
sequenceDiagram
    actor Broker
    participant API as Spring Boot API
    participant Sale as Sale Service
    participant Calc as Payout Calculator
    participant DB as PostgreSQL

    Broker->>API: Submit sale request + Idempotency-Key
    API->>Sale: Validate request and permissions
    Sale->>DB: Claim FUNDED property for sale
    Sale->>DB: Read investor holdings
    Sale->>Calc: Calculate proportional payouts
    Calc-->>Sale: Cent-exact payout amounts
    Sale->>DB: Record proceeds, payouts and wallet credits
    Sale->>DB: Commit settlement transaction
    Sale-->>API: Sale and payout summary
    API-->>Broker: JSON response
```

---

## Backend Architecture

Backend source code is organized under:

`src/main/java/com/ps12/fractional/`

| Package | Responsibility |
|---|---|
| `auth` | Registration, login, authentication responses |
| `common/error` | Shared business exceptions, error codes, and global API error handling |
| `common/security` | JWT service, authentication filter, security configuration, and security utilities |
| `common/port` | Contracts for property queries, holding queries, and wallet/ledger operations |
| `config` | Application configuration, including OpenAPI setup |
| `user` | User entity, repository, and role model |
| `property` | Property entity, repository, services, search, state machine, and admin workflow |
| `wallet` | Wallet entity, repository, controller, and service |
| `ledger` | Ledger entity, repository, transaction direction, type, and service |
| `investment` | Investment and holding entities, repositories, services, controllers, and adapters |
| `sale` | Sale orchestration, settlement, proceeds ledger writing, and reconciliation |
| `payout` | Payout entity, repository, response DTO, and payout calculation |
| `portfolio` | Investor portfolio controller, service, repository, and response DTOs |
| `seed` | Demo profile data initialization |

### Design and reliability considerations

- **Role-based access:** API methods are protected according to ADMIN, BROKER, and INVESTOR roles.
- **JWT authentication:** Authenticated requests use bearer tokens.
- **Validation:** Request DTOs use validation constraints to reject invalid input.
- **Transactional operations:** Related financial and ownership changes are grouped into database transactions.
- **Idempotency:** Wallet, investment, and sale operations use idempotency mechanisms to protect against duplicate retries.
- **Shared integration contracts:** Common ports and adapters allow modules to collaborate without directly depending on each other's internal implementation.
- **Optimistic locking:** Property updates use a version field to help prevent stale writes from overwriting newer state.
- **Centralized errors:** Shared exception handling produces a consistent JSON error response.

---

## Database Design

The application uses PostgreSQL. Flyway manages schema changes, and Hibernate is configured to validate the schema rather than generate it automatically.

### Main entities and relationships

```mermaid
erDiagram
    USERS ||--o{ PROPERTIES : brokers
    USERS ||--|| WALLETS : owns
    USERS ||--o{ INVESTMENTS : makes
    USERS ||--o{ HOLDINGS : owns
    USERS ||--o{ PAYOUTS : receives
    PROPERTIES ||--o{ INVESTMENTS : receives
    PROPERTIES ||--o{ HOLDINGS : has
    PROPERTIES ||--o{ PAYOUTS : distributes
    WALLETS ||--o{ LEDGER_ENTRIES : records

    USERS {
        bigint id PK
        string email
        string password_hash
        string name
        string role
    }
    PROPERTIES {
        bigint id PK
        bigint broker_id FK
        string title
        string city
        decimal total_value
        int total_units
        decimal unit_price
        int units_sold
        string status
        decimal sale_price
    }
    WALLETS {
        bigint id PK
        bigint user_id FK
        decimal balance
        bigint version
    }
    LEDGER_ENTRIES {
        bigint id PK
        uuid txn_id
        string account
        string direction
        decimal amount
        string type
        string idempotency_key
    }
    INVESTMENTS {
        bigint id PK
        bigint property_id FK
        bigint investor_id FK
        int units
        decimal amount
        string idempotency_key
    }
    HOLDINGS {
        bigint id PK
        bigint property_id FK
        bigint investor_id FK
        int units
    }
    PAYOUTS {
        bigint id PK
        bigint property_id FK
        bigint investor_id FK
        int units
        decimal ownership_pct
        decimal amount
    }
```

### Database tables

| Table | Purpose |
|---|---|
| `users` | Stores user identity, credentials hash, and role. |
| `properties` | Stores property details, unit information, approval status, and sale information. |
| `wallets` | Stores each investor's wallet balance and version. |
| `ledger_entries` | Stores financial debit and credit records. |
| `investments` | Stores individual investment transactions. |
| `holdings` | Stores the units owned by each investor in each property. |
| `payouts` | Stores the sale proceeds allocated to each investor. |

### Financial consistency

The ledger records debit and credit movements, while wallet balances and holdings provide the current account and ownership views. Sale settlement records proceeds and investor payouts in a single transaction.

Payout rounding is performed in cents. The calculator first assigns the floor of each investor's proportional share, then distributes remaining cents according to the largest fractional remainders. Ties are resolved using the lower investor ID. This ensures the sum of payouts equals the sale price.

---

## API Overview

All API routes are served from the backend at `/api`. Protected routes require:

`Authorization: Bearer <JWT_TOKEN>`

### Authentication

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/auth/register` | Register a user |
| `POST` | `/api/auth/login` | Authenticate and obtain a JWT |
| `GET` | `/api/auth/me` | Get the authenticated user's details |

### Properties

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/properties` | All roles | Search and filter properties |
| `GET` | `/api/properties/mine` | BROKER | View broker-owned properties |
| `GET` | `/api/properties/{id}` | All roles | Get property details |
| `POST` | `/api/properties` | BROKER | Create a property draft |
| `PUT` | `/api/properties/{id}` | BROKER | Update an eligible property |
| `POST` | `/api/properties/{id}/submit` | BROKER | Submit property for approval |
| `GET` | `/api/admin/properties/pending` | ADMIN | View pending properties |
| `POST` | `/api/admin/properties/{id}/approve` | ADMIN | Approve a property |
| `POST` | `/api/admin/properties/{id}/reject` | ADMIN | Reject a property |

Property search supports `q`, `city`, `type`, `minPrice`, `maxPrice`, `page`, and `size`.

### Wallet and investments

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| `GET` | `/api/wallet` | INVESTOR | View wallet balance |
| `POST` | `/api/wallet/deposit` | INVESTOR | Deposit wallet funds |
| `GET` | `/api/wallet/ledger` | INVESTOR | View paginated ledger entries |
| `POST` | `/api/properties/{id}/investments` | INVESTOR | Purchase property units |
| `GET` | `/api/investments/mine` | INVESTOR | View personal investments |

### Sale, payouts, and portfolio

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| `POST` | `/api/properties/{id}/sale` | BROKER / ADMIN | Settle the sale of a funded property |
| `GET` | `/api/properties/{id}/payouts` | BROKER / ADMIN | View investor payouts |
| `GET` | `/api/portfolio` | INVESTOR | View portfolio and holdings |
| `GET` | `/api/admin/properties/{id}/reconciliation` | ADMIN | Reconcile sale and financial records |

The sale endpoint requires an `Idempotency-Key` header. Exact request and response DTOs are defined in the corresponding controller and DTO classes.

### API documentation

When the application is running, Swagger UI is available at:

`http://localhost:8080/swagger-ui.html`

---

## Getting Started

### Prerequisites

Install the following before running the application:

| Requirement | Version |
|---|---|
| Java JDK | 17 |
| Apache Maven | 3.9+ |
| Docker Desktop / Docker Engine | Recent version |
| Git | Recommended |

### 1. Clone the repository

```bash
git clone <YOUR_REPOSITORY_URL>
cd fractional-realestate-portal
```

Replace `<YOUR_REPOSITORY_URL>` with the Git repository URL.

### 2. Start PostgreSQL

The project includes a Docker Compose configuration for PostgreSQL 15.

```bash
docker compose up -d
```

Check that the database container is running:

```bash
docker compose ps
```

Default local database configuration:

| Setting | Value |
|---|---|
| Database | `fractional` |
| Username | `postgres` |
| Password | `postgres` |
| Host | `localhost` |
| Port | `5432` |

### 3. Run the Spring Boot application

From the directory containing `pom.xml`:

```bash
mvn clean install
mvn spring-boot:run
```

The backend starts at:

`http://localhost:8080`

Flyway applies the database migrations automatically at application startup.

### 4. Open the frontend

The frontend is served by Spring Boot from the static resources directory. Open:

`http://localhost:8080/`

You can also access the login page at:

`http://localhost:8080/login.html`

### 5. Stop the database

```bash
docker compose down
```

To remove the local database volume as well (this permanently deletes its stored data):

```bash
docker compose down -v
```

---

## Demo Accounts

The `demo` Spring profile seeds sample users for local evaluation.

| Role | Email | Password |
|---|---|---|
| ADMIN | `admin@demo.com` | `Admin@123` |
| BROKER | `broker@demo.com` | `Broker@123` |
| INVESTOR | `investor1@demo.com` | `Invest@123` |
| INVESTOR | `investor2@demo.com` | `Invest@123` |
| INVESTOR | `investor3@demo.com` | `Invest@123` |

The demo profile configures an initial wallet balance for seeded users. These credentials and development defaults are for local demonstration only. Do not use them in production.

---

## Testing and Verification

Run the complete Maven verification suite:

```bash
mvn clean verify
```

Run the payout calculator unit test:

```bash
mvn -Dtest=PayoutCalculatorTest test
```

Run the property state-machine test:

```bash
mvn -Dtest=PropertyStateMachineTest test
```

The project includes unit tests and Testcontainers-based integration tests. Integration tests that use PostgreSQL containers require Docker to be available.

---

## Project Structure

```text
fractional-realestate-portal/
├── docs/
│   ├── s1/
│   │   ├── README.md
│   │   └── PR_DESCRIPTION.md
│   └── s3/
│       ├── README.md
│       └── PR_DESCRIPTION.md
├── scripts/
│   └── demo.sh
├── src/
│   ├── main/
│   │   ├── java/com/ps12/fractional/
│   │   │   ├── auth/
│   │   │   ├── common/
│   │   │   │   ├── error/
│   │   │   │   ├── port/
│   │   │   │   └── security/
│   │   │   ├── config/
│   │   │   ├── investment/
│   │   │   ├── ledger/
│   │   │   ├── payout/
│   │   │   ├── portfolio/
│   │   │   ├── property/
│   │   │   ├── sale/
│   │   │   ├── seed/
│   │   │   ├── user/
│   │   │   └── wallet/
│   │   └── resources/
│   │       ├── db/migration/
│   │       ├── static/
│   │       │   ├── admin/
│   │       │   ├── broker/
│   │       │   ├── css/
│   │       │   ├── js/
│   │       │   ├── market/
│   │       │   ├── portfolio/
│   │       │   └── wallet/
│   │       ├── application.yml
│   │       └── application-demo.yml
│   └── test/
├── docker-compose.yml
├── pom.xml
└── README.md
```

---

## Project Summary

The Fractional Real Estate Investment Portal brings property listing, fractional investment, wallet accounting, sale settlement, and investor portfolio management into one application.

Its modular design separates the core foundation, property workflow, wallet and investment processing, and sale settlement. JWT-based role authorization, database transactions, idempotency, and payout reconciliation support reliable financial workflows.

**Built by the M1, S1, S2, and S3 team.**
