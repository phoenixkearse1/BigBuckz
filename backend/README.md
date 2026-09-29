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

Database and environment-specific configuration will be added during the Supabase setup phase.
