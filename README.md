# SocietyCrave

**Homemade food. Local chefs. Connected communities.**

A full-stack homemade food marketplace connecting residents and home chefs within residential societies.

![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-Backend-6DB33F) ![Angular](https://img.shields.io/badge/Angular-Frontend-DD0031) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Database-4169E1) ![MySQL](https://img.shields.io/badge/MySQL-Database-4479A1) ![Spring AI](https://img.shields.io/badge/Spring%20AI-Integration-6DB33F)

## Table of Contents

- [Overview](#overview)
- [Problem Statement](#problem-statement)
- [Project Objectives](#project-objectives)
- [Key Features](#key-features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Application Workflow](#application-workflow)
- [Application Snapshots](#application-snapshots)
- [Repository Structure](#repository-structure)
- [Database Design](#database-design)
- [Getting Started](#getting-started)
- [API Documentation](#api-documentation)
- [Security](#security)
- [Payment Integration](#payment-integration)
- [AI Integration](#ai-integration)
- [Testing](#testing)
- [Deployment](#deployment)
- [Project Demonstration](#project-demonstration)
- [Project Documentation](#project-documentation)
- [Limitations](#limitations)
- [Future Enhancements](#future-enhancements)
- [Project Team](#project-team)

## Overview

SocietyCrave is a full-stack web application designed to bring residents and home chefs together within residential societies. Residents can discover homemade meals, place orders and coordinate food pickup, while home chefs can manage their food listings, inventory and customer orders.

Unlike conventional food delivery platforms, SocietyCrave focuses on food prepared and sold within the same residential community. The platform aims to encourage local entrepreneurship and improve access to homemade food without relying on an external delivery network.

The application uses Angular and Spring Boot, with separate services and databases for identity management and marketplace operations. It integrates Google authentication, location-based society discovery, test-mode payments and AI-assisted food discovery.

## Problem Statement

Finding homemade food within a residential society often depends on personal contacts, messaging groups or informal recommendations. These methods make it difficult for residents to discover available meals, compare options, check availability and track orders.

Home chefs face similar challenges when promoting their food, managing inventory and coordinating multiple customer orders. SocietyCrave addresses these challenges through a society-specific marketplace with structured listings, order management, payment options and communication features.

## Project Objectives

- Provide a dedicated marketplace for homemade food within residential societies.
- Help residents discover meals prepared by home chefs in their community.
- Enable home chefs to manage listings, pricing, inventory and orders.
- Simplify order tracking and food pickup.
- Support secure authentication and role-based access control.
- Provide test-mode online payments and cash on pickup.
- Improve food discovery through AI-assisted recommendations.
- Provide administrative tools for platform management.

## Key Features

### Resident

| Feature | Description |
|---|---|
| Authentication | Google account sign-in |
| Society discovery | Map-based and manual society search |
| Membership | Join a society through self-declaration and unit information |
| Marketplace | Discover and filter food within the selected society |
| Ordering | Customization, order instructions, history and status tracking |
| Payments | Razorpay Test Mode and cash on pickup |
| Pickup | Secure pickup verification code |
| Engagement | Favourites, ratings, reviews, chat and notifications |
| AI assistant | Food recommendations and assisted search |
| Profile | Profile information and society management |

### Home Chef

Residents can register as home chefs and offer food within their residential societies.

- Chef profile and image management.
- Food listing creation, pricing, customization and image uploads.
- Inventory and availability management.
- Order acceptance, preparation tracking and pickup coordination.
- Customer communication and payment collection.
- Earnings and settlement information.
- AI-assisted listing descriptions and chef advice.

### Super Admin

- Platform-level user and society oversight.
- Society moderation and administrator account management.
- Administrative audit information and platform overview.
- Authorized access to marketplace administration.

### Marketplace Admin

- Chef, listing and order monitoring.
- Review and complaint moderation.
- Payment, refund and settlement oversight.
- Marketplace analytics and AI-assisted complaint summaries.

![Use case diagram](docs/architecture/02-Use-Case.png)

## Technology Stack

| Layer | Technologies |
|---|---|
| Frontend | Angular, TypeScript, HTML, CSS, Angular Router, HTTP Client |
| Backend | Java 17, Spring Boot, Spring MVC |
| Security | Spring Security, Google OAuth 2.0 / OpenID Connect, JWT, CSRF |
| Persistence | Spring Data JPA, Hibernate |
| Databases | PostgreSQL, MySQL |
| Schema migrations | Flyway |
| Communication | REST APIs, JSON |
| Maps | OpenStreetMap, Leaflet, Nominatim, Overpass API |
| Payments | Razorpay Test Mode |
| AI | Spring AI, Google Gemini |
| Testing | JUnit, Mockito, Angular tests, Postman, Newman |
| Build tools | Maven, npm, Angular CLI |
| Version control | Git, GitHub |

## System Architecture

SocietyCrave consists of an Angular frontend and two Spring Boot microservices. Each backend service owns its database and communicates through REST APIs rather than accessing another service's database directly.

![System architecture](docs/architecture/01-System-Architecture.png)

### Identity and Society Service

**Port:** 8081 · **Database:** PostgreSQL

Manages Google authentication, user profiles, JWT sessions, society discovery, society membership, administrator accounts and administrative auditing.

### Marketplace Service

**Port:** 8082 · **Database:** MySQL

Manages chef profiles, food listings, inventory, orders, payments, refunds, pickup verification, reviews, favourites, communication, complaints, settlements and AI-assisted operations.

### Service Communication

The frontend routes API requests to the appropriate service through a same-origin proxy. The Marketplace Service uses internal REST communication with the Identity and Society Service to validate membership and administrative sessions where required. Cross-service identifiers are logical references rather than cross-database foreign keys.

This separation keeps business responsibilities clear and allows each service to be maintained and tested independently.

## Application Workflow

### Resident Journey

1. Sign in using a Google account.
2. Discover or register a residential society and join through self-declaration.
3. Explore available food within the selected society.
4. Select a meal, customization options and payment method.
5. Place an order and track preparation.
6. Coordinate pickup and complete the required payment and verification steps.
7. Rate and review the completed order.

![Society joining flow](docs/architecture/04-Society-Joining.png)

### Home Chef Journey

A resident registers as a home chef, creates a profile, publishes food listings and specifies available quantities. The chef receives orders, accepts them, updates preparation status and coordinates food handover.

### Order Lifecycle

![Order lifecycle](docs/architecture/07-Order-Lifecycle.png)

| Status | Description |
|---|---|
| Pending Payment | Online payment awaits confirmation |
| Confirmed | Order has been confirmed |
| Accepted | Chef has accepted the order |
| Preparing | Food preparation is in progress |
| Ready for Pickup | Food is ready for handover |
| Fulfilled | Required payment and pickup steps are complete |
| Cancelled | Order has been cancelled under applicable business rules |

![Order interactions](docs/architecture/09-Order-Interactions.png)

## Application Snapshots

The application provides responsive interfaces for residents, home chefs and administrators, with light and dark appearance preferences.



## Repository Structure



```text
societycrave/
├── services/
│   ├── identity-service/
│   │   ├── src/main/java/
│   │   ├── src/main/resources/db/migration/
│   │   ├── src/test/
│   │   └── pom.xml
│   └── marketplace-service/
│       ├── src/main/java/
│       ├── src/main/resources/db/migration/
│       ├── src/test/
│       └── pom.xml
├── frontend/
│   ├── src/
│   ├── public/
│   ├── angular.json
│   ├── package.json
│   └── package-lock.json
├── docs/
│   └── architecture/
├── postman/
├── .env.example
├── .gitignore
└── README.md
```

## Database Design

### PostgreSQL — Identity and Society Service

Database: `societycrave_identity`

Stores user accounts, profile information, societies, memberships, administrator accounts, sessions and audit information.

![PostgreSQL conceptual ER diagram](docs/architecture/05-PostgreSQL-ER.png)

### MySQL — Marketplace Service

Database: `societycrave_marketplace`

Stores chef profiles, listings, inventory, orders, payments, refunds, settlements, reviews, favourites, messages, notifications and complaints.

![MySQL conceptual ER diagram](docs/architecture/06-MySQL-ER.png)

The diagrams describe conceptual relationships. The physical schemas are defined by the Flyway migrations in each service's `src/main/resources/db/migration/` directory.

## Getting Started

### Prerequisites

Java 17, Maven 3.9 or compatible, Node.js and npm compatible with the Angular package requirements, PostgreSQL, MySQL and Git. Google OAuth credentials are required for normal resident login. Razorpay test credentials and a Gemini API key are needed for their respective external integrations.

### 1. Clone the repository

```bash
git clone https://github.com/Raghav-124/societycrave.git
cd societycrave
```

### 2. Verify development tools

```bash
java -version
mvn -version
node -v
npm -v
psql --version
mysql --version
```

Ensure Maven uses Java 17.

### 3. Configure PostgreSQL

Using an account with database and role creation privileges, run the following SQL for a new local installation:

```sql
CREATE ROLE societycrave_identity_app WITH LOGIN PASSWORD 'replace_with_strong_password';
CREATE DATABASE societycrave_identity OWNER societycrave_identity_app;
```

### 4. Configure MySQL

Using a database administrator account, run the following SQL for a new local installation:

```sql
CREATE DATABASE societycrave_marketplace CHARACTER SET utf8mb4;
CREATE USER 'societycrave_marketplace_app'@'localhost' IDENTIFIED BY 'replace_with_strong_password';
GRANT ALL PRIVILEGES ON societycrave_marketplace.* TO 'societycrave_marketplace_app'@'localhost';
```

Flyway applies the application schema migrations when each service starts. Do not recreate or reset existing databases.

### 5. Configure environment variables

Refer to `.env.example` for supported settings. Store real values in a private shell configuration outside the repository.

```bash
export IDENTITY_DB_URL='jdbc:postgresql://localhost:5432/societycrave_identity'
export IDENTITY_DB_USERNAME='societycrave_identity_app'
export IDENTITY_DB_PASSWORD='replace_with_password'
export MARKETPLACE_DB_URL='jdbc:mysql://localhost:3306/societycrave_marketplace?serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true'
export MARKETPLACE_DB_USERNAME='societycrave_marketplace_app'
export MARKETPLACE_DB_PASSWORD='replace_with_password'
export GOOGLE_CLIENT_ID='replace_with_client_id'
export GOOGLE_CLIENT_SECRET='replace_with_client_secret'
export JWT_ISSUER='http://localhost:8081'
export JWT_AUDIENCE='societycrave-marketplace'
export JWT_SHARED_SECRET='replace_with_secure_random_secret'
export FRONTEND_ORIGIN='http://localhost:4200'
export COOKIE_SECURE='false'
export MARKETPLACE_SERVICE_USERNAME='marketplace-service'
export MARKETPLACE_SERVICE_PASSWORD='replace_with_secure_password'
export ADMIN_BOOTSTRAP_ENABLED='false'
export SC_DEV_TEST_AUTH_ENABLED='false'
```

Generate a random signing secret with `openssl rand -hex 32`. Both services must receive matching JWT configuration. Load the private configuration in each backend terminal before startup:

```bash
source /path/to/local-environment.sh
```

Spring Boot does not automatically load an arbitrary root-level `.env` file. Never commit real credentials, session cookies or signing secrets. Use secure cookies for HTTPS deployment.

### 6. Configure Google OAuth

In the [Google Cloud Console](https://console.cloud.google.com/), configure application branding and audience, then create a Web application OAuth client.

| Setting | Local value |
|---|---|
| Authorized JavaScript origin | `http://localhost:4200` |
| Authorized redirect URI | `http://localhost:4200/login/oauth2/code/google` |

Add permitted test users if the application is in Testing mode. Supply the client ID and secret through environment variables. For public access, configure the matching HTTPS origin and callback URI and satisfy Google's applicable publishing requirements.

### 7. Configure Razorpay Test Mode (optional)

```bash
export RAZORPAY_ENABLED='true'
export RAZORPAY_KEY_ID='replace_with_test_key_id'
export RAZORPAY_KEY_SECRET='replace_with_test_key_secret'
export RAZORPAY_WEBHOOK_SECRET='replace_with_webhook_secret'
```

Use test credentials only. Configure the matching webhook endpoint and secret for webhook testing. Disable the integration when it is not needed; cash on pickup remains an alternative.

### 8. Configure Google Gemini (optional)

Obtain an API key from [Google AI Studio](https://aistudio.google.com/).

```bash
export GEMINI_ENABLED='true'
export GEMINI_API_KEY='replace_with_api_key'
```

Select a supported model through the application configuration. Supported deterministic fallback operations remain available when the provider cannot respond.

### 9. Start the Identity and Society Service

From the repository root, in a terminal with the environment loaded:

```bash
cd services/identity-service
mvn spring-boot:run
```

### 10. Start the Marketplace Service

From the repository root, in a separate terminal with the environment loaded:

```bash
cd services/marketplace-service
mvn spring-boot:run
```

### 11. Start the Angular frontend

From the repository root, in another terminal:

```bash
cd frontend
npm ci
npm start
```

Open [http://localhost:4200](http://localhost:4200). Sign in and join a society to access the marketplace.

### Application Ports

| Component | Default port |
|---|---:|
| Angular | 4200 |
| Identity and Society Service | 8081 |
| Marketplace Service | 8082 |
| PostgreSQL | 5432 |
| MySQL | 3306 |

## API Documentation

The application exposes REST APIs using JSON and multipart requests for supported image uploads. Identity APIs cover authentication, profiles, societies, memberships and administrator accounts. Marketplace APIs cover chefs, listings, orders, payments, refunds, pickup, reviews, favourites, chat, notifications, complaints and AI.

### Representative frontend-facing endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/auth/csrf` | Obtain CSRF information |
| GET | `/api/auth/me` | Current user information |
| POST | `/api/auth/profile-photo` | Upload profile photo |
| POST | `/api/admin/auth/login` | Administrator sign-in |
| GET | `/api/admin/auth/me` | Administrator session |
| POST | `/api/admin/auth/logout` | Administrator sign-out |
| GET | `/api/admin/accounts` | Administrator account list |
| GET | `/api/admin/identity/overview` | Identity administration overview |
| GET | `/api/admin/marketplace/overview` | Marketplace administration overview |
| POST | `/api/ai/recommendations` | Food recommendations |
| POST | `/api/ai/search` | Assisted search |
| POST | `/api/ai/listing-description` | Listing description assistance |
| POST | `/api/ai/chef-advice` | Chef advice |
| POST | `/api/ai/chat` | Food assistant |

Common responses include 200 (success), 201 (created), 204 (no content), 400 (invalid request), 401 (authentication required), 403 (access denied), 404 (not found), 409 (conflict), 413 (content too large) and 429 (rate limit).

Import the sanitized Postman collection and configure the local base URL. Protected requests require the appropriate session and CSRF information.

**Postman collection:** [SocietyCrave REST API Collection](postman/SocietyCrave-Local.postman_collection.json)

## Security

![Authentication flow](docs/architecture/03-Authentication.png)

Residents authenticate through Google OAuth/OpenID Connect. Administrator authentication uses separate credentials and sessions. JWT-based sessions, protected cookies, CSRF checks and backend authorization protect application operations.

| Role | Access |
|---|---|
| RESIDENT | Society membership and marketplace functionality |
| CHEF | Chef profile, listings and order processing |
| ADMIN | Platform-level administration |
| MARKETPLACE_ADMIN | Marketplace administration |

Marketplace access is restricted by society membership and resource ownership. Backend validation enforces inventory constraints, permitted order transitions and payment and pickup requirements. Credentials are supplied through environment variables. Administrator bootstrap and developer-only authentication must be disabled in public environments.

![Administrator management diagram](docs/architecture/11-Admin-Management.png)

## Payment Integration

![Payment flow](docs/architecture/08-Payment-Flow.png)

### Razorpay Test Mode

The application creates a payment order, validates provider payment information on the backend and confirms eligible orders after successful verification. Signed webhook handling and reconciliation mechanisms support payment reliability. Test Mode does not deduct real money.

### Cash on Pickup

The chef records cash collection during handover. The order is fulfilled after payment and pickup requirements are satisfied.

### Inventory and Pickup

Transactional inventory updates and database locking help prevent overselling. Cancellation and stock restoration depend on order status and business rules. Pickup verification uses a time-limited code with attempt restrictions.

## AI Integration

![AI integration](docs/architecture/10-AI-Integration.png)

Spring AI connects the Marketplace Service with Google Gemini for food recommendations, assisted search, listing descriptions, chef advice, food assistant conversations and administrative complaint summaries.

The service supplies authorized marketplace context and validates responses. AI suggestions do not independently modify orders, inventory or payments. Request limits and deterministic fallback behaviour are available for supported operations.

## Testing

JUnit and Mockito cover backend business logic and security-related components. Angular tests cover frontend components, services and selected interactions. Postman and Newman support API-level verification.

### Run automated tests

Run each command from the repository root in its own terminal:

```bash
(cd services/identity-service && mvn test)
(cd services/marketplace-service && mvn test)
(cd frontend && npm ci && npm test -- --watch=false)
```

### Recorded automated results

| Module | Passed | Skipped |
|---|---:|---:|
| Identity and Society Service | 92 | 0 |
| Marketplace Service | 113 | 1 |
| Angular | 100 | 0 |
| Total | 305 | 1 |

These are recorded results from separate development verification runs, not a fresh combined execution. The skipped test concerns optional external AI provider verification.

### Functional verification

Selected authenticated local workflows covered authorization, CSRF, order quantity validation, inventory availability, bounded concurrent ordering, cancellation, pickup verification, image ownership, duplicate reviews and supported AI fallback behaviour.

Full external Google OAuth, Razorpay checkout and webhook delivery, and administrative end-to-end workflows require additional verification. API collection results are separate from the automated test counts above.

### Production builds

```bash
(cd services/identity-service && mvn clean package)
(cd services/marketplace-service && mvn clean package)
(cd frontend && npm ci && npm run build -- --configuration production)
```

## Deployment

![Proposed deployment architecture](docs/architecture/12-Proposed-Deployment.png)

The application can be configured for public HTTPS access through a reverse proxy or tunnel. The deployment requires both backend services, their databases, a frontend server, secure environment configuration and matching Google OAuth callback settings.

Expose only the frontend and required public API routes. Keep databases and internal service interfaces private. Disable developer-only authentication and administrator bootstrap before exposing the application.

A local ngrok demonstration depends on the host computer, databases, application services and tunnel remaining active. It is not equivalent to continuously available independent cloud hosting.

<!-- Assigned but not yet verified live URL: https://clock-entree-keenness.ngrok-free.dev . Publish a clickable live link only after secure public access and authentication checks pass. -->

## Project Demonstration

The demonstration is intended to show actual resident and chef workflows and available administrative functionality, including food discovery, ordering, inventory management, order tracking and AI assistance.

<!-- Insert the final verified demonstration video link. Describe only workflows actually shown. -->

## Project Documentation

The technical documentation covers application requirements, architecture, database design, implementation, security, testing and deployment configuration.

| Diagram | Link |
|---|---|
| System architecture | [View](docs/architecture/01-System-Architecture.png) |
| Use case | [View](docs/architecture/02-Use-Case.png) |
| Authentication | [View](docs/architecture/03-Authentication.png) |
| Society joining | [View](docs/architecture/04-Society-Joining.png) |
| PostgreSQL ER | [View](docs/architecture/05-PostgreSQL-ER.png) |
| MySQL ER | [View](docs/architecture/06-MySQL-ER.png) |
| Order lifecycle | [View](docs/architecture/07-Order-Lifecycle.png) |
| Payment flow | [View](docs/architecture/08-Payment-Flow.png) |
| Order interactions | [View](docs/architecture/09-Order-Interactions.png) |
| AI integration | [View](docs/architecture/10-AI-Integration.png) |
| Admin management | [View](docs/architecture/11-Admin-Management.png) |
| Proposed deployment | [View](docs/architecture/12-Proposed-Deployment.png) |
| Identity class diagram | [View](docs/architecture/Identity-Class-Diagram.png) |
| Marketplace class diagram | [View](docs/architecture/Marketplace-Class-Diagram.png) |

### Identity Service Class Diagram

![Identity Service class diagram](docs/architecture/Identity-Class-Diagram.png)

### Marketplace Service Class Diagram

![Marketplace Service class diagram](docs/architecture/Marketplace-Class-Diagram.png)

<!-- Insert the approved final project report link after checking its contents and filename. -->

## Limitations

- Society membership relies on self-declaration rather than independent residential address verification.
- Online payments use Razorpay Test Mode.
- AI functionality depends on provider availability and usage limits.
- Settlement processing includes manual administrative operations.
- Food handover is coordinated directly between residents and chefs.
- Tunnel-based hosting depends on the host system remaining available.
- Complete external integration verification requires configured provider environments.

## Future Enhancements

- Improved residential membership verification.
- Personalized recommendations and demand forecasting.
- Advanced marketplace analytics and notification preferences.
- Improved accessibility and cross-browser coverage.
- Dedicated mobile application.
- Independent cloud hosting and production payment integration, subject to applicable requirements.

## Project Team

- Raghav Agrawal
- Pratham Gupta
- Neelesh Mishra
- Sujal Patidar

SocietyCrave was developed as a Java Full Stack capstone project, bringing together frontend development, backend engineering, relational databases, application security, REST API integration and software testing.


---

**SocietyCrave — Homemade food. Local chefs. Connected communities.**
