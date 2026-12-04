# SocietyCrave REST API Reference

This document outlines the core REST endpoints, authentication headers, and standard HTTP status codes across the **SocietyCrave** microservices.

---

## Service Base URLs

| Service | Local Base URL | Primary Responsibility |
| :--- | :--- | :--- |
| **Identity Service** | `http://localhost:8081` | User registration, JWT authentication, CSRF tokens, RBAC, and profile management |
| **Marketplace Service** | `http://localhost:8082` | Cook menus, meal orders, pickup code verification, Razorpay payments, and AI recommendations |
| **Angular Frontend** | `http://localhost:4200` | Web client consuming both microservices via proxy/CORS |

---

## Authentication & Security Headers

Protected endpoints require valid authentication and CSRF headers:

* **Authorization Header:** `Authorization: Bearer <JWT_TOKEN>`
* **CSRF Header (State-Changing Requests):** `X-XSRF-TOKEN: <CSRF_TOKEN>` (obtained via `/api/auth/csrf`)
* **Content Type:** `Content-Type: application/json`

---

## 1. Identity Service Endpoints (`:8081`)

### Retrieve CSRF Token
Generates or refreshes the CSRF token required before submitting `POST`, `PUT`, or `DELETE` requests.

* **Endpoint:** `GET /api/auth/csrf`
* **Access:** Public
* **Response (`200 OK`):**
  ```json
  {
    "token": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
    "headerName": "X-XSRF-TOKEN",
    "parameterName": "_csrf"
  }
  ```

### User Registration
Registers a new resident or home cook account within a verified residential society.

* **Endpoint:** `POST /api/auth/register`
* **Access:** Public
* **Request Body:**
  ```json
  {
    "fullName": "Aarav Sharma",
    "email": "aarav.sharma@example.com",
    "password": "StrongPassword@123",
    "role": "RESIDENT",
    "societyCode": "SOC-BPL-01",
    "flatNumber": "B-402"
  }
  ```
* **Responses:**
  * `201 Created`: Account created successfully.
  * `400 Bad Request`: Validation error (missing fields or weak password).
  * `409 Conflict`: Email address is already registered.

### User Login
Authenticates user credentials and returns a signed JWT token.

* **Endpoint:** `POST /api/auth/login`
* **Access:** Public
* **Request Body:**
  ```json
  {
    "email": "aarav.sharma@example.com",
    "password": "StrongPassword@123"
  }
  ```
* **Response (`200 OK`):**
  ```json
  {
    "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "tokenType": "Bearer",
    "role": "RESIDENT",
    "expiresIn": 86400
  }
  ```
* **Error Response (`401 Unauthorized`):** Invalid email or password.

### Admin Login
Authenticates platform or society administrators for moderation and user approval workflows.

* **Endpoint:** `POST /api/admin/auth/login`
* **Access:** Admin Only
* **Request Body:**
  ```json
  {
    "email": "admin@societycrave.com",
    "password": "AdminPassword@123"
  }
  ```
* **Responses:**
  * `200 OK`: Returns admin JWT token and privileges.
  * `403 Forbidden`: Account lacks `ADMIN` role privileges.

---

## 2. Marketplace Service Endpoints (`:8082`)

### List Available Meals by Society
Fetches active home-cooked meal listings available within the authenticated user's society.

* **Endpoint:** `GET /api/marketplace/meals`
* **Access:** Authenticated (`RESIDENT`, `COOK`, `ADMIN`)
* **Query Parameters:**
  * `societyId` (optional): Filter meals by specific society ID.
  * `dietaryType` (optional): `VEG`, `NON_VEG`, or `VEGAN`.
* **Response (`200 OK`):**
  ```json
  [
    {
      "mealId": 101,
      "title": "Homemade Paneer Thali",
      "cookName": "Sunita Verma",
      "price": 140.0,
      "availableServings": 6,
      "dietaryType": "VEG",
      "pickupWindow": "12:30 PM - 02:00 PM"
    }
  ]
  ```

### Create a New Meal Listing
Allows verified home cooks to publish a meal batch for their society.

* **Endpoint:** `POST /api/marketplace/meals`
* **Access:** Authenticated (`COOK` role required)
* **Request Body:**
  ```json
  {
    "title": "Dal Baati Churma Combo",
    "description": "Freshly prepared homemade thali with pure ghee",
    "price": 160.0,
    "availableServings": 10,
    "dietaryType": "VEG",
    "pickupWindow": "07:30 PM - 09:00 PM"
  }
  ```
* **Responses:**
  * `201 Created`: Meal listing published.
  * `403 Forbidden`: Non-cook user attempted to create a listing.

### Place a Meal Order
Places an order for one or more servings and generates a unique pickup verification code.

* **Endpoint:** `POST /api/marketplace/orders`
* **Access:** Authenticated (`RESIDENT`)
* **Request Body:**
  ```json
  {
    "mealId": 101,
    "quantity": 2,
    "paymentMethod": "RAZORPAY"
  }
  ```
* **Response (`201 Created`):**
  ```json
  {
    "orderId": 5042,
    "status": "CONFIRMED",
    "totalAmount": 280.0,
    "pickupCode": "SC-8492"
  }
  ```
* **Error Response (`409 Conflict`):** Requested quantity exceeds `availableServings`.

### Get AI Meal Recommendations
Returns personalized meal suggestions based on user dietary preferences and past order history.

* **Endpoint:** `GET /api/ai/recommendations`
* **Access:** Authenticated (`RESIDENT`)
* **Response (`200 OK`):**
  ```json
  {
    "userId": 12,
    "recommendations": [
      {
        "mealId": 101,
        "title": "Homemade Paneer Thali",
        "matchScore": 0.94,
        "reason": "Matches your vegetarian preference and lunch order history"
      }
    ]
  }
  ```

### Verify Razorpay Payment Webhook
Validates incoming Razorpay payment signatures and marks pending orders as paid.

* **Endpoint:** `POST /api/payments/razorpay/webhook`
* **Access:** Razorpay Server (Signature Verified via `X-Razorpay-Signature`)
* **Responses:**
  * `200 OK`: Webhook verified and order payment status updated.
  * `400 Bad Request`: Invalid or tampered webhook signature.

---

## Standard HTTP Status Codes

| Status Code | Meaning | Common Cause in SocietyCrave |
| :--- | :--- | :--- |
| `200 OK` | Request succeeded | Successful `GET`, login, or webhook verification |
| `201 Created` | Resource created | New user registered, meal listed, or order placed |
| `400 Bad Request` | Validation failure | Missing required JSON fields or invalid payment signature |
| `401 Unauthorized` | Authentication missing/invalid | Expired or missing `Bearer` JWT token |
| `403 Forbidden` | Insufficient permissions or CSRF error | Missing `X-XSRF-TOKEN` header or wrong user role |
| `404 Not Found` | Resource does not exist | Invalid `mealId` or `orderId` |
| `409 Conflict` | Business rule conflict | Duplicate email registration or insufficient meal servings |
| `500 Internal Server Error` | Unhandled server exception | Database connection issue or external API timeout |
