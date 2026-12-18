# PayLink Deployment Comparison

## 1. Deployment Options

PayLink is currently packaged as a Spring Boot application using Java 21, SQL Server, RabbitMQ, and Docker Compose. Three deployment approaches were considered.

### Option A — Local Docker Compose

The application, SQL Server, and RabbitMQ run as containers on a team-managed machine.

- **Cost:** Low infrastructure cost, assuming an existing computer. Electricity, internet, and maintenance remain operational costs.
- **Scaling:** Limited. Application instances can be increased manually, but the machine has finite CPU and memory.
- **Operational complexity:** Low. Docker Compose provides a repeatable way to start and manage the application and its dependencies.
- **Risks:** Machine failure, internet interruptions, limited availability, and dependence on the team's ability to maintain the host.

### Option B — Cloud Virtual Machine

The complete Docker Compose stack runs on a cloud virtual machine.

- **Cost:** Recurring VM, storage, network, and backup charges. Cost depends on the selected provider and machine size.
- **Scaling:** Primarily vertical scaling by increasing VM resources. Horizontal scaling requires additional configuration and infrastructure.
- **Operational complexity:** Moderate. The team manages the operating system, Docker, updates, firewall rules, backups, monitoring, and deployment.
- **Risks:** A single VM can become a single point of failure. Misconfiguration and insufficient backup procedures can affect availability and data recovery.

### Option C — Managed Container Service

The application containers run on a managed container platform, while database and messaging infrastructure can use managed services where compatible.

- **Cost:** Usually higher operational cost than a small VM because of managed infrastructure, resource allocation, and additional service charges.
- **Scaling:** Better support for horizontal scaling, automated restarts, and resource-based scaling, depending on the provider and service.
- **Operational complexity:** Lower infrastructure-management burden, although configuration, networking, monitoring, secrets, and deployment policies still require attention.
- **Risks:** Provider dependency, service-specific configuration, potentially higher costs, and additional complexity for a relatively small application.

## 2. Comparison

| Criterion              | Local Docker Compose  | Cloud VM                   | Managed Containers                      |
| ---------------------- | --------------------- | -------------------------- | --------------------------------------- |
| Cost                   | Lowest initial cost   | Moderate recurring cost    | Potentially highest                     |
| Scaling                | Limited/manual        | Mainly vertical            | Horizontal and automated options        |
| Maintenance            | Team-managed          | Team-managed OS and Docker | More infrastructure managed by provider |
| Availability           | Depends on local host | Depends on VM and provider | Better orchestration options            |
| Deployment complexity  | Low                   | Moderate                   | Moderate to high                        |
| Infrastructure control | High                  | High                       | More limited                            |

## 3. Selected Approach

For the current academic project, local Docker Compose is the most practical deployment option. It keeps the infrastructure simple, makes the complete stack reproducible, and allows the team to demonstrate the application without introducing unnecessary cloud-management complexity.

A cloud VM would be a reasonable next step if PayLink needed remote access and continuous availability while retaining control over its deployment environment.

A managed container service would become more attractive if the platform grew and required automated scaling, stronger deployment orchestration, and reduced infrastructure maintenance.

## 4. Conclusion

Local Docker Compose is appropriate for the current project scope because it provides a low-cost, repeatable deployment model. However, it is not equivalent to a highly available production deployment. A cloud VM or managed container platform would provide a more suitable foundation for a future production environment, depending on expected traffic, operational budget, and availability requirements.

_Note: This comparison is qualitative. Actual cloud costs depend on provider, region, selected resources, storage, network usage, and managed-service configuration._
