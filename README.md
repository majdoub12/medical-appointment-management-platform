# Medical Appointment Management Platform

A microservices-based platform for managing online medical appointments.
Patients can discover doctors, consult their availability, book
appointments, and manage their appointment history. Doctors can manage
their profiles and availability. The platform also sends email
notifications when appointments are created or cancelled.

> **Project reference:** Architecture & Development Reference, Version
> 4.0\
> **Project status in the reference:** Phases 0--7 complete; Phase 8
> (delivery) in progress.

------------------------------------------------------------------------

## Table of Contents

1.  [Project Overview](#1-project-overview)
2.  [Main Features](#2-main-features)
3.  [Actors and Permissions](#3-actors-and-permissions)
4.  [Architecture](#4-architecture)
5.  [Microservices](#5-microservices)
6.  [Technology Stack](#6-technology-stack)
7.  [Database Design and Data
    Ownership](#7-database-design-and-data-ownership)
8.  [Main Workflows](#8-main-workflows)
9.  [Communication Between Services](#9-communication-between-services)
10. [Security](#10-security)
11. [Data Integrity and Booking
    Consistency](#11-data-integrity-and-booking-consistency)
12. [Testing and API Documentation](#12-testing-and-api-documentation)
13. [Email Notifications](#13-email-notifications)
14. [Project Structure](#14-project-structure)
15. [Running the Project](#15-running-the-project)
16. [Known Limitations and Future
    Improvements](#16-known-limitations-and-future-improvements)

------------------------------------------------------------------------

## 1. Project Overview

The Medical Appointment Management Platform aims to simplify the process
of booking medical appointments.

Instead of contacting a clinic manually to find an available
appointment, a patient can:

1.  Browse doctors and medical specialties.
2.  Consult a doctor's available time slots.
3.  Select an available slot and book an appointment.
4.  View their appointment history.
5.  Cancel their own appointments.

Doctors can manage their professional profiles, create availability
slots manually or generate slots for a date range, and consult or cancel
appointments on their own calendars.

When an appointment is created or cancelled, the platform publishes an
event. The Notification Service processes this event asynchronously and
sends an email notification.

### Main architectural objective

The application is implemented as a set of independent Spring Boot
microservices. Each business service owns its data and communicates with
other services through REST APIs or asynchronous RabbitMQ events.

------------------------------------------------------------------------

## 2. Main Features

### Patient features

-   Register and log in.
-   Create and update a personal profile.
-   Browse doctors and search by specialty.
-   View available appointment slots.
-   Book an appointment.
-   View personal appointment history.
-   Cancel personal appointments.

### Doctor features

-   Log in.
-   Create and update a professional profile.
-   Create an availability slot manually.
-   Generate multiple slots for a date range.
-   Delete an owned slot while it is still available.
-   View appointments on their own calendar.
-   Cancel appointments on their own calendar.

Doctor registration is protected by an invitation code.

### System features

-   JWT-based authentication and authorization.
-   Automatic appointment confirmation after successful slot reservation
    and appointment persistence.
-   Protection against booking the same slot more than once.
-   Asynchronous appointment-created and appointment-cancelled
    notifications.
-   Retry handling and a dead-letter queue for notification failures.
-   Service registration and discovery through Eureka.
-   Centralized client entry point through the API Gateway.

------------------------------------------------------------------------

## 3. Actors and Permissions

  -----------------------------------------------------------------------
  Actor                               Main responsibilities
  ----------------------------------- -----------------------------------
  Patient                             Manage their profile, browse
                                      doctors, view slots, book
                                      appointments, view and cancel their
                                      own appointments.

  Doctor (Médecin)                    Manage their profile and
                                      availability, view and cancel
                                      appointments on their own calendar.

  Email service                       Receives notification emails from
                                      the Notification Service. In the V1
                                      environment, Mailpit is used as the
                                      local SMTP sink.
  -----------------------------------------------------------------------

### Appointment confirmation policy

An appointment is automatically marked as `CONFIRMED` once the slot has
been successfully reserved and the appointment record has been saved.

There is no doctor-approval step and no `PENDING` appointment status in
V1.

------------------------------------------------------------------------

## 4. Architecture

The platform contains **eight Spring Boot applications**:

-   **Two infrastructure applications:** Discovery Server and API
    Gateway.
-   **Six business microservices:** Auth, Patient, Médecin, Calendrier,
    Rendez-vous, and Notification.

``` mermaid
flowchart TB
    Client[Frontend / Client]
    Gateway[API Gateway]
    Eureka[Discovery Server - Eureka]

    subgraph Business Microservices
        Auth[Auth Service]
        Patient[Patient Service]
        Doctor[Medecin Service]
        Calendar[Calendrier Service]
        Appointment[Rendez-vous Service]
        Notification[Notification Service]
    end

    subgraph Data Stores
        AuthDB[(auth_db)]
        PatientDB[(patient_db)]
        DoctorDB[(medecin_db)]
        CalendarDB[(calendrier_db)]
        AppointmentDB[(rendezvous_db)]
    end

    Rabbit[(RabbitMQ)]
    Mailpit[Mailpit - Local SMTP]

    Client --> Gateway
    Gateway --> Auth
    Gateway --> Patient
    Gateway --> Doctor
    Gateway --> Calendar
    Gateway --> Appointment

    Auth --> AuthDB
    Patient --> PatientDB
    Doctor --> DoctorDB
    Calendar --> CalendarDB
    Appointment --> AppointmentDB

    Appointment -->|REST: reserve / release slot| Calendar
    Appointment -->|Publish events| Rabbit
    Rabbit -->|Consume events| Notification
    Notification --> Mailpit

    Auth -. registration .-> Eureka
    Patient -. registration .-> Eureka
    Doctor -. registration .-> Eureka
    Calendar -. registration .-> Eureka
    Appointment -. registration .-> Eureka
    Notification -. registration .-> Eureka
    Gateway -. discovery .-> Eureka
```

### Architectural principles

1.  **Independent services:** Each business capability is implemented in
    its own Spring Boot application.
2.  **Data ownership:** A service accesses and modifies only its own
    database.
3.  **REST for immediate responses:** Used when the caller needs the
    result immediately, such as reserving or releasing a slot.
4.  **RabbitMQ for asynchronous events:** Used for appointment
    notifications so that email delivery does not block the booking
    response.
5.  **Defense in depth:** The Gateway validates JWTs, and downstream
    services also enforce security.
6.  **Database-enforced consistency:** Database constraints and
    conditional updates are the final protection against conflicting
    bookings.

------------------------------------------------------------------------

## 5. Microservices

  --------------------------------------------------------------------------------
  Application                               Port Type             Responsibility
  ------------------------ --------------------- ---------------- ----------------
  `discovery-server`                        8761 Infrastructure   Eureka registry;
                                                                  service
                                                                  registration and
                                                                  discovery.

  `api-gateway`                             8080 Infrastructure   Single client
                                                                  entry point, JWT
                                                                  validation,
                                                                  routing, CORS,
                                                                  and aggregated
                                                                  Swagger UI.

  `auth-service`                            8081 Business         User accounts,
                                                                  password
                                                                  hashing, login,
                                                                  roles, and JWT
                                                                  issuance.

  `patient-service`                         8082 Business         Patient profile
                                                                  management.

  `medecin-service`                         8083 Business         Doctor profiles
                                                                  and medical
                                                                  specialties.

  `calendrier-service`                      8084 Business         Availability
                                                                  slot creation,
                                                                  generation,
                                                                  reservation, and
                                                                  release.

  `rendez-vous-service`                     8085 Business         Appointment
                                                                  booking,
                                                                  cancellation,
                                                                  history, and
                                                                  event
                                                                  publishing.

  `notification-service`                    8086 Business         Reactive
                                                                  RabbitMQ event
                                                                  consumption and
                                                                  email delivery.
  --------------------------------------------------------------------------------

### Important service boundaries

-   Auth Service owns identity, password hashes, roles, and JWT
    issuance.
-   Patient Service owns patient profile data, not appointments.
-   Médecin Service owns doctor profiles and specialties, not
    availability slots.
-   Calendrier Service owns slots and their `AVAILABLE` / `BOOKED`
    state.
-   Rendez-vous Service owns appointment records and their lifecycle.
-   Notification Service consumes events and sends emails. It has no
    persistent database in V1.

------------------------------------------------------------------------

## 6. Technology Stack

  -----------------------------------------------------------------------
  Technology                          Role in the project
  ----------------------------------- -----------------------------------
  Java 21                             Target Java version.

  Spring Boot 4.2.0                   Backend microservices.

  Spring Cloud 2026.0.0               Microservices infrastructure and
                                      integration.

  Spring Cloud Netflix Eureka         Service registration and discovery.

  Spring Cloud Gateway                Central routing and API entry
                                      point.

  Spring Security                     Authentication and authorization.

  JWT                                 Stateless authentication tokens.

  BCrypt                              Password hashing.

  PostgreSQL 16                       Relational persistence.

  Flyway                              Versioned SQL schema migrations in
                                      Calendrier and Rendez-vous
                                      services.

  RabbitMQ                            Asynchronous event messaging.

  Spring WebFlux and Reactor          Reactive notification processing.

  Reactor RabbitMQ                    Reactive RabbitMQ integration.

  Mailpit                             Local SMTP sink for testing email
                                      delivery.

  Spring Cloud Contract               Consumer/provider contract testing
                                      between Rendez-vous and Calendrier.

  springdoc-openapi 3.x               OpenAPI generation and aggregated
                                      Swagger UI.

  Maven                               Build and dependency management.
  -----------------------------------------------------------------------

------------------------------------------------------------------------

## 7. Database Design and Data Ownership

The project uses one PostgreSQL 16 instance containing **five separate
databases**, each with dedicated credentials for its owning service.

  -----------------------------------------------------------------------
  Database                Owning service          Main data
  ----------------------- ----------------------- -----------------------
  `auth_db`               Auth Service            Users, password hashes,
                                                  and roles.

  `patient_db`            Patient Service         Patient profiles.

  `medecin_db`            Médecin Service         Doctor profiles and
                                                  specialties.

  `calendrier_db`         Calendrier Service      Availability slots and
                                                  their status.

  `rendezvous_db`         Rendez-vous Service     Appointments and their
                                                  status.

  No database             Notification Service    No persistent delivery
                                                  history in V1.
  -----------------------------------------------------------------------

### Main entities

  -----------------------------------------------------------------------
  Entity                  Owning service          Purpose
  ----------------------- ----------------------- -----------------------
  `User`                  Auth                    Authentication identity
                                                  and role.

  `Patient`               Patient                 Patient profile.

  `Medecin`               Médecin                 Doctor profile.

  `Specialty`             Médecin                 Medical specialty.

  `AvailabilitySlot`      Calendrier              Doctor's available time
                                                  slot and reservation
                                                  state.

  `RendezVous`            Rendez-vous             Appointment information
                                                  and lifecycle status.
  -----------------------------------------------------------------------

### Cross-service references

Services refer to entities owned by other services using identifiers.
They do not use cross-database foreign keys and do not query another
service's tables.

For example, the patient and doctor identifiers stored in Calendrier and
Rendez-vous correspond to the authenticated user's ID (`sub` claim in
the JWT).

### Schema management

-   Calendrier and Rendez-vous use versioned Flyway SQL migrations.
-   Hibernate validates the schema in those two services.
-   Auth, Patient, and Médecin use Hibernate schema update in this
    project version.

------------------------------------------------------------------------

## 8. Main Workflows

### 8.1 Appointment booking

``` mermaid
sequenceDiagram
    actor Patient
    participant Gateway as API Gateway
    participant RDV as Rendez-vous Service
    participant Calendar as Calendrier Service
    participant DB as rendezvous_db
    participant Rabbit as RabbitMQ
    participant Notification as Notification Service
    participant Mailpit

    Patient->>Gateway: POST /appointments (slotId + JWT)
    Gateway->>Gateway: Validate JWT
    Gateway->>RDV: Forward request
    RDV->>RDV: Validate token and extract patient claims
    RDV->>Calendar: Reserve slot
    Calendar-->>RDV: Reservation result + slot snapshot
    RDV->>DB: Save CONFIRMED appointment
    RDV->>Rabbit: Publish APPOINTMENT_CREATED
    RDV-->>Patient: 201 Created
    Rabbit-->>Notification: Deliver event
    Notification->>Mailpit: Send confirmation email
```

**Booking steps:**

1.  The patient sends `POST /appointments` with a valid JWT and a
    `slotId`.
2.  The Gateway validates the token and routes the request to
    Rendez-vous Service.
3.  Rendez-vous Service validates the token and extracts patient
    identity and contact information from its claims. It does not trust
    identity supplied in the request body.
4.  Rendez-vous Service asks Calendrier Service to reserve the slot.
5.  Calendrier Service performs an atomic reservation and returns the
    slot information.
6.  Rendez-vous Service saves the appointment with status `CONFIRMED`.
7.  Rendez-vous Service publishes an `APPOINTMENT_CREATED` event to
    RabbitMQ.
8.  The API returns `201 Created`. Notification Service consumes the
    event and sends the email asynchronously through Mailpit.

The patient receives the booking response without waiting for email
delivery.

### 8.2 Appointment cancellation

``` mermaid
sequenceDiagram
    actor Caller as Patient or Doctor
    participant Gateway as API Gateway
    participant RDV as Rendez-vous Service
    participant DB as rendezvous_db
    participant Calendar as Calendrier Service
    participant Rabbit as RabbitMQ
    participant Notification as Notification Service

    Caller->>Gateway: PATCH /appointments/{id}/cancel
    Gateway->>RDV: Forward authenticated request
    RDV->>RDV: Verify ownership and status
    RDV->>DB: CONFIRMED -> CANCELLED
    RDV->>Calendar: Release slot
    RDV->>Rabbit: Publish APPOINTMENT_CANCELLED
    RDV-->>Caller: 200 OK
    Rabbit-->>Notification: Deliver event
    Notification->>Notification: Send cancellation email
```

**Cancellation rules:**

-   A patient can cancel their own appointment.
-   A doctor can cancel an appointment on their own calendar.
-   An appointment that is not `CONFIRMED` cannot be cancelled again.
-   The appointment is marked `CANCELLED` before the slot is released.
-   Slot release is retried up to three times.
-   If release fails, the cancellation remains saved. The slot may
    remain `BOOKED`, which is a documented limitation.

------------------------------------------------------------------------

## 9. Communication Between Services

The platform uses two communication styles, selected according to the
required behavior.

### Synchronous communication: REST

REST is used when the caller needs an immediate result.

Examples:

-   Frontend to API Gateway.
-   Rendez-vous Service to Calendrier Service to reserve or release a
    slot.
-   Frontend to Rendez-vous Service to retrieve appointment history.

Service-to-service calls use Spring `RestClient`, Eureka resolution,
Spring Cloud LoadBalancer, and explicit connection/read timeouts.

### Asynchronous communication: RabbitMQ

RabbitMQ is used for appointment events and notification processing.

  Element             Configuration
  ------------------- ------------------------------------------------
  Producer            Rendez-vous Service
  Consumer            Notification Service
  Exchange            `appointment.exchange`
  Exchange type       Durable topic exchange
  Routing keys        `appointment.created`, `appointment.cancelled`
  Queue               `notification.email`
  Queue binding       `appointment.*`
  Dead-letter queue   `notification.email.dlq`

The event types are:

-   `APPOINTMENT_CREATED`
-   `APPOINTMENT_CANCELLED`

The event contains the appointment and contact information needed by the
Notification Service. Therefore, Notification Service does not need to
call Patient or Médecin Service to build an email.

------------------------------------------------------------------------

## 10. Security

The platform uses JWT-based authentication.

-   Auth Service handles registration and login.
-   Passwords are hashed using BCrypt; plaintext passwords are not
    stored.
-   Auth Service issues JWTs.
-   The API Gateway validates incoming JWTs before routing requests.
-   Downstream business services also enforce security.
-   The JWT subject (`sub`) identifies the authenticated user.
-   The JWT role is used for authorization.
-   Patient and doctor ownership is checked before accessing or
    modifying personal resources.
-   Doctor registration uses an invitation code held in configuration.
-   Internal endpoints require a shared internal key and are not exposed
    through Gateway routes.
-   The HS256 signing secret must decode to at least 32 bytes;
    otherwise, the service refuses to start.

For ownership failures, the API returns `404 Not Found` rather than
revealing whether another user's resource exists.

------------------------------------------------------------------------

## 11. Data Integrity and Booking Consistency

Preventing double booking is a central correctness requirement.

The project does not rely only on checking whether a slot appears
available in the user interface. The database and conditional updates
enforce the final decision.

### Slot constraints

-   `end_time` must be later than `start_time`.
-   A doctor cannot have two slots with the same start time.
-   Slots belonging to the same doctor cannot overlap.
-   A slot can be reserved only if its status is `AVAILABLE` and it has
    not started.

### Atomic reservation

Reservation is performed with a single conditional database update:

-   One affected row means reservation succeeded.
-   Zero affected rows means the slot is unknown or no longer available.

This avoids the race condition that could occur if the application first
checked availability and then updated the slot in a separate operation.

### Appointment constraints

-   Appointment end time must be later than start time.
-   Appointment status must be `CONFIRMED` or `CANCELLED`.
-   `cancelledAt` must be present exactly when the appointment is
    cancelled.
-   A slot can have at most one `CONFIRMED` appointment.

A partial unique index is used so that a cancelled appointment remains
in history while the released slot can be booked again.

------------------------------------------------------------------------

## 12. Testing and API Documentation

### Contract testing

The project uses **Spring Cloud Contract** for the service boundary
between:

-   **Consumer:** Rendez-vous Service.
-   **Provider:** Calendrier Service.

The goal of contract testing is to verify that the provider's API
behavior matches the expectations of the consumer.

### API documentation

The services expose OpenAPI documentation generated with
`springdoc-openapi 3.x`.

The API documentation is aggregated into a single Swagger UI served
through the API Gateway.

> **Note:** Add the exact JUnit test classes, test commands, test
> results, and coverage figures here once they have been confirmed from
> the implementation. They are not specified in the Version 4.0
> architecture reference, so this README does not claim particular JUnit
> scenarios or coverage.

------------------------------------------------------------------------

## 13. Email Notifications

The Notification Service consumes appointment events from RabbitMQ and
sends emails through Mailpit in the local V1 environment.

### Reliability behavior

-   Exchanges and queues are durable.
-   Messages are persistent.
-   A message is acknowledged only after the email has been sent
    successfully.
-   Transient failures are retried within a bounded retry policy.
-   Repeated failures are routed to the dead-letter queue.
-   Malformed events are routed to the dead-letter queue.
-   `eventId` is used as the basis for idempotency.

Mailpit is a local SMTP sink. V1 does not send real emails through an
external email provider.

------------------------------------------------------------------------

## 14. Project Structure

The architecture reference specifies eight independent Spring Boot
applications, with one independent project per service and no shared
module.

The exact repository folder names and internal package layout should be
documented from the actual repository. The application names and
responsibilities are listed in [Microservices](#5-microservices).

------------------------------------------------------------------------

## 15. Running the Project

The Version 4.0 architecture reference defines the applications, ports,
infrastructure, databases, and integrations, but does not provide the
exact repository-specific startup commands, Docker Compose file,
environment variable names, or credentials.

Before publishing this README as the complete setup guide, fill in this
section using the actual repository configuration.

### Prerequisites

The documented platform baseline includes:

-   Java 21.
-   Maven.
-   PostgreSQL 16.
-   RabbitMQ.
-   Mailpit.
-   The eight Spring Boot applications.

### Configuration to document

Add the real values and instructions for:

1.  PostgreSQL database initialization and dedicated service users.
2.  RabbitMQ connection settings and topology.
3.  JWT signing secret and internal service key.
4.  Mailpit SMTP host and port.
5.  Service startup order and commands.
6.  Frontend configuration, if the frontend is included in this
    repository.

**Do not commit real passwords, signing secrets, invitation codes, or
internal keys to the repository.** Provide safe example values in an
environment template instead.

------------------------------------------------------------------------

## 16. Known Limitations and Future Improvements

The following items are explicitly outside the V1 scope or documented as
future improvements:

-   Recurring calendar rules and iCalendar recurrence.
-   Real email delivery through an external provider.
-   SMS and push notifications.
-   Payment processing.
-   An ADMIN role and administration dashboard.
-   Kafka.
-   A distributed transaction coordinator or full Saga framework.
-   Transactional outbox for reliable event publication.
-   Persistent notification history.

### Distributed consistency limitations

The booking process spans Calendrier and Rendez-vous services and does
not use a distributed ACID transaction.

If slot reservation succeeds but saving the appointment fails, the
application attempts to release the slot. If release still fails after
retries, the slot can remain `BOOKED` without an appointment.

If saving the appointment succeeds but publishing the RabbitMQ event
fails, the appointment remains valid, but the notification event may not
be delivered. A transactional outbox is documented as a future
improvement.

------------------------------------------------------------------------

## Project Summary

This project demonstrates the design and implementation of a distributed
medical appointment platform using Spring Boot microservices.

Its key engineering concerns are:

-   Clear separation of business responsibilities.
-   Independent data ownership.
-   Secure authentication and authorization.
-   Reliable slot reservation and protection against double booking.
-   Synchronous REST communication for operations requiring immediate
    results.
-   Asynchronous RabbitMQ events for email notifications.
-   Contract testing between communicating services.
-   Explicit handling of failures across service boundaries.

For the complete design decisions and implementation reference, consult
**Medical Appointment Management Platform --- Architecture & Development
Reference, Version 4.0**.
