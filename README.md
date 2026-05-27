# Production-Grade E-Commerce Microservices Backend

This repository contains a state-of-the-art, production-grade E-Commerce Backend designed with a Spring Boot **Microservices Architecture**. It leverages Java 21, Spring Cloud Gateway, Eureka Service Discovery, Spring Security (JWT), MySQL, Redis, OpenFeign, and Docker.

---

## 🏗️ Architectural Overview

```mermaid
graph TD
    Client[Web/Mobile Client] -->|Port 8080| Gateway[API Gateway]
    Gateway -->|Route /api/v1/auth/*| AuthService[Auth Service]
    Gateway -->|Route /api/v1/products/*| ProductService[Product Catalog Service]
    Gateway -->|Route /api/v1/cart/*| CartService[Cart Service]
    Gateway -->|Route /api/v1/orders/*| OrderService[Order Service]
    Gateway -->|Route /api/v1/payments/*| PaymentService[Payment Service]

    AuthService -.->|Register| Discovery[Eureka Discovery Server]
    ProductService -.->|Register| Discovery
    CartService -.->|Register| Discovery
    OrderService -.->|Register| Discovery
    PaymentService -.->|Register| Discovery

    OrderService -->|Feign Client| ProductService
    OrderService -->|Feign Client| PaymentService

    ProductService -->|Cache| Redis[(Redis Cache)]
    CartService -->|Store/Cache| Redis
    
    AuthService -->|Read/Write| MySQL[(MySQL DB)]
    ProductService -->|Read/Write| MySQL
    OrderService -->|Read/Write| MySQL
    PaymentService -->|Read/Write| MySQL
```

### 🛰️ Microservices Inventory & Port Allocation
1. **Eureka Discovery Server** (`eureka-server` - `Port: 8761`): Service registration and lookup registry.
2. **API Gateway** (`api-gateway` - `Port: 8080`): Gateway entry point. Validates incoming JWTs, extracts user metadata (`X-User-Id`, `X-User-Roles`), and routes requests dynamically.
3. **Auth Service** (`auth-service` - `Port: 8081`): User registration, profile persistence, and JWT token signatures.
4. **Product Catalog** (`product-catalog-service` - `Port: 8082`): Inventory management, category listings, and paginated searches. Leverages **Redis Caching** and **Optimistic Locking** (`@Version`) for race-condition prevention.
5. **Cart Service** (`cart-service` - `Port: 8083`): Redis-backed transient shopping carts mapping user items.
6. **Order Service** (`order-service` - `Port: 8084`): Processes checkouts, interacts with other services via OpenFeign clients, handles **Saga stock compensations**, and triggers concurrent transaction benchmarks.
7. **Payment Service** (`payment-service` - `Port: 8085`): Billing simulation with transactional audits in MySQL. Supports failure codes for testing resilience.

---

## 🛠️ Tech Stack & Key Design Specifications

* **Language**: Java 21 (LTS) - Utilizing standard multi-threading and **Virtual Threads** for extreme concurrency scaling.
* **Backend Framework**: Spring Boot 3.3.4 & Spring Cloud 2023.0.3.
* **Security & Auth**: Spring Security 6 stateless filter configuration, HMAC-SHA256 JWT tokens.
* **SQL Database**: MySQL 8.x with 4 optimized schemas containing primary keys, unique indices on search scopes, and version-tracking variables.
* **NoSQL / Caching**: Redis (Spring Data Redis) utilized under a Cache-Aside pattern for products and direct Hash ops for user carts.
* **Client Calls**: Declared Spring Cloud OpenFeign interfaces passing custom headers downstream.
* **Containerization**: Docker Compose incorporating healthchecks, depends_on order validations, and port forwardings.
* **CI/CD**: GitHub Actions compiling, testing, and verifying Docker Compose configurations automatically.

---

## 🚀 How to Run the Backend

### Prerequisites
* **Java SDK 21** installed locally.
* **Maven 3.9+** installed locally.
* **Docker & Docker Compose** installed and running on your system.

---

