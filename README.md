# 📬 Notification Service

A Spring Boot service that sends direct notifications through Email, SMS, and WhatsApp providers.

## 🎯 Overview

The service exposes a REST API for synchronous notification sending, status lookup, and user history. Providers are selected from ranked database configuration; only SMS currently has a second registered provider. A unique database constraint on `requestId` provides a claim before sending: successful duplicates reuse the existing result, in-progress duplicates are rejected, and failed or stale pending requests can be retried.

**Project Metadata:**
- **Group ID:** `com.axd`
- **Artifact ID:** `notification-service`
- **Version:** `0.0.1-SNAPSHOT`
- **Java Version:** 21
- **Spring Boot Version:** 3.5.7
- **API Base Path:** `/notification-service`

---

## ✨ Key Features

### 📤 Multi-Channel Support
- **Email Channel:** AWS SES
- **SMS Channel:** Twilio, AWS SNS
- **WhatsApp Channel:** Twilio text messages

`POSTMARK` exists in the provider enum but has no registered implementation.

### 🚀 Core Capabilities
- **Direct Content Delivery:** Send custom messages with full control over content
- **Request Deduplication:** Uses a unique database constraint on `requestId` to claim requests before sending; successful duplicates reuse the result, while in-progress duplicates are rejected
- **Provider Selection:** Ranked configuration and fallback; only SMS has more than one registered provider
- **Notification History:** Retrieves persisted notification states, including pending and failed requests
- **User Notification Tracking:** Query notifications by user ID
- **Status Retrieval:** Retrieves the stored result of the provider send call; it is not a delivery receipt

### 🏗️ Architecture & Design Patterns
- **Factory Pattern:** ChannelFactory and ProviderFactory for extensible channel/provider creation
- **Strategy Pattern:** NotificationChannelService implementations for different channels
- **Service Layer Architecture:** Clean separation of concerns with dedicated service classes
- **Error Handling:** Global exception handler with custom exception hierarchy

### 💻 Technology Stack
- **Framework:** Spring Boot 3.5.7 with Spring Web, Data JPA
- **Database:** MySQL 8.0 with Hibernate ORM
- **Cloud Services:** AWS SDK (SES for Email, SNS for SMS)
- **Third-Party APIs:** Twilio SDK (SMS & WhatsApp)
- **APIs & Documentation:** SpringDoc OpenAPI/Swagger 3.0
- **Build Tool:** Maven 3.6+
- **Code Generation:** Project Lombok
- **Monitoring:** Spring Boot Actuator

---

## 🛠️ Prerequisites

Before working with this project, ensure you have the following installed:

- **Java 21** - [Download from Oracle](https://www.oracle.com/java/technologies/downloads/#java21)
- **Maven 3.6+** - [Installation Guide](https://maven.apache.org/install.html)
- **MySQL 8.0+** - [Download MySQL](https://dev.mysql.com/downloads/mysql/)
- **Git** - For version control

### Required Configuration
- **AWS Account** - For SES and SNS services
- **Twilio Account** - For SMS and WhatsApp

---

## 📦 Installation & Quick Start

### 1️⃣ Clone the Repository

```bash
git clone https://github.com/amanxdeep/send-it
cd send-it
```

### 2️⃣ Configure Environment

Set the variables listed in [`.env.example`](.env.example) in the process environment before starting the application. Spring Boot does not load `.env` files automatically; `.env.example` contains placeholders only. Set `API_KEY` to a long, random value and send it as the `X-API-Key` header. The notification APIs, Actuator, and Swagger endpoints require this key. Configure browser origins with the comma-separated `CORS_ALLOWED_ORIGINS` variable; it is empty by default.

The API key is shared by all clients. It prevents anonymous access but does not restrict a client to its own notification history; anyone holding the key can query any `userId`. Use it for trusted server-to-server access only.

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/notification_db
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false
```

Set `AWS_ACCESS_KEY`, `AWS_SECRET_KEY`, `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_SMS_FROM_NUMBER`, and `TWILIO_WHATSAPP_FROM_NUMBER` for providers. SMS and WhatsApp sender numbers are separate.

```properties
aws.ses.access-key=${AWS_ACCESS_KEY}
aws.ses.secret-key=${AWS_SECRET_KEY}
twilio.account-sid=${TWILIO_ACCOUNT_SID}
twilio.auth-token=${TWILIO_AUTH_TOKEN}
twilio.sms-from-number=${TWILIO_SMS_FROM_NUMBER}
twilio.whatsapp-from-number=${TWILIO_WHATSAPP_FROM_NUMBER}
```

### 3️⃣ Build the Project

```bash
mvn clean install
```

This will:
- Compile the source code
- Download dependencies
- Run unit tests
- Generate the executable JAR

### 4️⃣ Run the Application

```bash
mvn spring-boot:run
```

Or execute the JAR directly:

```bash
java -jar target/notification-service-0.0.1-SNAPSHOT.jar
```

The application will start on: `http://localhost:8080/notification-service`

### ✅ Verify Installation

Check application health:
```bash
curl -H "X-API-Key: $API_KEY" http://localhost:8080/notification-service/actuator/health
```

Access Swagger API Documentation:
```
http://localhost:8080/notification-service/swagger-ui.html
```
The Swagger UI and API docs endpoints also require the `X-API-Key` header.

---

## 📋 REST API Endpoints

All endpoints are prefixed with `/notification-service/notifications`

### 1. Send Notification

**POST** `/notifications/send`

Send a notification via specified channel with direct content.

**Example Request (SMS):**
```json
{
  "requestId": "req-unique-67890",
  "userId": 2,
  "type": "DIRECT_CONTENT",
  "channel": "SMS",
  "data": {
    "receiverPhoneNumber": "+15555550100",
    "message": "Your verification code is: 123456"
  }
}
```

Send it with the API key configured in your environment:
```bash
curl -X POST http://localhost:8080/notification-service/notifications/send \
  -H "X-API-Key: $API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-unique-67890","userId":2,"type":"DIRECT_CONTENT","channel":"SMS","data":{"receiverPhoneNumber":"+15555550100","message":"Your verification code is: 123456"}}'
```

**Response (200 OK):** The response DTO uses `id`, not `notificationId`; the wrapper contains `data` and `error`.
```json
{
  "data": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "status": "SUCCESS"
  },
  "error": null
}
```

If all configured providers fail, the endpoint responds with HTTP 502 and the standard error wrapper, including the `notificationId` for the failed attempt.

---

### 2. Retrieve User Notifications

**GET** `/notifications/user/{userId}`

Fetch persisted notification records for a user, including their current status. This list is currently unpaged.

**Response (200 OK):**
```json
{
  "data": {
    "userId": 1,
    "notifications": [
      {
        "id": 1,
        "notificationId": "550e8400-e29b-41d4-a716-446655440000",
        "channel": "SMS",
        "provider": "TWILIO_SMS",
        "state": "SUCCESS",
        "createdAt": "2026-03-03T10:30:00"
      }
    ]
  },
  "error": null
}
```

---

### 3. Get Notification Status

**GET** `/notifications/status/{notificationId}`

Retrieve the stored result for a specific notification. This is not a provider delivery receipt.

**Response (200 OK):**
```json
{
  "data": {
    "status": "SUCCESS"
  },
  "error": null
}
```

---

## 🔌 Supported Channels & Providers

### Email Channel 📧
- **AWS SES (Simple Email Service)** — the only registered email provider.

### SMS Channel 📱
- **Twilio SMS** — default rank 1.

- **AWS SNS (Simple Notification Service)** — default rank 2. SMS is the only channel with a second registered provider.

### WhatsApp Channel 💬
- **Twilio WhatsApp** — sends text messages; rich media, interactive templates, and delivery webhooks are not implemented.

---

## 🏗️ Project Architecture

### Directory Structure
```
notification-service/
├── src/
│   ├── main/
│   │   ├── java/com/axd/notificationService/
│   │   │   ├── channel/                          # Channel implementations (Email, SMS, WhatsApp)
│   │   │   │   ├── implementations/
│   │   │   │   │   ├── EmailChannelService.java
│   │   │   │   │   ├── SmsChannelService.java
│   │   │   │   │   └── WhatsAppChannelService.java
│   │   │   │   └── NotificationChannelService.java
│   │   │   ├── config/                           # Configuration classes for AWS, Twilio
│   │   │   │   ├── AwsSesConfig.java
│   │   │   │   ├── AwsSnsConfig.java
│   │   │   │   ├── TwilioConfig.java
│   │   │   │   ├── WebClientConfig.java
│   │   │   │   └── NotificationChannelConfig.java
│   │   │   ├── controller/                       # REST Controllers
│   │   │   │   └── NotificationController.java
│   │   │   ├── enums/                            # Enumeration classes
│   │   │   │   ├── NotificationChannel.java      # EMAIL, SMS, WHATSAPP
│   │   │   │   ├── NotificationProvider.java     # AWS_SES, TWILIO_SMS, etc.
│   │   │   │   ├── NotificationType.java         # DIRECT_CONTENT (only currently supported)
│   │   │   │   ├── NotificationRequestStatus.java
│   │   │   │   └── LogContextKey.java
│   │   │   ├── exceptions/                       # Exception handling
│   │   │   │   ├── AbstractException.java
│   │   │   │   ├── ValidationException.java
│   │   │   │   ├── ResourceNotFoundException.java
│   │   │   │   └── handler/GlobalExceptionsHandler.java
│   │   │   ├── factory/                          # Factory pattern implementations
│   │   │   │   ├── ChannelFactory.java
│   │   │   │   └── ProviderFactory.java
│   │   │   ├── model/                            # Data models
│   │   │   │   ├── entity/
│   │   │   │   │   ├── BaseEntity.java           # Audit fields (createdAt, updatedAt)
│   │   │   │   │   ├── User.java
│   │   │   │   │   ├── NotificationLog.java
│   │   │   │   │   ├── NotificationTemplate.java
│   │   │   │   │   └── ConfigEntity.java
│   │   │   │   ├── dto/                          # Data Transfer Objects
│   │   │   │   │   ├── request/NotificationRequest.java
│   │   │   │   │   ├── response/
│   │   │   │   │   │   ├── GenericResponse.java
│   │   │   │   │   │   ├── NotificationResponse.java
│   │   │   │   │   │   ├── NotificationStatus.java
│   │   │   │   │   │   └── UserNotification.java
│   │   │   │   │   ├── EmailDto.java
│   │   │   │   │   ├── SmsDto.java
│   │   │   │   │   └── WhatsappDto.java
│   │   │   │   └── ProviderConfig.java
│   │   │   ├── provider/                         # Provider implementations
│   │   │   │   ├── NotificationProviderService.java
│   │   │   │   ├── emailProvider/
│   │   │   │   │   └── AwsEmailProviderService.java
│   │   │   │   ├── smsProvider/
│   │   │   │   │   ├── AwsSmsProviderService.java
│   │   │   │   │   └── TwilioSmsProviderService.java
│   │   │   │   └── whatsAppProvider/
│   │   │   │       └── TwilioWhatsAppProviderService.java
│   │   │   ├── repository/                       # Database access layer (Spring Data JPA)
│   │   │   │   ├── UserRepository.java
│   │   │   │   ├── NotificationLogRepository.java
│   │   │   │   ├── NotificationTemplateRepository.java
│   │   │   │   └── ConfigRepository.java
│   │   │   ├── service/                          # Business logic layer
│   │   │   │   ├── NotificationService.java      # Core orchestration service
│   │   │   │   ├── NotificationLogService.java   # Audit and history
│   │   │   │   ├── ConfigCacheService.java       # Configuration caching
│   │   │   │   └── ProviderSelectionService.java # Intelligent provider selection
│   │   │   ├── util/                             # Utility classes
│   │   │   │   ├── TemplateRenderer.java         # Empty; template rendering is not implemented
│   │   │   │   └── CommonUtils.java              # Common utilities
│   │   │   ├── constants/                        # Application constants
│   │   │   │   ├── AppConstants.java
│   │   │   │   └── ControllerConstants.java
│   │   │   └── NotificationServiceApplication.java  # Main Spring Boot application class
│   │   └── resources/
│   │       └── application.properties            # Application configuration
│   └── test/
│       └── java/com/axd/notificationService/
│           └── NotificationServiceApplicationTests.java
├── pom.xml                                        # Maven build configuration
├── README.md
└── HELP.md
```

---

## 🔑 Key Components Explained

### 🎯 NotificationService
The core orchestration service that:
- Processes incoming notification requests
- Claims `requestId` with a unique database constraint before provider calls; reuses prior success, rejects in-progress duplicates, retries failures, and can reclaim stale PENDING claims
- Routes requests to appropriate channels using `ChannelFactory`
- Manages notification status and provides user notification retrieval
- Sends synchronously and persists the final state, including provider failures

### 📦 NotificationChannelService Interface
Abstract contract defining:
- Interface for all communication channel implementations
- Three core implementations: `EmailChannelService`, `SmsChannelService`, `WhatsAppChannelService`
- Delegation to `ProviderSelectionService` for intelligent provider selection
- Supports direct content delivery; template-based delivery is not implemented

### 🏭 Factory Pattern Implementation
**ChannelFactory:**
- Maps `NotificationChannel` enum (EMAIL, SMS, WHATSAPP) to channel service implementations
- Enables loose coupling and easy addition of new channels
- Runtime channel instantiation based on request requirements

**ProviderFactory:**
- Dynamically selects notification providers for each channel
- Loads provider configurations from database
- Supports provider ranking and enabled/disabled states

### 🧠 ProviderSelectionService
Provider management:
- Retrieves cached provider configurations
- Filters enabled providers for the requested channel
- Sorts providers by configured rank (priority)
- Attempts configured providers in rank order after a failed result; only SMS currently has a second registered provider

### 📊 Notification State and History
- Stores each request's PENDING state and final SUCCESS or FAILURE result
- Provider attempts and their outcomes are stored separately in `NotificationAttempt`
- Tracks provider used and provider-specific notification IDs
- Enables status lookup and user notification history

### 💾 ConfigCacheService
Performance optimization:
- Reduces database hits for frequently accessed configuration
- Cache refresh replaces the in-memory values; no scheduled or automatic invalidation is configured

---

## � System Architecture Diagrams

### 1. High-Level System Architecture
Comprehensive overview showing the flow from REST clients through Spring Boot to external services:

```mermaid
graph TB
    subgraph "External Clients"
        Client["REST API Client"]
    end
    
    subgraph "Spring Boot Application"
        API["NotificationController"]
        
        subgraph "Service Layer"
            NS["NotificationService"]
            NLS["NotificationLogService"]
            PSS["ProviderSelectionService"]
            CCS["ConfigCacheService"]
        end
        
        subgraph "Factory Pattern"
            CF["ChannelFactory"]
            PF["ProviderFactory"]
        end
        
        subgraph "Channel Implementations"
            ECS["EmailChannelService"]
            SMCS["SmsChannelService"]
            WACS["WhatsAppChannelService"]
        end
        
        subgraph "Provider Implementations"
            AWSES["AwsEmailProviderService"]
            AWSSNS["AwsSmsProviderService"]
            TWILIO["TwilioSmsProviderService"]
            TWWA["TwilioWhatsAppProviderService"]
        end
        
        subgraph "Data Access"
            REPO["Repositories"]
            NLR["NotificationLogRepository"]
            UR["UserRepository"]
            CR["ConfigRepository"]
            NTR["NotificationTemplateRepository"]
        end
    end
    
    subgraph "External Services"
        AWS["AWS Services<br/>SES / SNS"]
        TWIL["Twilio APIs<br/>SMS / WhatsApp"]
    end
    
    subgraph "Data Storage"
        DB[("MySQL Database<br/>Notification Logs")]
        CACHE[("Cache<br/>Provider Config")]
    end
    
    Client -->|REST POST/GET| API
    API --> NS
    
    NS --> CF
    NS --> NLS
    NS --> REPO
    
    CF --> ECS
    CF --> SMCS
    CF --> WACS
    
    ECS --> PF
    SMCS --> PF
    WACS --> PF
    
    PF --> AWSES
    PF --> AWSSNS
    PF --> TWILIO
    PF --> TWWA
    
    ECS --> AWSES
    SMCS --> AWSSNS
    SMCS --> TWILIO
    WACS --> TWWA
    
    AWSES -->|HTTPS| AWS
    AWSSNS -->|HTTPS| AWS
    TWILIO -->|HTTPS| TWIL
    TWWA -->|HTTPS| TWIL
    
    NLS --> NLR
    PSS --> CCS
    CCS --> CACHE
    NLR --> DB
    UR --> DB
    CR --> DB
    NTR --> DB
```

---

### 2. Notification Sending - Sequence Diagram
Synchronous request path. The notification log is created as PENDING, then updated with the final result; each provider attempt is recorded separately.

```mermaid
sequenceDiagram
    participant Client as REST Client
    participant Controller as NotificationController
    participant NotifService as NotificationService
    participant ChannelFactory as ChannelFactory
    participant Channel as Channel Service<br/>Email/SMS/WhatsApp
    participant ProviderFactory as ProviderFactory
    participant Provider as Provider Service<br/>AWS/Twilio
    participant StateService as NotificationRequestStateService
    participant AttemptService as NotificationAttemptService
    participant Repo as NotificationLogRepository
    participant ExtAPI as External API<br/>AWS/Twilio
    
    Client->>Controller: POST /send (NotificationRequest)
    activate Controller
    Controller->>NotifService: enqueueNotification(request)
    activate NotifService
    
    Note over NotifService,Repo: Claim requestId with a unique database constraint before sending
    NotifService->>Repo: createPending(request, notificationId)
    Repo-->>NotifService: Claim succeeds or duplicate key
    
    alt Existing SUCCESS
        NotifService-->>Controller: Return existing response
    else Existing active PENDING
        NotifService-->>Controller: Return HTTP 409
    else New or reclaimable request
        NotifService->>ChannelFactory: getChannel(NotificationChannel)
        activate ChannelFactory
        ChannelFactory-->>NotifService: NotificationChannelService
        deactivate ChannelFactory
        
        NotifService->>Channel: send(request)
        activate Channel
        
        Channel->>ProviderFactory: getProvider(channel, provider)
        activate ProviderFactory
        ProviderFactory-->>Channel: NotificationProviderService
        deactivate ProviderFactory
        
        Channel->>Provider: send(request)
        activate Provider
        Provider->>ExtAPI: HTTPS Request
        activate ExtAPI
        ExtAPI-->>Provider: Success/Failure
        deactivate ExtAPI
        Provider-->>Channel: NotificationSendResult
        deactivate Provider
        
        Channel->>AttemptService: record(provider attempt)
        Channel-->>NotifService: NotificationSendResult
        deactivate Channel
        
        NotifService->>StateService: complete(notificationId, result)
        StateService->>Repo: Update NotificationLog state
        Repo-->>StateService: Updated entity
        
        NotifService-->>Controller: NotificationResponse or delivery error
    end
    
    deactivate NotifService
    Controller-->>Client: Success response or error response
    deactivate Controller
```

---

### 3. Factory Pattern & Provider Architecture
Shows registered channel providers. Only SMS currently has more than one provider.

```mermaid
graph LR
    subgraph "Factory Pattern Implementation"
        CF["<b>ChannelFactory</b><br/>Maps: NotificationChannel<br/>→ NotificationChannelService"]
        EM["<b>EMAIL Channel</b><br/>EmailChannelService"]
        SM["<b>SMS Channel</b><br/>SmsChannelService"]
        WA["<b>WHATSAPP Channel</b><br/>WhatsAppChannelService"]
        
        CF -->|NotificationChannel.EMAIL| EM
        CF -->|NotificationChannel.SMS| SM
        CF -->|NotificationChannel.WHATSAPP| WA
    end
    
    subgraph "Provider Selection & Factory"
        DIR["Request specifies<br/>Channel"]
        PSS["ProviderSelectionService<br/>Fetches config from cache"]
        PF["<b>ProviderFactory</b><br/>Maps: Channel + Provider<br/>→ NotificationProviderService"]
        
        DIR --> PSS
        PSS --> PF
    end
    
    subgraph "Email Providers"
        AWSE["AWS SES<br/>AwsEmailProviderService"]
        PF -->|AWS_SES| AWSE
    end
    
    subgraph "SMS Providers"
        AWSS["AWS SNS<br/>AwsSmsProviderService"]
        TWSMS["Twilio SMS<br/>TwilioSmsProviderService"]
        PF -->|AWS_SNS| AWSS
        PF -->|TWILIO_SMS| TWSMS
    end
    
    subgraph "WhatsApp Providers"
        TWWA["Twilio WhatsApp text<br/>TwilioWhatsAppProviderService"]
        PF -->|TWILIO_WHATSAPP| TWWA
    end
    
    style CF fill:#4A90E2,color:#fff
    style PF fill:#7B68EE,color:#fff
    style DIR fill:#F5A623,color:#000
```

---

### 4. REST API Endpoints & Data Models
Shows the three main API endpoints and their request/response models:

```mermaid
graph TB
    Client["REST API Client"]
    
    subgraph "NotificationController<br/>/notification-service"
        subgraph "POST Endpoints"
            EP1["POST /send<br/>sendNotification()"]
        end
        
        subgraph "GET Endpoints"
            EP2["GET /user/{id}<br/>getUserNotifications()"]
            EP3["GET /status/{id}<br/>getStatus()"]
        end
    end
    
    subgraph "Request & Response Models"
        REQ["NotificationRequest<br/>- requestId<br/>- userId<br/>- type<br/>- channel<br/>- data"]
        RESP["NotificationResponse<br/>- id<br/>- status"]
        STATUS["NotificationStatus<br/>- status"]
        USER["UserNotification<br/>- userId<br/>- notifications[]"]
    end
    
    subgraph "Return Values"
        GR["GenericResponse<T><br/>- data: T<br/>- error: GenericError"]
    end
    
    Client -->|POST| EP1
    Client -->|GET| EP2
    Client -->|GET| EP3
    
    EP1 --> REQ
    EP1 --> RESP
    EP1 --> GR
    
    EP2 --> USER
    EP2 --> GR
    
    EP3 --> STATUS
    EP3 --> GR
    
    style EP1 fill:#52C41A,color:#fff
    style EP2 fill:#1890FF,color:#fff
    style EP3 fill:#1890FF,color:#fff
    style GR fill:#722ED1,color:#fff
```

---

### 5. Database Entities
The current JPA entities have no declared relationships; fields shown below match the entity classes.

```mermaid
erDiagram
    NOTIFICATION_LOG {
        bigint id PK
        string request_id
        string notification_id
        bigint user_id
        string event_id
        string type
        string channel
        string provider
        string provider_notification_id
        string state
        timestamp created_at
        timestamp updated_at
    }
    USER {
        bigint id PK
        string name
    }
    NOTIFICATION_TEMPLATE {
        bigint id PK
        string type
        string channel
        string subject
        string body_template
        timestamp created_at
        timestamp updated_at
    }
    CONFIG {
        bigint id PK
        string group
        string key
        string value
        timestamp created_at
        timestamp updated_at
    }
```

---

### 6. Request Processing Flow - Deduplication & Fallback
The service claims each `requestId` in the database before sending synchronously. A successful duplicate returns the stored result; an active duplicate is rejected, and failed or stale pending claims can be retried.

```mermaid
flowchart TD
    A["Incoming Notification Request"]
    A --> B["Extract requestId from Request"]
    B --> C{Matching successful log<br/>exists for requestId?}
    
    C -->|Yes| D["Return stored id and state"]
    D --> E["Do not send again"]
    
    C -->|No - New Request| F["Determine Notification Channel"]
    F --> G{Channel present?}
    
    G -->|No| H["Service catches exception"]
    H --> I["Return HTTP 400 validation error"]
    
    G -->|Yes| J["Get ChannelFactory"]
    J --> K["Get Channel Service<br/>Email/SMS/WhatsApp"]
    K --> L["Get Provider from Config"]
    L --> M["Select Enabled Providers<br/>Sorted by Rank"]
    
    M --> N["Provider Fallback Loop"]
    N --> O["Try First Provider"]
    O --> P{Success?}
    
    P -->|Yes| Q["Record successful provider attempt"]
    Q --> R["Update NotificationLog to SUCCESS"]
    R --> S["Return SUCCESS"]
    
    P -->|No| T{More Providers?}
    T -->|Yes| U["Try Next Provider<br/>in Fallback"]
    U --> O
    
    T -->|No| V["All Providers Failed"]
    V --> W["Record FAILURE and update NotificationLog"]
    W --> Z["Return HTTP 502 error<br/>with notificationId"]
    
    S --> X["Return API response"]
    Z --> X
    E --> X
    I --> X
    
    X --> Y["End"]
    
    style A fill:#4A90E2,color:#fff
    style C fill:#F5A623,color:#000
    style G fill:#F5A623,color:#000
    style E fill:#52C41A,color:#fff
    style N fill:#7B68EE,color:#fff
    style P fill:#F5A623,color:#000
    style T fill:#F5A623,color:#000
    style X fill:#52C41A,color:#fff
```

---

### 7. Service Layer Architecture & Dependencies
Comprehensive view of the service layer showing dependencies and integration points:

```mermaid
graph TB
    subgraph "External Integrations"
        AWS["AWS SDK<br/>SES / SNS"]
        TWILIO["Twilio SDK<br/>SMS / WhatsApp"]
        MYSQL["MySQL Driver"]
    end
    
    subgraph "Core Domain - Notification Service"
        NS["NotificationService<br/>(Main Orchestrator)"]
        NLS["NotificationLogService<br/>(Logging & Auditing)"]
        PSS["ProviderSelectionService<br/>(Provider Selection)"]
        CCS["ConfigCacheService<br/>(Configuration Cache)"]
        EHO["GlobalExceptionHandler<br/>(Error Handling)"]
    end
    
    subgraph "Abstraction Layer - Channels"
        IFACE["NotificationChannelService<br/>(Interface)"]
        ECS["EmailChannelService"]
        SMCS["SmsChannelService"]
        WACS["WhatsAppChannelService"]
        
        IFACE --> ECS
        IFACE --> SMCS
        IFACE --> WACS
    end
    
    subgraph "Abstraction Layer - Providers"
        PFACE["NotificationProviderService<br/>(Interface)"]
        AWSE["AwsEmailProviderService"]
        AWSS["AwsSmsProviderService"]
        TWSMS["TwilioSmsProviderService"]
        TWWA["TwilioWhatsAppProviderService"]
        
        PFACE --> AWSE
        PFACE --> AWSS
        PFACE --> TWSMS
        PFACE --> TWWA
    end
    
    subgraph "Data Access Layer"
        NLR["NotificationLogRepository"]
        UR["UserRepository"]
        CR["ConfigRepository"]
        NTR["NotificationTemplateRepository"]
    end
    
    subgraph "Factories"
        CF["ChannelFactory"]
        PF["ProviderFactory"]
    end
    
    NS -->|Uses| CF
    NS -->|Uses| PF
    NS -->|Uses| NLS
    NS -->|Uses| PSS
    
    CF -->|Creates| IFACE
    PF -->|Creates| PFACE
    
    ECS -->|Delegates to| AWSE
    SMCS -->|Delegates to| AWSS
    SMCS -->|Delegates to| TWSMS
    WACS -->|Delegates to| TWWA
    
    PSS -->|Uses| CCS
    CCS -->|Uses| CR
    
    NLS -->|Uses| NLR
    NS -->|Uses| NLR
    NS -->|Uses| UR
    
    AWSE -->|Calls| AWS
    AWSS -->|Calls| AWS
    TWSMS -->|Calls| TWILIO
    TWWA -->|Calls| TWILIO
    
    NLR -->|Persists| MYSQL
    UR -->|Persists| MYSQL
    CR -->|Persists| MYSQL
    NTR -->|Persists| MYSQL
    
    EHO -->|Catches Exceptions| NS
    
    style NS fill:#4A90E2,color:#fff
    style IFACE fill:#52C41A,color:#fff
    style PFACE fill:#52C41A,color:#fff
    style CF fill:#722ED1,color:#fff
    style PF fill:#722ED1,color:#fff
    style EHO fill:#F5A623,color:#000
```

---

## �🗄️ Database Schema

`NotificationLog`, `NotificationTemplate`, and `ConfigEntity` extend `BaseEntity` and have `createdAt`/`updatedAt` fields. `User` does not extend it.

### User Entity
```java
@Entity
public class User {
    private Long id;
    private String name;
}
```
Stores user information for tracking notification recipients.

### NotificationLog Entity ⭐
```java
@Entity
public class NotificationLog extends BaseEntity {
    private Long id;
    private String requestId;              // Unique claim key for request deduplication
    private String notificationId;         // UUID generated for each notification
    private Long userId;                   // Recipient user
    private String eventId;                // Business event identifier
    private String type;                   // DIRECT_CONTENT or TEMPLATE_BASED enum value
    private String channel;                // EMAIL, SMS, or WHATSAPP
    private String provider;               // Successful provider used
    private String providerNotificationId; // Provider's response ID for tracking
    private String state;                  // PENDING, SUCCESS, or FAILURE
    private String errorMessage;           // Failure details, when present
}
```
Stores each request's current state and final result. Individual provider attempt outcomes are kept in `NotificationAttempt`.

### NotificationTemplate Entity
```java
@Entity
public class NotificationTemplate extends BaseEntity {
    private Long id;
    private String type;        // Template type (e.g., WELCOME_EMAIL, OTP_SMS)
    private String channel;     // EMAIL, SMS, or WHATSAPP
    private String subject;     // Subject line for email templates
    private String bodyTemplate; // Template body with placeholders: {{userName}}, {{link}}, etc.
}
```
⚠️ **Not implemented yet:** the entity exists, but there is no template lookup or rendering flow; `TEMPLATE_BASED` requests are not implemented.

### ConfigEntity (Configuration)
```java
@Entity
public class ConfigEntity extends BaseEntity {
    private Long id;
    @Column(name = "`group`")
    private String group;        // notification.providers
    @Column(name = "`key`")
    private String key;          // email, sms, or whatsapp
    private String value;        // Configuration value (often in JSON format)
}
```
Stores dynamic configurations including provider rankings and enabled states.

### BaseEntity (Abstract Base Class)
```java
@MappedSuperclass
public class BaseEntity {
    private LocalDateTime createdAt;    // Automatic timestamp of creation
    private LocalDateTime updatedAt;    // Automatic timestamp of last update
}
```
Provides audit fields for entities that extend it.

### Configuration Storage Example
```json
{
  "group": "notification.providers",
  "key": "email",
  "value": {
    "providers": [
      {
        "provider": "AWS_SES",
        "enabled": true,
        "rank": 1
      }
    ]
  }
}
```

## 📊 Request Processing Flow

Current synchronous request flow:

```
1. Receive Notification Request
   POST /notifications/send
   ↓
2. Read the requested channel
   └─ A missing channel returns HTTP 400 with a validation error
   ↓
3. Claim or reuse the requestId
   └─→ Claim requestId with a unique database constraint
       ├─ Existing SUCCESS → Return its id and state
       ├─ Existing PENDING → Reject as already in progress
       └─ Existing FAILURE or stale PENDING → Reclaim and retry
   ↓
4. Route to Appropriate Channel
   └─→ Use ChannelFactory to get channel implementation
       ├─ NotificationChannel.EMAIL → EmailChannelService
       ├─ NotificationChannel.SMS → SmsChannelService
       └─ NotificationChannel.WHATSAPP → WhatsAppChannelService
   ↓
5. Select Provider via ProviderSelectionService
   ├─ Load cached provider configurations
   ├─ Filter enabled providers for channel
   ├─ Sort by rank/priority
   └─ Return ranked provider list
   ↓
6. Attempt Notification Delivery
   ├─ Try enabled providers in configured rank order
   ├─ Only SMS currently has a second registered provider
   └─ If all providers fail, return HTTP 502 with an error response containing notificationId
   ↓
7. Persist the final result
   ├─ Update NotificationLog to SUCCESS or FAILURE with provider details
   └─ Record each provider outcome separately in NotificationAttempt
   ↓
8. Return Response
   {
     "data": {
       "id": "550e8400-e29b-41d4-a716-446655440000",
       "status": "SUCCESS"
     },
     "error": null
   }
```

---

## 📝 Logging & Monitoring

The application uses SLF4J logging. Channel and provider values are added to MDC by the send path. Provider attempt outcomes are stored in `NotificationAttempt`, and the final SUCCESS or FAILURE state is stored in `NotificationLog`; there is no custom structured logging configuration.

---

## 📚 API Documentation

### Interactive Swagger UI
Access the interactive API documentation at:
```
http://localhost:8080/notification-service/swagger-ui.html
```

### OpenAPI Specification
Download or view the OpenAPI 3.0 specification:
```
http://localhost:8080/notification-service/v3/api-docs
```

This provides:
- Complete endpoint documentation
- Request/response schema definitions
- Interactive endpoint documentation
- All endpoints, including Swagger UI and the OpenAPI specification, require the `X-API-Key` header
- The OpenAPI definition does not declare an API-key security scheme, so Swagger UI does not automatically attach the header to Try-it-out requests
- Error responses and status codes

---

## 🔧 Configuration Guide

### Database Configuration
Edit `application.properties`:
```properties
spring.datasource.url=jdbc:mysql://localhost:3306/notification_db
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false
```

### AWS SES Configuration
```properties
aws.ses.region=us-east-1
aws.ses.access-key=${AWS_ACCESS_KEY}
aws.ses.secret-key=${AWS_SECRET_KEY}
aws.sns.region=us-east-1
aws.sns.access-key=${AWS_ACCESS_KEY}
aws.sns.secret-key=${AWS_SECRET_KEY}
```

### Twilio Configuration
```properties
twilio.account-sid=${TWILIO_ACCOUNT_SID}
twilio.auth-token=${TWILIO_AUTH_TOKEN}
twilio.sms-from-number=${TWILIO_SMS_FROM_NUMBER}
twilio.whatsapp-from-number=${TWILIO_WHATSAPP_FROM_NUMBER}
```

Set `aws.ses.from-email` in `application.properties` to an address verified for the configured SES account; its checked-in value is a placeholder.

---

## ⚠️ Error Handling

### Exception Hierarchy
- **AbstractException** - Base exception class
- **ValidationException** - Invalid request parameters
- **ResourceNotFoundException** - Notification not found
- **GlobalExceptionsHandler** - Centralized exception handling

### Example Error Responses

Exceptions handled outside the send method use `{"data":null,"error":{"code":...,"message":"..."}}`. For example, an unknown notification status ID returns 404:
```json
{
  "data": null,
  "error": {
    "code": 404,
    "message": "Notification with notificationId ... does not exist"
  }
}
```

Provider-send failures return HTTP 502 with the standard error wrapper and the `notificationId` for the failed attempt. Invalid requests, such as a missing channel, return HTTP 400.

---

## 🐛 Troubleshooting

### Issue: Database Connection Refused
**Solution:**
```bash
# Check MySQL is running
docker ps | grep mysql

# Verify connection string
# URL format: jdbc:mysql://host:port/database
# Ensure host, port, and credentials are correct
```

### Issue: Notification Sending Fails
**Check:**
1. Verify channel is supported (EMAIL, SMS, WHATSAPP)
2. Confirm provider credentials are valid
3. Check provider account is active and not quota-limited
4. Review application logs for detailed error messages

**Debug:**
```bash
# Enable debug logging
# Set in application.properties:
logging.level.com.axd.notificationService=DEBUG
```

### Issue: Configuration Not Loading
**Solution:**
```bash
# Restart application
mvn spring-boot:run
```

### Issue: Slow Notification Sending
**Optimization:**
1. Reduce database query count by using indexes
2. Monitor provider response times

---

## 🚀 Performance Optimization Tips

1. **Database:**
   - Create indexes on `requestId` and `userId` in `NotificationLog`
   - Use connection pooling (HikariCP configured by default)
   - Regular cleanup of old notification logs

2. **Provider Selection:**
   - Cache provider rankings
   - Pre-warm cache on startup
   - Monitor provider latencies

3. **Async Processing (not implemented yet):**
   - Kafka-based asynchronous notification sending
   - Decoupling the API response from delivery
   - Retries for failed deliveries

---

## 📖 Development Guide

### Adding a New Notification Channel

1. **Create Channel Service:**
   ```java
   @Service
   public class NewChannelService implements NotificationChannelService {
       @Override
       public NotificationSendResult send(NotificationRequest request) {
           // Implementation
       }
   }
   ```

2. **Add to ChannelFactory:**
   ```java
   channelMap.put(NotificationChannel.NEW_CHANNEL, newChannelService);
   ```

3. **Add to NotificationChannel Enum:**
   ```java
   public enum NotificationChannel {
       EMAIL, SMS, WHATSAPP, NEW_CHANNEL
   }
   ```

### Adding a New Provider

1. **Create Provider Service:**
   ```java
   @Service
   public class NewProviderService implements NotificationProviderService {
       public NotificationSendResult send(NotificationRequest request) {
           // Implementation
       }
   }
   ```

2. **Add to ProviderFactory:**
   ```java
   providerMap.put(NotificationProvider.NEW_PROVIDER, newProviderService);
   ```

3. **Update Configuration:**
   ```json
   {
     "group": "CHANNEL_PROVIDERS",
     "key": "CHANNEL_NAME",
     "value": {
       "providers": [
         {
           "name": "NEW_PROVIDER",
           "enabled": true,
           "rank": 2
         }
       ]
     }
   }
   ```

---

## 📝 License

This project is for educational and portfolio purposes.

---

## 👤 Author

**Amandeep Kumar**
Computer Science Graduate | Backend Developer | Microservices Enthusiast


---

## 📞 Support

For questions or issues, please:
- Check the troubleshooting section
- Review application logs
- Create an issue on GitHub

---

## 🎯 Future Roadmap & Improvements

- [ ] **Template-Based Notifications** - Not implemented yet
- [ ] **Kafka Integration** - Asynchronous notification processing; not implemented yet
- [ ] **WebSocket Support** - Real-time notification delivery status
- [ ] **Rate Limiting** - Per-user and per-provider rate limiting
- [ ] **Retry Mechanism** - Exponential-backoff retries are not implemented yet
- [ ] **Webhook Integration** - Provider webhooks for delivery confirmations
- [ ] **Notification Preferences** - User opt-in/opt-out per channel
- [ ] **A/B Testing** - Provider performance comparison framework
- [ ] **Analytics Dashboard** - Delivery metrics and provider performance
- [ ] **Multi-Language Support** - Template localization
- [ ] **Notification Scheduling** - Schedule notifications for future delivery
- [ ] **Batch Processing** - Bulk notification sending capability
- [ ] **Performance Monitoring** - Prometheus metrics integration
- [ ] **Admin Console** - Web UI for configuration management
- [ ] **Mobile App** - Native mobile app for status tracking

---

**Last Updated:** November 2026
**Current Version:** 0.0.1-SNAPSHOT
