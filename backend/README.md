# AgriTech Connect - backend

Spring Boot 4.1 + Spring Modulith 2.1 modular monolith on Java 25.

| Command                         | What it does |
|---------------------------------|--------------|
| `./mvnw test`                   | Unit tests, Testcontainers tests (PostGIS, Valkey) and the module boundary check |
| `./mvnw spring-boot:test-run`   | Starts the app with throw-away PostGIS + Valkey containers (Docker required) |
| `./mvnw verify`                 | Full build, as CI runs it |

After `./mvnw test`, module diagrams are in `target/spring-modulith-docs`.
Module rules: [../docs/architecture/module-map.md](../docs/architecture/module-map.md).

Empty folders contain a `.gitkeep` file so Git tracks them. Delete it when you add the first real file.