### Method A: Running with Docker Compose (Recommended)
This method compiles the microservices and spins up all 9 containers (including MySQL, Redis, Eureka, API Gateway, and the microservices) automatically.

1. **Clone the Repository** and open a terminal in the root directory:
   ```bash
   cd ecommerce-microservices
   ```

2. **Package the Application**:
   Before building Docker containers, run Maven package to generate the JAR files:
   ```bash
   mvn clean package -DskipTests
   ```

3. **Spin up the containers**:
   ```bash
   docker compose up --build -d
   ```

4. **Verify Container Health**:
   Use `docker compose ps` to verify all services are running and marked as healthy:
   ```bash
   docker compose ps
   ```

---

### Method B: Running Locally (For Debugging / Development)
You can run each microservice locally as individual processes.

1. **Spin up MySQL and Redis locally**:
   Ensure MySQL is running on `localhost:3306` and Redis is on `localhost:6379`. Make sure you create the databases `ecommerce_auth`, `ecommerce_product`, `ecommerce_order`, and `ecommerce_payment` in MySQL.

2. **Start the Services in Order**:
   Open a separate terminal window for each service (or launch them in your IDE like IntelliJ/Eclipse) and run the following command in each subdirectory:
   - **Step 1: Eureka Discovery Server**
     ```bash
     cd eureka-server
     mvn spring-boot:run
     ```
     Verify dashboard is accessible at: http://localhost:8761
   
   - **Step 2: API Gateway**
     ```bash
     cd ../api-gateway
     mvn spring-boot:run
     ```
   
   - **Step 3: Auth Service**
     ```bash
     cd ../auth-service
     mvn spring-boot:run
     ```
   
   - **Step 4: Product Catalog Service**
     ```bash
     cd ../product-catalog-service
     mvn spring-boot:run
     ```
   
   - **Step 5: Cart Service**
     ```bash
     cd ../cart-service
     mvn spring-boot:run
     ```
   
   - **Step 6: Order Service**
     ```bash
     cd ../order-service
     mvn spring-boot:run
     ```
   
   - **Step 7: Payment Service**
     ```bash
     cd ../payment-service
     mvn spring-boot:run
     ```

---

## ⚡ Concurrency & 1,000+ Mock Transactions

To test concurrency protection and network throughput, we created a specialized **Stress Test** endpoint inside the `Order Service` powered by Java 21's **Virtual Threads**.

### How it Works:
1. **Virtual Threading**: Spawns `1000` concurrent tasks rapidly inside a lightweight, non-blocking thread executor (`Executors.newVirtualThreadPerTaskExecutor()`).
2. **Setup**: For each transaction task, it clears a mock user's cart and inserts a random product.
3. **Execution & Saga Coordination**:
   - Triggers the complete transactional order checkout flow.
   - Deducts product stock in `Product Service`.
   - If stock is insufficient, transaction rolls back.
   - Triggers payment in `Payment Service`. If the payment fails (or returns a simulated decline), a **Compensating Stock Refund** call is dispatched to the `Product Service` restoring the exact stock amount!
4. **Optimistic Locking Retries**: Under high concurrent load buying the same product, Spring JPA throws an `ObjectOptimisticLockingFailureException`. The `StressTestService` catches this conflict and **retries up to 3 times** using a randomized backoff delay (10-40ms), allowing conflicts to resolve safely without double-selling stock!

### Triggering the Stress Test:
Send a `POST` request to the API Gateway to trigger 1,000 transactions instantly:
```bash
curl -X POST "http://localhost:8080/api/v1/orders/stress-test?totalTransactions=1000&concurrencyLimit=50"
```

### Sample Response Report:
```json
{
  "totalTransactionsPlaced": 1000,
  "successfulOrders": 962,
  "failedOrders": 38,
  "optimisticLockRetriesTriggered": 142,
  "totalDurationMs": 2843,
  "transactionsPerSecond": 351.74,
  "failureLogsBreakdown": {
    "IllegalStateException: Order placement failed: Insufficient stock for product id: 3": 38
  }
}
```
*Notice: Retries handle overlapping version changes, and stock depletion stops exactly at 0!*

---

## 📡 API Endpoints Walkthrough (Tested via curl)

