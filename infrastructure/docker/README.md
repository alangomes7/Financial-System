# Docker configuration

Container-related configuration for the Financial Management System.

PostgreSQL (`postgres:17-alpine`, timezone `America/Sao_Paulo`) runs in Docker via the root [`docker-compose.yml`](../../docker-compose.yml). During local development, the Spring Boot backend and Next.js frontend run directly on the host.

There are currently no application Dockerfiles (backend or frontend images) in this directory. See [Deployment Guide](../../docs/DEPLOYMENT.md) for current build and host/ingress deployment guidance.
