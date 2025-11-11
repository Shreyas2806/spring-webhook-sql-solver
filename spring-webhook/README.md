README.md

# Spring Webhook SQL Solver

This Spring Boot app performs a startup-only flow:

1. POST to generateWebhook endpoint with candidate details.
2. Receives webhook and accessToken.
3. Builds the SQL solution for Question 1 (odd regNo).
4. Posts the finalQuery to the testWebhook endpoint with Authorization header equal to the received accessToken.

## Build & Run

Requirements:
- Java 17+
- Maven 3.6+

Build:
```bash
mvn clean package