Every API call (except Discovery check) is routed through the **API Gateway (Port 8080)**.

### 1. User Registration
Creates a new customer profile.
```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Jane Doe",
    "email": "jane@example.com",
    "password": "securepassword",
    "role": "ROLE_USER"
  }'
```

### 2. User Login
Authenticates and retrieves a JWT bearer token.
```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "jane@example.com",
    "password": "securepassword"
  }'
```
*Note: Copy the `token` string from the JSON response to use in the `Authorization` header of subsequent requests.*
```bash
export JWT_TOKEN="<your_jwt_token_here>"
```

### 3. Add a Product (Admin Privilege Required)
Create a new product by passing `ROLE_ADMIN` role token.
```bash
# First login or register an admin:
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Admin User",
    "email": "admin@example.com",
    "password": "adminpassword",
    "role": "ROLE_ADMIN"
  }'
```
*Copy the admin token and save as `ADMIN_TOKEN`.*
```bash
curl -X POST http://localhost:8080/api/v1/products \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "name": "PlayStation 5 Pro",
    "description": "Next-gen gaming console",
    "price": 699.99,
    "stock": 150,
    "category": "Electronics"
  }'
```

### 4. Fetch Products (Public, Paginated, Filtered)
Retrieves products. This is cached in **Redis**!
```bash
curl -X GET "http://localhost:8080/api/v1/products?category=Electronics&page=0&size=10&sortBy=price&direction=desc"
```

### 5. Add Item to Cart (User specific)
Uses `JWT_TOKEN` to resolve the client user cart.
```bash
curl -X POST http://localhost:8080/api/v1/cart/items \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "productId": 1,
    "quantity": 2
  }'
```

### 6. View Cart Contents (Redis-based)
```bash
curl -X GET http://localhost:8080/api/v1/cart \
  -H "Authorization: Bearer $JWT_TOKEN"
```

### 7. Checkout Cart & Create Order
Places an order, deducts stock, and charges money.
```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer $JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "paymentMethod": "CREDIT_CARD"
  }'
```
*To test compensating Sagas stock refunds, pass `"paymentMethod": "MOCK_FAIL"` which triggers a payment failure, marks the order status as FAILED, and refunds the reserved items back to Product Service stock!*

---

## 🎨 Connecting a Frontend Client

This backend serves as a stateless RESTful microservices engine. Any modern frontend framework (React, Next.js, Vue, Angular, or Flutter) can seamlessly integrate by communicating through the API Gateway at port `8080`.

### Integration Guidelines:
1. **Routing**: Set the API Base URL to:
   ```javascript
   const API_BASE_URL = "http://localhost:8080";
   ```
2. **Session Storage**:
   Store the retrieved JWT token in `localStorage` or a secure `HttpOnly Cookie`.
   ```javascript
   localStorage.setItem("authToken", response.data.token);
   ```
3. **Authorization Interceptor**:
   Create an HTTP client interceptor (e.g. Axios Interceptor) that appends the JWT bearer token to the header of every authenticated request:
   ```javascript
   axios.interceptors.request.use(config => {
       const token = localStorage.getItem("authToken");
       if (token) {
           config.headers.Authorization = `Bearer ${token}`;
       }
       return config;
   });
   ```
4. **CORS Configuration**:
   The API Gateway handles CORS preflight validation. It can be configured in Gateway properties to allow headers from frontend origins.
5. **Real-time updates**:
   You can easily hook up a WebSocket server or SSE (Server-Sent Events) inside the Order service or Gateway to broadcast order updates to the user interface.

---

## 🚀 CI/CD Pipeline
Continuous Integration is configured using **GitHub Actions** (`.github/workflows/ci.yml`).
On every push/pull-request to `main` or `master` branches, the pipeline automatically:
1. Provisions standard MySQL and Redis testing containers.
2. Checks out codebase and configures JDK 21 environment.
3. Caches Maven packages and builds/compiles all microservices via `mvn clean install`.
4. Executes unit tests.
5. Validates that the root `docker-compose.yml` launches and compiles successfully without configuration conflicts.
