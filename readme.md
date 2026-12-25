# User Service

## Overview

The `user-service` is the identity and authentication backbone of the Fintech Banking Platform. Every other service depends on it for user verification, authentication, and authorization.

**Port:** `8081`  
**Database:** `fintech_user_db` (MySQL via Docker on port 3307)  
**GitHub:** `https://github.com/Bibhu-creator/fintech-user-service`

---

## Table of Contents

1. [Business Requirements](#business-requirements)
2. [Architecture](#architecture)
3. [Tech Stack](#tech-stack)
4. [Project Structure](#project-structure)
5. [Database Schema](#database-schema)
6. [API Reference](#api-reference)
7. [Design Patterns](#design-patterns)
8. [Security](#security)
9. [Configuration](#configuration)
10. [Running Locally](#running-locally)
11. [Testing with Bruno](#testing-with-bruno)
12. [Error Codes](#error-codes)
13. [KYC Flow](#kyc-flow)
14. [Internal APIs](#internal-apis)
15. [Future Enhancements](#future-enhancements)

---

## Business Requirements

### What this service does

- **User registration** — new users register with name, email, phone, password
- **Authentication** — login with email + password, returns JWT token
- **KYC verification** — users upload identity documents (Aadhaar, PAN, Passport, Driving License) for verification before they can use banking features
- **Profile management** — users can update their profile and change password
- **Admin operations** — admins can list, suspend, activate, and close user accounts
- **Internal APIs** — other services call these to check user status and roles

### User lifecycle

```
Register → status = PENDING
Login    → can login but cannot use banking features
Upload KYC document → KycStatus = PENDING
Admin verifies KYC → KycStatus = VERIFIED → UserStatus = ACTIVE
User can now open accounts, transfer money, apply for loans
```

### User statuses

| Status | Meaning |
|--------|---------|
| PENDING | Registered but KYC not complete |
| ACTIVE | KYC verified, can use all features |
| SUSPENDED | Temporarily blocked by admin |
| CLOSED | Permanently closed, irreversible |

---

## Architecture

### Layer structure

```
controller/     → REST endpoints (thin layer, no business logic)
service/        → Business logic (interface + implementation)
repository/     → Database access (Spring Data JPA)
domain/         → JPA entities (User, Role, Permission, KycDocument)
dto/            → Request and response objects
exception/      → Custom exceptions extending BaseException
security/       → JWT generation and validation
config/         → Spring Security, BCrypt configuration
service/adapter → StorageService implementations (Local, S3)
```

### How it connects to other services

```
account-service  → calls GET /api/v1/internal/users/{id}/status
                   before opening any account
                   user must be ACTIVE

loan-service     → calls GET /api/v1/internal/users/{id}/roles
                   to check if user has RELATIONSHIP_MANAGER role
                   for loan approval

notification-service → consumes Kafka events (Sprint 3)
                       user.registered, user.kyc.completed

audit-service    → consumes ALL Kafka events (Sprint 3)
                   permanent audit trail
```

---

## Tech Stack

| Technology | Version | Purpose |
|------------|---------|---------|
| Java | 17 | Primary language |
| Spring Boot | 3.2.5 | Application framework |
| Spring Security | 6.x | Authentication and authorization |
| Spring Data JPA | 3.x | Database access layer |
| MySQL | 8.0 (Docker) | Primary database |
| Liquibase | 4.x | Database schema migrations |
| JJWT | 0.12.5 | JWT token generation and validation |
| BCrypt | Spring Security | Password hashing |
| Lombok | 1.18.32 | Boilerplate reduction |
| Jackson XML | 2.17.1 | JSON to XML transformation (KYC integration) |
| HikariCP | Spring Boot default | Database connection pooling |
| Maven | 3.9.15 | Build tool |

---

## Project Structure

```
fintech-user-service/
├── src/main/java/com/fintech/user/
│   ├── UserServiceApplication.java
│   ├── config/
│   │   └── AppConfig.java              → BCrypt + SecurityFilterChain
│   ├── controller/
│   │   ├── AuthController.java         → /api/v1/auth/*
│   │   ├── UserController.java         → /api/v1/users/*
│   │   ├── KycController.java          → /api/v1/kyc/*
│   │   ├── AdminController.java        → /api/v1/admin/*
│   │   └── InternalUserController.java → /api/v1/internal/users/*
│   ├── domain/
│   │   ├── User.java                   → users table
│   │   ├── UserStatus.java             → PENDING, ACTIVE, SUSPENDED, CLOSED
│   │   ├── Role.java                   → roles table
│   │   ├── Permission.java             → permissions table
│   │   ├── KycDocument.java            → kyc_documents table
│   │   └── KycStatus.java              → PENDING, VERIFIED, REJECTED
│   ├── dto/
│   │   ├── request/
│   │   │   ├── RegisterRequest.java
│   │   │   ├── LoginRequest.java
│   │   │   ├── UpdateProfileRequest.java
│   │   │   ├── ChangePasswordRequest.java
│   │   │   └── KycUploadRequest.java
│   │   └── response/
│   │       ├── UserResponse.java
│   │       ├── AuthResponse.java
│   │       ├── KycResponse.java
│   │       ├── UserPageResponse.java
│   │       ├── UserStatusResponse.java
│   │       └── UserRolesResponse.java
│   ├── exception/
│   │   ├── GlobalExceptionHandler.java
│   │   ├── UserAlreadyExistsException.java
│   │   ├── InvalidCredentialsException.java
│   │   ├── UserException.java
│   │   └── KycException.java
│   ├── repository/
│   │   ├── UserRepository.java
│   │   └── KycRepository.java
│   ├── security/
│   │   └── JwtService.java             → generate, validate, extract JWT
│   ├── service/
│   │   ├── UserService.java            → interface
│   │   ├── KycService.java             → interface
│   │   ├── StorageService.java         → interface (Adapter pattern)
│   │   └── impl/
│   │       ├── UserServiceImpl.java
│   │       └── KycServiceImpl.java
│   └── service/adapter/
│       └── LocalStorageAdapter.java    → saves files to local disk (dev)
├── src/main/resources/
│   ├── application.yml
│   └── db/changelog/
│       ├── db.changelog-master.xml
│       ├── v1__create_users.sql        → users table + indexes
│       ├── v2__create_roles.sql        → roles, permissions, seed data
│       └── v3__create_kyc.sql          → kyc_documents table
└── bruno/                              → API test collection
    ├── bruno.json
    ├── environments/local.bru
    ├── auth/
    │   ├── register.bru
    │   └── login.bru
    ├── kyc/
    │   ├── upload-document.bru
    │   ├── get-status.bru
    │   ├── verify-document.bru
    │   └── reject-document.bru
    ├── users/
    │   ├── get-profile.bru
    │   ├── update-profile.bru
    │   └── change-password.bru
    ├── admin/
    │   ├── get-all-users.bru
    │   ├── get-user-by-id.bru
    │   ├── suspend-user.bru
    │   ├── activate-user.bru
    │   └── close-user.bru
    └── internal/
        ├── get-user-status.bru
        └── get-user-roles.bru
```

---

## Database Schema

### users table

```sql
CREATE TABLE users (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    email             VARCHAR(255)  NOT NULL UNIQUE,
    phone_number      VARCHAR(20)   NOT NULL UNIQUE,
    password_hash     VARCHAR(255)  NOT NULL,      -- BCrypt hashed, never plain text
    first_name        VARCHAR(100)  NOT NULL,
    last_name         VARCHAR(100)  NOT NULL,
    date_of_birth     DATE,
    status            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    is_mfa_enabled    BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for fast login and registration checks
CREATE INDEX idx_users_email  ON users (email);
CREATE INDEX idx_users_phone  ON users (phone_number);
CREATE INDEX idx_users_status ON users (status);
```

### roles and permissions tables

```sql
CREATE TABLE roles (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE permissions (
    id       INT AUTO_INCREMENT PRIMARY KEY,
    name     VARCHAR(100) NOT NULL UNIQUE,   -- e.g. LOAN_APPROVE
    resource VARCHAR(50)  NOT NULL,           -- e.g. LOAN
    action   VARCHAR(50)  NOT NULL            -- e.g. APPROVE
);

CREATE TABLE user_roles (
    user_id     BIGINT  NOT NULL,
    role_id     INT     NOT NULL,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE role_permissions (
    role_id       INT NOT NULL,
    permission_id INT NOT NULL,
    PRIMARY KEY (role_id, permission_id)
);
```

### Seeded roles

| Role | Description |
|------|-------------|
| CUSTOMER | Standard bank customer |
| RELATIONSHIP_MANAGER | Handles loan approvals |
| ADMIN | Full platform access |

### kyc_documents table

```sql
CREATE TABLE kyc_documents (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT       NOT NULL,
    doc_type         VARCHAR(50)  NOT NULL,   -- AADHAAR, PAN, PASSPORT, DRIVING_LICENSE
    doc_number       VARCHAR(100) NOT NULL,
    file_key         VARCHAR(500) NOT NULL,   -- storage key, not full path
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    rejection_reason VARCHAR(500),
    verified_at      TIMESTAMP,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id)
);
```

---

## API Reference

### Authentication APIs

#### POST /api/v1/auth/register

Register a new user.

**Request:**
```json
{
  "firstName": "Bibhu",
  "lastName": "Creator",
  "email": "bibhu@fintech.com",
  "phoneNumber": "9876543210",
  "password": "Test@1234"
}
```

**Validation rules:**
- `email` — valid email format, unique
- `phoneNumber` — 10-digit Indian mobile (starts with 6-9), unique
- `password` — min 8 chars, must contain uppercase, lowercase, digit, special character

**Response (201 Created):**
```json
{
  "success": true,
  "data": {
    "id": 1,
    "firstName": "Bibhu",
    "lastName": "Creator",
    "email": "bibhu@fintech.com",
    "phoneNumber": "9876543210",
    "status": "PENDING",
    "createdAt": "2026-10-17T14:00:00Z"
  },
  "timestamp": "2026-10-17T14:00:00Z"
}
```

---

#### POST /api/v1/auth/login

Login with email and password. Returns JWT token.

**Request:**
```json
{
  "email": "bibhu@fintech.com",
  "password": "Test@1234"
}
```

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzM4NCJ9...",
    "tokenType": "Bearer",
    "expiresIn": 1800,
    "user": {
      "id": 1,
      "firstName": "Bibhu",
      "email": "bibhu@fintech.com",
      "status": "PENDING"
    }
  },
  "timestamp": "2026-10-17T14:00:00Z"
}
```

**Notes:**
- Token expires in 30 minutes (1800 seconds)
- Both wrong email and wrong password return same error (security best practice)
- Error: `INVALID_CREDENTIALS` with HTTP 401

---

### KYC APIs

#### POST /api/v1/kyc/upload

Upload a KYC document. Accepts multipart form data.

**Request (multipart/form-data):**
```
userId:    3
docType:   AADHAAR
docNumber: 1234-5678-9012
file:      [PDF/JPG/JPEG/PNG, max 5MB]
```

**Validation:**
- `docType` must be one of: `AADHAAR`, `PAN`, `PASSPORT`, `DRIVING_LICENSE`
- File must be PDF, JPG, JPEG, or PNG
- File size max 5MB
- User must be PENDING (not SUSPENDED, CLOSED, or already ACTIVE)
- Only one PENDING document allowed at a time

**Response (201 Created):**
```json
{
  "success": true,
  "data": {
    "id": 1,
    "userId": 3,
    "docType": "AADHAAR",
    "docNumber": "1234-5678-9012",
    "status": "PENDING",
    "createdAt": "2026-10-17T14:00:00Z"
  }
}
```

---

#### GET /api/v1/kyc/status?userId={userId}

Get all KYC documents for a user.

---

#### PUT /api/v1/kyc/{documentId}/verify?adminUserId={adminId}

Admin verifies a KYC document. User status changes to ACTIVE.

**Notes:**
- Only PENDING documents can be verified
- Automatically activates the user account
- `adminUserId` will be extracted from JWT token in Sprint 2

---

#### PUT /api/v1/kyc/{documentId}/reject?adminUserId={adminId}&reason={reason}

Admin rejects a KYC document. User can re-upload.

**Notes:**
- Only PENDING documents can be rejected
- Rejection reason is mandatory
- User status remains PENDING, can upload again

---

### User Profile APIs

#### GET /api/v1/users/me?userId={userId}

Get current user's profile.

#### PUT /api/v1/users/profile?userId={userId}

Update profile (firstName, lastName, phoneNumber).

**Notes:**
- User must be ACTIVE to update profile
- Phone number uniqueness validated

#### PUT /api/v1/users/change-password?userId={userId}

Change password.

**Request:**
```json
{
  "currentPassword": "Test@1234",
  "newPassword": "NewPass@5678",
  "confirmPassword": "NewPass@5678"
}
```

**Validation:**
- Current password must be correct
- New password cannot be same as current
- Confirm password must match new password

---

### Admin APIs

#### GET /api/v1/admin/users?page=0&size=20&status=ACTIVE

List all users with pagination.

**Query params:**
- `page` — page number (default 0)
- `size` — page size (default 20)
- `status` — optional filter by status

**Response includes:**
```json
{
  "users": [...],
  "totalElements": 1000,
  "totalPages": 50,
  "currentPage": 0,
  "pageSize": 20,
  "hasNext": true,
  "hasPrevious": false
}
```

#### GET /api/v1/admin/users/{id}

Get specific user details.

#### PUT /api/v1/admin/users/{id}/suspend?adminUserId={adminId}

Suspend a user. Only ACTIVE or PENDING users can be suspended.

#### PUT /api/v1/admin/users/{id}/activate?adminUserId={adminId}

Re-activate a SUSPENDED user.

#### PUT /api/v1/admin/users/{id}/close?adminUserId={adminId}

Permanently close a user account. Irreversible.

---

### Internal APIs

> These endpoints are called by other microservices only. Not exposed to end clients.

#### GET /api/v1/internal/users/{id}/status

Called by `account-service` before opening an account.

**Response:**
```json
{
  "success": true,
  "data": {
    "userId": 3,
    "status": "ACTIVE",
    "isActive": true,
    "canTransact": true
  }
}
```

#### GET /api/v1/internal/users/{id}/roles

Called by `loan-service` to check user roles and permissions.

**Response:**
```json
{
  "success": true,
  "data": {
    "userId": 3,
    "roles": ["CUSTOMER"],
    "permissions": ["ACCOUNT_VIEW", "ACCOUNT_CREATE", "LOAN_APPLY"]
  }
}
```

---

## Design Patterns

### 1. DTO Pattern
**Where:** `RegisterRequest`, `LoginRequest`, `UserResponse`, `AuthResponse`, `KycResponse`  
**Why:** Separates internal entity from API contract. Client can never set `status`, `roles`, or `passwordHash` directly. `UserResponse` never exposes `passwordHash`.

### 2. Repository Pattern
**Where:** `UserRepository`, `KycRepository`  
**Why:** Abstracts database access. Service depends on interface. Spring Data JPA generates SQL from method names. Easy to mock in unit tests.

### 3. Builder Pattern
**Where:** `@Builder` on all entities and DTOs  
**Why:** User entity has 11 fields. Builder makes each field explicit by name — prevents swapping `email` and `phoneNumber` accidentally.

### 4. Factory Method Pattern
**Where:** `ApiResponse.success()`, `ApiResponse.error()`, `ErrorResponse.ofValidation()`  
**Why:** Every endpoint uses factory methods. Guaranteed correct construction — `success()` always sets `success=true` and timestamp. Impossible to misconfigure.

### 5. Template Method Pattern
**Where:** `BaseException` → `UserAlreadyExistsException`, `InvalidCredentialsException`, `UserException`, `KycException`  
**Why:** `GlobalExceptionHandler` has ONE method that handles ALL business exceptions. Add new exception → zero changes to handler.

### 6. Adapter Pattern
**Where:** `StorageService` interface → `LocalStorageAdapter`  
**Why:** KYC document storage is abstracted behind interface. Dev uses local disk (no AWS needed). Production uses S3. Zero changes to `KycService` when switching.

---

## Security

### Password hashing
- BCrypt with random salt
- One-way hash — cannot be reversed
- `passwordEncoder.encode()` on registration
- `passwordEncoder.matches()` on login
- **Never stored as plain text**

### JWT tokens
- Algorithm: HS384
- Payload: `sub` (email), `userId`, `iat`, `exp`
- Expiry: 30 minutes (1800 seconds)
- Secret key configured in `application.yml`
- **Never put sensitive data in JWT payload**

### Error message security
- Wrong email and wrong password return identical error: `INVALID_CREDENTIALS`
- Attacker learns nothing about whether the email exists

### What is NOT in JWT payload
- Password
- Full user details
- Roles (added in Sprint 2)

---

## Configuration

### application.yml key settings

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3307/fintech_user_db
    username: fintech_app       # Docker MySQL user
    password: fintech_pass      # Docker MySQL password
  jpa:
    hibernate:
      ddl-auto: update          # validate in production
  liquibase:
    enabled: true               # schema managed by Liquibase

server:
  port: 8081

jwt:
  secret: 404E635266...         # 256-bit key — use env variable in production
  expiration-ms: 1800000        # 30 minutes

storage:
  local:
    base-path: C:/fintech-uploads  # KYC files saved here in dev

eureka:
  client:
    enabled: false              # enabled in Sprint 2
```

### Environment variables (production)

```bash
DB_USERNAME=fintech_app
DB_PASSWORD=<secret>
JWT_SECRET=<256-bit-key>
STORAGE_TYPE=s3
AWS_BUCKET_NAME=fintech-kyc-prod
```

---

## Running Locally

### Prerequisites

```
Java 17 (Oracle JDK or Eclipse Temurin)
Maven 3.9.15
Docker Desktop 4.75+
IntelliJ IDEA
Bruno API client
```

### Step 1 — Start Docker infrastructure

```bash
cd C:/projects/fintech-platform
docker compose up -d
```

Verify containers running:
```bash
docker compose ps
```

Expected: MySQL (3307), Redis (6379), Kafka (9092), Zookeeper (2181), Kafka UI (8090), Zipkin (9411)

### Step 2 — Build common module

```bash
cd C:/projects/fintech-platform
mvn clean install -DskipTests
```

### Step 3 — Run user-service

```bash
cd C:/projects/fintech-user-service
mvn clean install -DskipTests
```

Then run `UserServiceApplication` from IntelliJ or:
```bash
mvn spring-boot:run
```

### Step 4 — Verify startup

Look for in console:
```
Liquibase: Running Changeset: v1__create_users.sql
Liquibase: Running Changeset: v2__create_roles.sql
Liquibase: Running Changeset: v3__create_kyc.sql
Started UserServiceApplication in x seconds
```

### Step 5 — Verify health

```bash
curl http://localhost:8081/actuator/health
```

Expected: `{"status":"UP"}`

---

## Testing with Bruno

### Setup

1. Open Bruno
2. Click **Open Collection**
3. Navigate to `C:/projects/fintech-user-service/bruno`
4. Select the `bruno` folder
5. Select **local** environment (top right)

### Test sequence

```
1. Register new user
2. Login → copy accessToken from response
3. Upload KYC document
4. Verify KYC document (admin)
5. Check user status → should be ACTIVE
6. Get profile
7. Update profile
8. Change password
9. Admin — list all users
10. Internal — check user status
```

### Common test data

```
Test user:
  email: bibhu@fintech.com
  password: Test@1234
  phoneNumber: 9876543210

Admin user ID: 1 (use for adminUserId params)

KYC document types: AADHAAR, PAN, PASSPORT, DRIVING_LICENSE
```

---

## Error Codes

| Error Code | HTTP Status | Meaning |
|------------|-------------|---------|
| `USER_ALREADY_EXISTS` | 409 | Email or phone already registered |
| `INVALID_CREDENTIALS` | 401 | Wrong email or password |
| `USER_NOT_FOUND` | 404 | User ID does not exist |
| `WRONG_PASSWORD` | 400 | Current password incorrect |
| `SAME_PASSWORD` | 400 | New password same as current |
| `PASSWORD_MISMATCH` | 400 | Confirm password does not match |
| `DUPLICATE_PHONE` | 409 | Phone number already in use |
| `ACCOUNT_NOT_ACTIVE` | 403 | User must be ACTIVE for this operation |
| `KYC_DOCUMENT_NOT_FOUND` | 404 | KYC document ID does not exist |
| `KYC_PENDING_EXISTS` | 409 | Already has pending document under review |
| `KYC_INVALID_FILE_TYPE` | 400 | File must be PDF, JPG, JPEG, or PNG |
| `KYC_FILE_TOO_LARGE` | 400 | File exceeds 5MB limit |
| `KYC_INVALID_STATUS_TRANSITION` | 400 | Cannot change KYC status (e.g. verify a VERIFIED doc) |
| `KYC_USER_NOT_ELIGIBLE` | 403 | User is SUSPENDED, CLOSED, or already ACTIVE |
| `KYC_UPLOAD_FAILED` | 500 | Storage error during file upload |
| `VALIDATION_FAILED` | 400 | Request validation failed (see fieldErrors) |
| `INTERNAL_SERVER_ERROR` | 500 | Unexpected error (check server logs) |

---

## KYC Flow

```
┌─────────────┐     POST /kyc/upload      ┌──────────────────┐
│    User     │ ─────────────────────────► │  kyc_documents   │
│  PENDING    │                            │  status: PENDING │
└─────────────┘                            └────────┬─────────┘
                                                    │
                                         Admin reviews document
                                                    │
                              ┌─────────────────────┴──────────────────────┐
                              │                                             │
                    PUT /kyc/{id}/verify                        PUT /kyc/{id}/reject
                              │                                             │
                    ┌─────────▼──────────┐                    ┌────────────▼──────────┐
                    │  KycStatus:        │                    │  KycStatus:           │
                    │  VERIFIED          │                    │  REJECTED             │
                    │  UserStatus:ACTIVE │                    │  User can re-upload   │
                    └────────────────────┘                    └───────────────────────┘
```

---

## Internal APIs

### How account-service uses this

```java
// In account-service — FeignClient (Sprint 2)
@FeignClient(name = "user-service")
public interface UserServiceClient {

    @GetMapping("/api/v1/internal/users/{id}/status")
    UserStatusResponse getUserStatus(@PathVariable Long id);
}

// In account-service — before opening account
UserStatusResponse status = userServiceClient.getUserStatus(userId);
if (!status.isActive()) {
    throw new RuntimeException("User must be ACTIVE to open an account");
}
```

### Security note (Sprint 2)

Internal endpoints will be protected with a service-to-service security header in Sprint 2. Only registered microservices with the correct internal API key can call these endpoints.

---

## Future Enhancements

### Sprint 2 — Security
- [ ] JWT filter on all protected endpoints
- [ ] `@PreAuthorize("hasRole('ADMIN')")` on admin endpoints
- [ ] Extract `adminUserId` from JWT token (remove from URL param)
- [ ] Internal API security header
- [ ] Refresh token with Redis storage
- [ ] MFA (OTP via Twilio)

### Sprint 3 — Events
- [ ] Publish `user.registered` event to Kafka after registration
- [ ] Publish `user.kyc.completed` event after KYC verification
- [ ] Publish `user.suspended` event after suspension
- [ ] Outbox pattern for guaranteed event delivery

### Sprint 3 — EWS Integration
- [ ] EWS risk check during login (multiple failed attempts)
- [ ] EWS alert on profile update + large transaction pattern
- [ ] Account takeover detection

### Storage
- [ ] S3StorageAdapter for production KYC document storage
- [ ] Pre-signed URLs for secure document access
- [ ] Document expiry and cleanup

### Performance
- [ ] Redis cache for user profile (reduce DB reads)
- [ ] findByEmailWithRoles JOIN FETCH query for login with roles
- [ ] Read replica for admin list queries

---

## Maintainers

| Name | Role | GitHub |
|------|------|--------|
| Bibhu | Lead Developer | @Bibhu-creator |

---

*Last updated: October 2026*  
*user-service version: 1.0.0-SNAPSHOT*