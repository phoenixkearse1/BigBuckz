# Backend

Java / Spring Boot backend for BigBuckz.

The Spring Boot starter project is now initialized with Java 21 and Maven. This folder contains the REST API, authentication and authorization logic, services, repositories, validation, application configuration, and backend tests.

Primary owner: Jaymin McCoy

## Local startup

From the `backend` folder on Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

On macOS/Linux:

```bash
./mvnw spring-boot:run
```



Local Backend Setup(Buttons Working in FrontEnd - 'Login', 'Request Account', 'Forgot Password' )

Prerequisites

Java 21

PostgreSQL

Maven wrapper (included in the project)

Database Setup

Create a local PostgreSQL database named bigbuckz.

Run database/schema.sql.

Run database/seed.sql to populate development test accounts.

Environment Variables

Before starting Spring Boot, configure the following environment variables in PowerShell:

$env:SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/bigbuckz"
$env:SPRING_DATASOURCE_USERNAME="postgres"
$env:SPRING_DATASOURCE_PASSWORD="YOUR_LOCAL_PASSWORD"

$env:MAIL_HOST="localhost"

$env:SUPABASE_URL="http://localhost"
$env:SUPABASE_SERVICE_ROLE_KEY="test-key"
$env:SUPABASE_PROFILE_BUCKET="profile-images"

Notes:

Replace YOUR_LOCAL_PASSWORD with your own PostgreSQL password.

The email and Supabase values shown are development placeholders, not functional services.

Email sending and profile-image uploads require valid service configurations.

Never commit real passwords, API keys, or other secrets.

Starting the Backend

From the backend directory, run:

.\mvnw.cmd spring-boot:run

The backend should start at http://localhost:8080.

Starting the Frontend

Use VS Code Live Server with http://localhost:5500, then open /frontend/index.html.

For local testing, frontend/js/api.js should have USE_MOCK_API = false to connect to the real backend.




when admin approves user, random password is generated, and account set to 'ACTIVE' ***implement email feature***





Database and environment-specific configuration will be added during the Supabase setup phase.
