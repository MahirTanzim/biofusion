# BioFusion: Requirements and System Design

Multimodal Biometric Identity Management and Verification Platform · Draft 0.1 · 25 December 2026

## Document index

| Part | Sections | Content | Status |
| --- | --- | --- | --- |
| 1 | 1–5 | Executive summary, scope, stakeholders, business requirements, SRS | Written |
| 2 | 6–8 | Use cases, architecture and diagrams, biometric subsystem | Written |
| 3 | 9–11 | Database, API, security and privacy threat model | Written |
| 4 | 12–17 | Testing, roadmap, developer guide, risks and ADRs, traceability matrix, open questions | Written |

**How items are labelled**

| Label | Prefix | Meaning |
| --- | --- | --- |
| Confirmed project constraint | C | Stated in the project brief |
| Proposed requirement | BO, BR, FR, NFR | Recommended here and open to change |
| Assumption | A | Taken as true until checked |
| Open question | OQ | Needs a decision or verification |
| Future enhancement | FE | Not part of the first release (the MVP, or minimum viable product) |

## 1. Executive summary

### The problem

Organizations often need to check that someone is the person a record says they are: an employee at a restricted area, or a member collecting a benefit. Cards can be lent and passwords shared. Biometrics (measurable physical traits such as a face or fingerprint) add evidence that is harder to hand to someone else. They also bring risks: a fingerprint cannot be reissued like a password, matching is probabilistic, and records can be misused by insiders.

### The proposed solution

BioFusion is a web platform where trained operators register people, enroll their face and fingerprint, and check a claimed identity against that enrollment. Every sensitive action is audited. Matching engines sit behind a common interface, so they can be replaced without redesigning the platform.

### Four terms that are easy to confuse

| Term | Question it answers | In BioFusion |
| --- | --- | --- |
| Identity registration | What record do we hold for this person? | Yes. It records details as supplied and does not prove legal identity |
| Biometric verification (1:1) | Does this sample match the one person claimed? | Yes, the core function |
| Biometric identification (1:N) | Who among many people is this? | Future enhancement |
| Authentication | Is this system user allowed to sign in? | Yes, for operators, using passwords. Biometrics are not used to sign in |

### What the system is and is not

| Layer | Role | Status in first release |
| --- | --- | --- |
| Biometric management platform | Records, workflows, permissions, audit | Built by this project |
| Matching engine | Turns samples into templates and compares them | Third-party open-source engines, integrated |
| Hardware integration layer | Connects cameras and scanners | Interface only; samples are uploaded files |
| Production-ready identity solution | Independently evaluated, spoof-resistant, legally assessed | Not claimed |

A **template** is the compact numeric representation derived from a sample. Managing enrollments is not recognition: recognition happens only when a real matching engine compares templates.

### Business value and limits

For an organization, the design offers consistent enrollment, traceable decisions and freedom to change matching engines. For the developer, it demonstrates backend design, integration, security and testing. It cannot show that a sample came from a live person, that registration details are true, or how accurate it would be on a given population.

### Plausible deployment

A private training institute uses BioFusion on its own server to confirm that the candidate at an exam desk is the person who enrolled. Staff capture images with ordinary equipment and upload them. A failed or uncertain check falls back to a manual document check. No government database or proprietary infrastructure is involved. A real deployment of this kind would first need a privacy assessment, spoof protection and accuracy evaluation.

## 2. Scope and assumptions

### Included in the first release

- Person registration, search, correction and deactivation.
- Face and fingerprint enrollment from uploaded images, with quality checks.
- 1:1 verification by face, fingerprint, or both combined (**fusion**).
- Revocation and deletion of enrollments.
- Role-based access, verification history, audit review and matcher health.
- A React web interface, a REST API and a Docker Compose setup.

### Excluded

- 1:N identification and duplicate detection across all enrollments.
- Iris matching (FE-01).
- Physical device drivers (FE-02) and external API clients (FE-03).
- Presentation attack detection, meaning detection of photos, masks or fake fingers (FE-04).
- Government or official identity database access, and legal identity proofing.
- Certification, offline mobile use, and multiple organizations in one installation.

### Confirmed constraints

| ID | Constraint |
| --- | --- |
| C-01 | One junior developer, working part-time |
| C-02 | No fingerprint scanner, iris scanner or dedicated biometric hardware |
| C-03 | No real people’s biometric information during initial development |
| C-04 | No access to official identity databases |
| C-05 | Face and fingerprint first; iris later |
| C-06 | 1:1 verification before any 1:N work |
| C-07 | Preferred stack: Java 21, Spring Boot, PostgreSQL, React with TypeScript, Docker Compose |

### Contradiction in the brief, resolved

The brief prefers Spring Boot 3.5.x, but free support for that line has ended: 3.5.16, released 25 June 2026, was [its last open-source release](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/). **Proposal: start on Spring Boot 4.2.x with Java 21.** [Spring Boot 4.2.0 was released on 19 November 2026](https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/). If a required library does not yet support it, use 4.1.x, which has [free support to 31 July 2027](https://endoflife.date/api/spring-boot.json).

### Matcher candidates and licensing

| Use | Candidate | License position | Still to verify |
| --- | --- | --- | --- |
| Face detection | YuNet (OpenCV Zoo) | Listed as MIT in a [redistribution of the files](https://huggingface.co/subhashhhhhh/lumen-faces) | License file in the official repository |
| Face embedding | SFace (OpenCV Zoo) | Listed as Apache 2.0 in the same source | Training data is reported as unstated, which matters for commercial use |
| Fingerprint | SourceAFIS for Java | [Apache 2.0](https://github.com/robertvazan/sourceafis-java) | Behaviour on the chosen dataset and image resolution |
| Not recommended | InsightFace pretrained models such as buffalo\_l | [Non-commercial research only](https://github.com/deepinsight/insightface/blob/e68b8b076fb11e9f75c87244d234385f0f318181/model_zoo/README.md), although the code is MIT | Not applicable |

SourceAFIS is a real matcher that runs inside Java, so fingerprint work needs no hardware and no Python service.

### Assumptions

| ID | Assumption |
| --- | --- |
| A-01 | One organization per installation |
| A-02 | At most 10,000 registered people and 10 concurrent operators |
| A-03 | Deployment on one host, CPU only |
| A-04 | Test data is synthetic identity records plus biometric datasets whose terms permit this use |
| A-05 | Operators are present during capture and follow a manual fallback procedure |
| A-06 | The interface is in English |

### Dependencies and risks

The project depends on the matcher libraries and models above, suitable datasets, and Docker. The main risks are dataset or model terms that block the intended use, thresholds that do not transfer between datasets, scope growth, and limited time. The full risk register is in Part 4.

## 3. Stakeholder and user analysis

### Stakeholders

| Stakeholder | Main interest |
| --- | --- |
| Client organization | Reliable checks, accountability, manageable cost |
| Enrolled person | Privacy, fair treatment, correction and deletion, an alternative when matching fails |
| Operators | Clear instructions and unambiguous results |
| Compliance officer | Evidence of who did what and when |
| Developer | Achievable scope and a credible portfolio |

The enrolled person is a data subject, not a system user in the first release.

### User roles

| Role | Responsibility | Technical skill expected |
| --- | --- | --- |
| Administrator | Manages accounts, roles, policies, revocation and deletion | Moderate |
| Enrollment operator | Registers people and captures samples | Basic |
| Verification operator | Checks claimed identities | Basic |
| Auditor | Reviews history and audit events, read-only | Basic to moderate |
| Support engineer | Checks service health and diagnoses faults without seeing personal data | High |

An external integration client is deferred (FE-03), since no first-release requirement needs one.

### Role-permission matrix

| Permission | Admin | Enroll op | Verify op | Auditor | Support |
| --- | --- | --- | --- | --- | --- |
| Manage users and roles | Yes | No | No | No | No |
| Register and correct persons | No | Yes | No | No | No |
| Search persons | Yes | Yes | Yes, limited fields | No | No |
| Create enrollments and add samples | No | Yes | No | No | No |
| Revoke or delete enrollments | Yes | No | No | No | No |
| Perform verification | No | No | Yes | No | No |
| View verification history | No | No | Own attempts | All | No |
| View similarity scores | No | No | No | Yes | No |
| View audit events | No | No | No | Yes | No |
| Activate fusion policy | Yes | No | No | No | No |
| View matcher health | Yes | No | No | No | Yes |

No role can download templates or stored images. Verification operators do not see scores, because repeated score feedback helps an attacker tune a fake sample. Administrators cannot enroll or verify, which limits what one compromised account can do. An administrator could still grant themselves another role, so role changes are audited and reviewed by the auditor.

### User journeys

| Journey | Path | If it goes wrong |
| --- | --- | --- |
| Registration | Enrollment operator searches for an existing record, then creates the person with a unique external reference | A duplicate reference is rejected |
| Enrollment | Operator records the consent or other legal basis, creates the enrollment, uploads samples, activates it | Without a recorded basis, upload is blocked |
| Verification | Verification operator finds the claimed person, uploads a fresh sample, receives Match, No match or Inconclusive | Staff use the manual fallback; an error is never shown as No match |
| Failed enrollment | Quality check rejects a sample and states the reason; operator recaptures | After the attempt limit, the enrollment stays incomplete and staff use a non-biometric process |
| Record correction | Operator edits identity details with a reason | A sample linked to the wrong person leads to revocation and new enrollment, never silent reassignment |
| Revocation | Administrator revokes with a reason | The enrollment cannot be used again; deletion follows the retention policy |
| Audit review | Auditor filters events by time, actor, action or person ID | A failed integrity check is flagged for investigation |

## 4. Business requirements

| ID | Business objective | How success is judged |
| --- | --- | --- |
| BO-01 | Keep accurate, correctable records of people and enrollments | Registration, correction and revocation journeys pass end-to-end tests |
| BO-02 | Verify claimed identities with face and fingerprint | Real engines produce decisions for both, and combined, on test data |
| BO-03 | Replace or add matching engines without redesign | A second test adapter passes the contract tests with no change to enrollment or verification business logic |
| BO-04 | Make sensitive actions accountable | Every action listed in FR-016 produces an audit event |
| BO-05 | Protect personal and biometric data | Security requirements pass their tests |
| BO-06 | Show sound engineering in a reproducible demonstration | A clean machine can run the demo from the README |

### Business rules

| ID | Rule |
| --- | --- |
| BR-01 | A person has a unique external reference within the installation |
| BR-02 | Biometric samples are accepted only after a consent or other legal basis is recorded |
| BR-03 | A person has at most one active enrollment; replacing it revokes the old one |
| BR-04 | An enrollment can be activated only with at least one accepted template; a missing modality stays marked as not enrolled |
| BR-05 | Verification uses only an active enrollment of an active person |
| BR-06 | Verification outcomes are Match, No match, Inconclusive or Error; only a completed comparison can produce No match |
| BR-07 | Every decision records the matcher, model, template and policy versions used |
| BR-08 | Simulated matchers are labelled in every result and cannot run in the production configuration |
| BR-09 | Templates are compared only with templates from a compatible engine and version |
| BR-10 | A Match is evidence about similarity, not proof of liveness or legal identity |
| BR-11 | A request for two modalities cannot return Match using only one, unless the active policy explicitly allows that fallback |

## 5. Software Requirements Specification

This specification follows relevant principles of ISO/IEC/IEEE 29148 (unique, testable, traceable requirements) without claiming conformance. All numeric values are **proposed targets**. None has been measured.

### 5.1 Purpose, scope and product perspective

The SRS defines the behaviour of the first release described in section 2. BioFusion is a new, self-contained web application: a browser interface, a REST API (the programming interface the browser calls), a database, protected file storage and matching engines. User classes are the roles in section 3.

### 5.2 Operating environment

The reference host for all performance targets has 4 CPU cores, 8 GB RAM, SSD storage and no GPU. It runs Linux containers through Docker Compose. Clients are current desktop versions of Chrome, Edge and Firefox. The backend uses Java 21, Spring Boot 4.2.x and PostgreSQL.

### 5.3 Functional requirements

Priority: M means required for the first release, S means should have.

| ID | Requirement | Pri. | Objective | Use case | Acceptance criterion |
| --- | --- | --- | --- | --- | --- |
| FR-001 | Authenticate users and end sessions on sign-out or 15 minutes of inactivity | M | BO-05 | All | A request with an ended session is rejected |
| FR-002 | Let administrators create, disable and assign roles to users | M | BO-05 | All | A disabled user’s next request is rejected |
| FR-003 | Register a person with a unique external reference and name, date of birth optional | M | BO-01 | UC-01 | A duplicate reference returns a conflict and creates nothing |
| FR-004 | Search persons by external reference or name, paginated | M | BO-01 | UC-01 | No page exceeds 100 records |
| FR-005 | Correct or deactivate a person, requiring a reason | M | BO-01 | UC-01 | A change without a reason is rejected |
| FR-006 | Record the legal basis, its evidence reference and time, and allow withdrawal | M | BO-05 | UC-02 | Upload without a current basis is rejected |
| FR-007 | Create, activate and report the status of an enrollment | M | BO-01 | UC-02 | A second active enrollment cannot be created |
| FR-008 | Accept face images (JPEG, PNG), create a template from exactly one detected face | M | BO-02 | UC-03 | Zero or several faces are rejected with distinct reason codes |
| FR-009 | Accept fingerprint images (PNG, BMP, TIFF) with finger position and resolution | M | BO-02 | UC-04 | Missing finger position or resolution is rejected |
| FR-010 | Assess sample quality before template creation and report reason codes | M | BO-02 | UC-03, UC-04, UC-08 | A rejected sample creates no template |
| FR-011 | Verify a claimed person by face | M | BO-02 | UC-05 | Returns a BR-06 outcome and an attempt ID |
| FR-012 | Verify a claimed person by fingerprint | M | BO-02 | UC-06 | Returns a BR-06 outcome and an attempt ID |
| FR-013 | Combine face and fingerprint results using a versioned fusion policy | M | BO-02 | UC-07 | The same inputs and policy version give the same decision |
| FR-014 | Report a timeout or matcher failure as Error with a retry indication | M | BO-02 | UC-09 | No injected failure produces Match or No match |
| FR-015 | Show verification history filtered by person, date, outcome and modality | M | BO-04 | UC-10 | Results respect the permissions in section 3 |
| FR-016 | Audit sign-ins, denied access, person and enrollment changes, verifications, revocations, deletions, policy and role changes, and audit views | M | BO-04 | All | Each listed action yields an event with actor, action, target ID, time and result |
| FR-017 | Let auditors filter and view audit events but not change them | M | BO-04 | UC-12 | No API operation updates or deletes an event |
| FR-018 | Revoke an enrollment with a reason | M | BO-01 | UC-11 | Verification against it is refused immediately |
| FR-019 | Delete templates and stored samples of revoked or withdrawn enrollments | M | BO-05 | UC-11 | Live data is removed within 24 hours of a deletion request |
| FR-020 | Show each matcher’s availability, version and whether it is simulated | M | BO-03 | UC-09 | A stopped matcher shows as unavailable within 30 seconds |
| FR-021 | Let administrators activate a new fusion policy version with a validation note | S | BO-03 | UC-07 | Earlier versions stay readable and unchanged |

UC-08 is missing or low-quality samples, and UC-02 is creating an enrollment. All twelve use cases are detailed in Part 2.

### 5.4 Non-functional requirements

| ID | Area | Requirement | How it is verified |
| --- | --- | --- | --- |
| NFR-001 | Performance | On the reference host, 95% of single-modality verifications finish within 3 s and fused ones within 5 s, at 2 concurrent verifications, images up to 5 MB, models already loaded | Load test of at least 500 requests each |
| NFR-002 | Performance | 95% of non-biometric requests finish within 500 ms with 10,000 persons and 10 concurrent users | Load test with synthetic records |
| NFR-003 | Reliability | A matcher call times out after 5 s; other functions keep working while a matcher is down | Failure injection |
| NFR-004 | Reliability | A repeated request with the same idempotency key (a request ID that prevents duplicates) creates one record | Integration test |
| NFR-005 | Availability | After a host restart, services become healthy within 5 minutes without manual repair. No uptime percentage is promised | Restart test |
| NFR-006 | Recovery | Daily encrypted backup; at most 24 hours of data lost and service restored within 4 hours. Restores must not revive deleted biometric data | Restore drill |
| NFR-007 | Scalability | The application keeps no essential state only in memory, so a matcher can be moved or replicated by configuration | Architecture review and restart test |
| NFR-008 | Maintainability | Business logic depends on a matcher interface, never on a specific engine | Automated dependency rule test |
| NFR-009 | Maintainability | At least 80% branch coverage for decision, authorization and lifecycle logic | Coverage report in CI (the automated build and test pipeline) |
| NFR-010 | Usability | A first-time operator completes enrollment and verification from a one-page guide | Observed session with at least 3 volunteers using test images |

### 5.5 Security and privacy requirements

| ID | Requirement | How it is verified |
| --- | --- | --- |
| NFR-011 | All traffic leaving the host uses TLS 1.2 or later | Configuration scan |
| NFR-012 | Templates and samples are encrypted with authenticated encryption (AES-256-GCM), with keys kept outside the database and source code | Storage inspection and tamper test |
| NFR-013 | Passwords are stored with Argon2id, are at least 12 characters, and 5 failed sign-ins lock the account for 15 minutes | Automated test |
| NFR-014 | Every endpoint denies access unless a permission grants it | Test of every role against every endpoint |
| NFR-015 | Logs and API responses contain no images, templates, passwords, keys or internal file paths | Automated scan using marker data |
| NFR-016 | Uploads are at most 5 MB and 4096 by 4096 pixels, checked by content, not only file name | Malformed and oversized file tests |
| NFR-017 | At most 5 verification attempts per claimed person in 10 minutes | Automated test |
| NFR-018 | Audit events are append-only and chained with hashes so that alteration is detectable | Tamper test |
| NFR-019 | No release has a known critical dependency vulnerability without a recorded exception | Scan in CI |

### 5.6 Data requirements

| Data | Examples | Proposed retention |
| --- | --- | --- |
| Identity metadata | Reference, name, date of birth | While active, then per organization policy |
| Biometric samples | Uploaded enrollment images, encrypted | While the enrollment is active, so templates can be rebuilt after a model change; can be switched off |
| Verification samples | Fresh images | Not stored after the decision |
| Templates | Face embeddings, fingerprint templates | While the enrollment is active |
| Attempts and scores | Outcome, versions, time | 12 months |
| Audit events | Actor, action, target ID | 24 months, holding no names or biometric data |

Retention periods need confirmation against the law and policy that apply. Backups expire after 30 days, and deletions are reapplied after any restore.

### 5.7 External interfaces

- **User:** web screens for each journey in section 3, with status shown in text as well as colour.
- **Software:** a versioned REST API under /api/v1, a matcher interface, PostgreSQL and protected file storage.
- **Hardware:** none in the first release. Samples enter through file upload, behind an interface that a device adapter can later implement.
- **Communication:** HTTPS between browser and server; internal services are not reachable from outside the Docker network.

### 5.8 Overall acceptance criteria

The first release is accepted when:

1. Every M requirement has a passing test linked to its ID.
2. Face and fingerprint verification run on real engines against documented datasets.
3. No open critical or high security defect remains.
4. The demonstration runs from a clean checkout.
5. An evaluation report states dataset, sample counts, thresholds and error rates, without claiming production accuracy.

### 5.9 Out of scope

The exclusions in section 2 apply. The release also provides no automatic identity decisions with legal effect, no biometric sign-in for operators and no demographic inference such as age or gender estimation.

## Early open questions

| ID | Question | Working assumption |
| --- | --- | --- |
| OQ-01 | Is this portfolio-only, or might it be used commercially? | Portfolio, with commercially usable licences preferred |
| OQ-02 | Which fingerprint and face datasets can you lawfully obtain? | Terms checked before any download is used |
| OQ-03 | May you test with your own face, given C-03? | No, datasets only |
| OQ-04 | Which country’s law would govern a real deployment? | Undecided, so no compliance claim |
| OQ-05 | How many hours a week can you give? | 10 hours, for the roadmap estimate |

## 6. Use cases and workflows

All use cases are **1:1**: the operator names the claimed person first, and the sample is compared only with that person’s template. A 1:N search across everyone (FE-06) has different error behaviour, scale and privacy impact, so no part of this design offers it.

Three rules are added to section 4:

- **BR-12:** after 5 consecutive rejected samples for one modality, capture stops and staff use the fallback procedure.
- **BR-13:** a missing modality may be added to an active enrollment. Replacing an existing template requires a new enrollment.
- **BR-14:** a state change and its audit event are saved together, or neither is saved.

Every use case requires a signed-in user with the matching permission. A request without it is denied and audited.

### UC-01 Register a person

- **Actor and trigger:** Enrollment operator; a new person presents to be enrolled.
- **Preconditions:** The operator has searched for an existing record.
- **Main flow:** Enter external reference and name; the system validates, saves and audits.
- **Alternatives:** An existing record is found and opened. Details are corrected, or the person deactivated, with a reason.
- **Failures:** Duplicate reference or invalid fields; nothing is saved.
- **Postconditions:** One active person record exists. **Rules:** BR-01, BR-14.
- **Acceptance:** FR-003 to FR-005 pass, including two simultaneous registrations with the same reference.

### UC-02 Create an enrollment

- **Actor and trigger:** Enrollment operator; a registered person needs biometric enrollment.
- **Preconditions:** The person is active and a consent or other legal basis is available.
- **Main flow:** Record the basis; create a draft enrollment; add samples (UC-03, UC-04); activate.
- **Alternatives:** Save as draft and finish later. Replace an active enrollment, which revokes the old one on activation.
- **Failures:** No legal basis; no accepted template at activation.
- **Postconditions:** Enrollment is Draft or Active. **Rules:** BR-02, BR-03, BR-04, BR-13.
- **Acceptance:** FR-006 and FR-007 pass; concurrent activations leave one active enrollment.

### UC-03 Enroll a face

- **Actor and trigger:** Enrollment operator; uploads a face image.
- **Preconditions:** A draft enrollment, or an active one without a face; face matcher available.
- **Main flow:** Validate the file; detect one face; check quality; extract the template; encrypt and store template and sample.
- **Alternatives:** Sample retention switched off, so only the template is stored.
- **Failures:** Invalid file; zero or several faces; low quality (UC-08); matcher failure (UC-09).
- **Postconditions:** One face template exists, or nothing changed. **Rules:** BR-02, BR-08, BR-12.
- **Acceptance:** FR-008 and FR-010 pass; a failed attempt leaves no orphan file.

### UC-04 Enroll a fingerprint

- **Actor and trigger:** Enrollment operator; uploads a fingerprint image.
- **Preconditions:** A draft enrollment, or an active one without that finger.
- **Main flow:** Select finger position and resolution; validate; check quality; extract, encrypt and store.
- **Alternatives:** Enroll a second finger in case the first is damaged.
- **Failures:** Invalid file or missing resolution; low quality (UC-08); matcher failure (UC-09).
- **Postconditions:** A template exists for that finger, or nothing changed. **Rules:** BR-02, BR-12.
- **Acceptance:** FR-009 and FR-010 pass.

### UC-05 Verify a claimed identity by face

- **Actor and trigger:** Verification operator; a person claims to be a registered individual.
- **Preconditions:** Active person and enrollment with a face template.
- **Main flow:** Find the claimed person; upload a fresh image; the system checks quality, compares, applies the policy and records the attempt.
- **Alternatives:** Inconclusive result leads to one recapture or the manual procedure.
- **Failures:** Not enrolled; low quality; rate limit reached; incompatible template version; matcher failure.
- **Postconditions:** One attempt recorded; the fresh image is discarded. **Rules:** BR-05, BR-06, BR-07, BR-09, BR-10.
- **Acceptance:** FR-011 passes with genuine, impostor and poor-quality test cases.

### UC-06 Verify a claimed identity by fingerprint

- **Actor and trigger:** Verification operator; as UC-05.
- **Preconditions:** Active enrollment with a template for the chosen finger.
- **Main flow:** Find the person; choose the finger; upload; compare with that finger only; decide and record.
- **Alternatives:** Try another enrolled finger as a new attempt.
- **Failures:** Finger not enrolled; otherwise as UC-05.
- **Postconditions and rules:** As UC-05.
- **Acceptance:** FR-012 passes with same-finger, different-finger and different-person cases.

### UC-07 Perform multimodal verification

- **Actor and trigger:** Verification operator; policy or risk calls for both face and fingerprint.
- **Preconditions:** Templates for both; an active fusion policy.
- **Main flow:** Upload both samples; compare each; apply the fusion policy; record each result and the final outcome.
- **Alternatives:** Results disagree, giving Inconclusive.
- **Failures:** One modality missing or rejected gives Inconclusive; a matcher failure gives Error.
- **Postconditions:** One attempt with a result per modality. **Rules:** BR-06, BR-07, BR-11.
- **Acceptance:** FR-013 passes for every row of the decision table in section 8.

### UC-08 Handle missing or low-quality samples

- **Actor and trigger:** Either operator; a sample is absent or fails a check.
- **Preconditions:** Enrollment or verification is in progress.
- **Main flow:** Show the reason code and advice; operator recaptures.
- **Alternatives:** Use another finger, or the non-biometric fallback.
- **Failures:** BR-12 limit reached.
- **Postconditions:** No template and no No match result come from a rejected sample. **Rules:** BR-06, BR-11, BR-12.
- **Acceptance:** Each reason code is reproducible with a test file.

### UC-09 Handle a matcher timeout or failure

- **Actor and trigger:** The system; a matcher call times out or fails.
- **Preconditions:** An extraction or comparison was requested.
- **Main flow:** Cancel or abandon the call; record Error; tell the operator whether to retry; update health status.
- **Alternatives:** Repeated failures pause calls to that matcher briefly (a circuit breaker).
- **Failures:** The database is also unavailable, so the request fails and no outcome is reported.
- **Postconditions:** No Match or No match is produced. **Rules:** BR-06, BR-14.
- **Acceptance:** FR-014, FR-020 and NFR-003 pass under failure injection.

### UC-10 Review verification history

- **Actor and trigger:** Verification operator or auditor; a past attempt needs checking.
- **Preconditions:** Signed in.
- **Main flow:** Filter, page through and open attempts.
- **Alternatives:** Auditor also sees scores and versions.
- **Failures:** Invalid filter; an operator asking for another operator’s attempt gets “not found”.
- **Postconditions:** No data changes apart from audit events. **Rules:** BR-07.
- **Acceptance:** FR-015 passes for each role.

### UC-11 Revoke and delete an enrollment

- **Actor and trigger:** Administrator; withdrawal, error, compromise or end of retention.
- **Preconditions:** The enrollment exists.
- **Main flow:** Give a reason; revoke immediately; request deletion; remove templates and samples; record completion.
- **Alternatives:** Revoke only. Scheduled retention job starts deletion.
- **Failures:** File deletion fails, so it is retried and shown as pending.
- **Postconditions:** Enrollment unusable; history keeps identifiers, not biometric data. **Rules:** BR-02, BR-05, BR-14.
- **Acceptance:** FR-018 and FR-019 pass, including a restore followed by reapplied deletions.

### UC-12 Review audit events

- **Actor and trigger:** Auditor; periodic review or incident.
- **Preconditions:** Signed in with audit permission.
- **Main flow:** Filter events; open details; run the integrity check.
- **Alternatives:** Follow one person or actor over time.
- **Failures:** Integrity check reports the first broken link.
- **Postconditions:** The review itself is audited. **Rules:** BR-14.
- **Acceptance:** FR-016, FR-017 and NFR-018 pass.

## 7. System architecture

The recommendation is a **modular monolith** (one deployable application with strict internal modules) in Spring Boot, plus one small Python service for face matching. Fingerprint matching runs inside the Java application. Diagrams are given as Mermaid source that can be pasted into any Mermaid renderer or a repository README.

### 7.1 Key decisions

| Decision | Reason | Cost accepted |
| --- | --- | --- |
| Modular monolith | One developer, one database, simple transactions and deployment | Modules scale together |
| Separate face service (Python, FastAPI) | Face model tooling is strong in Python, and a native crash stays outside the main application | A network call and a second language |
| SourceAFIS in the Java process | It is a Java library, so a service would add work without benefit | No crash or memory isolation; runs on a bounded thread pool with image size limits |
| One matcher interface | Engines can be replaced and simulated in tests | Engine-specific features need explicit extension |
| Stateless face service | It never touches the database or sample store | Reference templates travel with each comparison |
| Server-side sessions in a secure cookie, with CSRF protection (against forged cross-site requests) | Sessions can be revoked at once and there is one browser client | External API clients will need another method |
| Synchronous verification | The operator waits for the answer, and volumes are small | Slow matchers hold a request open |
| Hardware adapter as an interface only | No devices are available | Device behaviour stays untested |

No message broker, microservice split or Kubernetes is proposed, because no requirement needs them.

### 7.2 System context

```mermaid
flowchart LR
  ENR[Enrollment operator] --> BF[BioFusion]
  VER[Verification operator] --> BF
  ADM[Administrator] --> BF
  AUD[Auditor] --> BF
  SUP[Support engineer] --> BF
  EXT[External client - future] -.-> BF
  DEV[Capture device - future] -.-> BF
```

### 7.3 Containers

A container here is a separately running part of the system.

```mermaid
flowchart LR
  B[Browser - React app] -->|HTTPS| P[Reverse proxy]
  P --> A[Spring Boot application]
  A --> DB[(PostgreSQL)]
  A --> FS[(Encrypted sample store)]
  A -->|internal HTTP| F[Face matcher - Python FastAPI]
```

### 7.4 Modules and dependencies

| ID | Module | Owns |
| --- | --- | --- |
| MOD-IAM | identity and access | Users, roles, sessions |
| MOD-PERSON | person | Identity records |
| MOD-ENROL | enrollment | Legal basis, enrollments, templates, deletion |
| MOD-VERIFY | verification | Attempts, orchestration, history |
| MOD-MATCH | matching | Matcher interface, adapters, health |
| MOD-POLICY | policy | Versioned thresholds and fusion rules |
| MOD-AUDIT | audit | Append-only events and integrity check |
| MOD-STORE | storage | Encryption and sample files |

```mermaid
flowchart TD
  V[verification] --> E[enrollment]
  V --> M[matching]
  V --> L[policy]
  E --> R[person]
  E --> M
  E --> S[storage]
  V --> AU[audit]
  E --> AU
  R --> AU
  L --> AU
  I[identity and access] --> AU
```

Dependencies point one way and have no cycles. Modules call each other’s public service interfaces, never each other’s tables. An automated architecture test enforces this.

### 7.5 Deployment

```mermaid
flowchart TB
  C[Operator computer] -->|HTTPS 443| P
  subgraph H[Single Docker host]
    P[proxy container]
    A[app container]
    F[face-matcher container]
    D[db container]
    VS[(samples volume)]
    VD[(database volume)]
    K[/secret files/]
    P --> A
    A --> F
    A --> D
    A --> VS
    D --> VD
    K -.-> A
    K -.-> F
    K -.-> D
  end
  A -.->|encrypted backup| BK[(Off-host backup)]
  D -.->|encrypted backup| BK
```

Only the proxy publishes a port. One host is a single point of failure, which the first release accepts.

### 7.6 Trust, authentication and authorization boundaries

A trust boundary is a point where data must be checked again because it comes from a less trusted place.

```mermaid
flowchart LR
  subgraph T0[Untrusted zone]
    B[Browser and uploaded files]
  end
  subgraph T1[Edge zone]
    P[Reverse proxy - TLS and size limits]
  end
  subgraph T2[Application zone]
    AN[Authentication - session and CSRF]
    AZ[Authorization - permission check]
    BL[Business modules]
  end
  subgraph T3[Restricted zone]
    F[Face matcher]
    D[(Database)]
    S[(Sample store)]
  end
  B --> P --> AN --> AZ --> BL
  BL --> F
  BL --> D
  BL --> S
```

Authentication establishes who is calling. Authorization is checked on every operation, including ownership rules such as an operator’s own attempts. The face service accepts only calls carrying a service secret, and validates its input even though the caller is internal.

### 7.7 Biometric data flow

```mermaid
flowchart TD
  U[Uploaded image] --> VAL[File validation]
  VAL --> Q[Quality assessment]
  Q -->|rejected| X[Reason code - image discarded]
  Q --> PP[Preprocessing]
  PP --> EX[Template extraction]
  EX --> K{Purpose}
  K -->|enrollment| ET[Encrypted template]
  K -->|enrollment| ES[Encrypted sample]
  K -->|verification| C[Compare with reference template]
  ET -.->|decrypted in memory| C
  C --> SC[Similarity score]
  SC --> POL[Decision policy]
  POL --> O[Outcome and audit event]
```

### 7.8 Verification sequence

```mermaid
sequenceDiagram
  actor O as Verification operator
  participant A as Application
  participant D as Database
  participant F as Face matcher
  participant G as Fingerprint adapter
  O->>A: Verify person with two samples and idempotency key
  A->>A: Check permission, rate limit and files
  A->>D: Create attempt as PENDING and load templates
  par Face
    A->>F: Extract and compare
    F-->>A: Score, quality, versions
  and Fingerprint
    A->>G: Extract and compare
    G-->>A: Score, quality, versions
  end
  A->>A: Apply active policy version
  A->>D: Save results, outcome and audit event in one transaction
  A-->>O: Outcome and attempt ID, no scores
```

No database transaction stays open while a matcher runs. A scheduled task marks attempts left PENDING by a crash as Error.

### 7.9 Failure-handling sequence

```mermaid
sequenceDiagram
  actor O as Verification operator
  participant A as Application
  participant D as Database
  participant F as Face matcher
  O->>A: Verify by face
  A->>D: Create attempt as PENDING
  A->>F: Extract and compare
  Note over A,F: No reply within 5 seconds
  A->>A: Cancel call and record TIMEOUT
  A->>D: Save outcome ERROR and audit event
  A-->>O: Error, safe to retry with a new key
  Note over A: Repeated failures open a circuit breaker
  O->>A: Verify by face again
  A-->>O: Error, matcher unavailable
```

An in-process fingerprint comparison cannot always be forcibly stopped. On timeout its late result is discarded, and the bounded pool stops stuck work from exhausting the application.

### 7.10 Integration boundaries

| Boundary | Contract | First release |
| --- | --- | --- |
| Browser to application | REST over HTTPS | Built |
| Application to matchers | BiometricMatcher interface | Face over internal HTTP, fingerprint in process |
| Capture device | Adapter that returns a sample and its capture details | File upload only |
| External systems | Versioned API with separate client credentials | FE-03 |
| Official identity sources | None | Excluded |

## 8. Biometric subsystem design

A comparison produces a similarity score, not an identity. A policy turns scores into outcomes, and only evaluation on suitable data shows how often those outcomes are wrong.

### 8.1 Five kinds of data

| Data | What it is | Sensitivity and handling |
| --- | --- | --- |
| Raw image | The captured or uploaded picture | Highest; encrypted if retained, never logged or returned |
| Template | Numbers derived from a sample, such as a face embedding or fingerprint features | High; encrypted and bound to one engine version |
| Similarity score | One engine’s measure of how alike two templates are | Restricted to auditors; meaningless without engine and version |
| Match decision | The policy’s outcome | Visible to the operator |
| Enrollment metadata | Status, dates, modality, finger position, versions | Personal data, but not biometric content |

### 8.2 Lifecycle

| Stage | Face | Fingerprint |
| --- | --- | --- |
| 1. Acquisition | Uploaded JPEG or PNG | Uploaded PNG, BMP or TIFF with finger position and resolution |
| 2. Quality | One face, detector confidence, face size, blur, brightness, head pose estimate | Dimensions, resolution, contrast and usable area; basic checks only |
| 3. Preprocessing | Correct orientation, detect and align the face | Grayscale conversion and resolution handling |
| 4. Extraction | YuNet detection, then SFace embedding | SourceAFIS template |
| 5. Protection and storage | Encrypted template with engine, model and format version | Same |
| 6. Matching | Cosine similarity of embeddings | SourceAFIS similarity score |
| 7. Interpretation | Face-specific thresholds | Fingerprint-specific thresholds |
| 8. Fusion | Policy combines the two decisions | As left |
| 9. Decision | Match, No match, Inconclusive or Error | As left |
| 10. Audit and evaluation | Record versions and outcome | As left |

Quality limits are configuration values to be tuned on a development set. SourceAFIS is used here only for matching. [NIST’s NFIQ 2](https://www.nist.gov/services-resources/software/nfiq-2) is a candidate for fingerprint quality scoring (FE-07); its integration, licence and input requirements need checking.

**Template protection limits.** Encryption protects stored templates, but they are decrypted in memory to be compared. The first release does not provide cancelable or irreversible template schemes. Revoking a template in BioFusion cannot change the person’s face or finger.

**Model changes.** Templates from different models are not comparable (BR-09). A new model requires rebuilding templates from retained samples, or recapturing people, followed by new threshold validation.

### 8.3 Matcher contract

The BiometricMatcher interface offers three operations.

| Operation | Input | Output |
| --- | --- | --- |
| describe | None | Modality, engine, model version, template format, simulated flag, availability |
| extract | Sample bytes, content type, capture details, deadline | Template, quality result with reason codes, versions |
| compare | Probe template, reference template, deadline | Raw score, score direction, versions, duration |

Errors are typed and never expressed as a low score:

| Error code | Meaning | Operator outcome | Retry |
| --- | --- | --- | --- |
| UNSUPPORTED\_INPUT | Format or capture details not accepted | Rejected request | With a valid file |
| NO\_SUBJECT, MULTIPLE\_SUBJECTS | No usable subject, or more than one face | Inconclusive, or rejected at enrollment | Recapture |
| LOW\_QUALITY | Below quality limits | Inconclusive, or rejected at enrollment | Recapture |
| INCOMPATIBLE\_TEMPLATE | Version or format mismatch | Error | No; re-enroll or rebuild |
| TIMEOUT | Deadline passed | Error | Yes |
| UNAVAILABLE | Engine not ready or circuit open | Error | Later |
| INTERNAL | Any other failure | Error | Once, then report |

### 8.4 Matcher definitions

| Property | Face | Fingerprint | Simulated | Iris (FE-01) |
| --- | --- | --- | --- | --- |
| Implementation | YuNet and SFace | SourceAFIS | Fixed scripted responses | Not selected |
| Runs as | Python service | Java module | Java test adapter | Not defined |
| Score | Cosine similarity, higher is more alike | Non-negative similarity, higher is more alike | Scripted, no biometric meaning | Depends on engine |
| Version recorded | Both model file checksums and service version | Library version and template format | Script version | Required |
| Quality | Checks in 8.2 | Basic checks in 8.2 | Scripted | Required |
| Timeout | 5 s, call cancelled | 5 s, late result discarded | Can inject delays | 5 s unless justified |
| Availability | Health check confirms models are loaded | Startup self-test | Always marked simulated | Health check required |
| Evaluation | Face dataset protocol | Fingerprint dataset protocol | Contract tests only | Own dataset protocol |

### 8.5 Four things that must not be confused

| Kind | What it does | What it does not show |
| --- | --- | --- |
| Real matcher | Computes a score from actual features | That it is accurate enough for a given use |
| Simulated matcher | Returns scripted results to test workflows | Anything about recognition |
| Hardware adapter | Obtains samples from a device | It performs no matching |
| Certified or independently evaluated matcher | A specific version assessed by an outside party for stated conditions | Accuracy under other conditions, or of the whole system |

BioFusion claims no certified matcher. The simulated matcher is disabled by default. The production profile refuses to start if it is enabled, and every simulated result is flagged in the database, API and screen (BR-08).

### 8.6 Scores, thresholds and calibration

Face and fingerprint scores have different ranges and statistical meanings, so they are never added or averaged directly. Each modality has two thresholds:

- A score at or above the **accept threshold** is a match.
- A score below the **reject threshold** is a non-match.
- A score between them is inconclusive.

Thresholds are chosen on a calibration set and then measured on a separate test set containing different people. The choice depends on how costly a false acceptance is compared with a false rejection. Library example values are starting points only. Until validation is done, a development policy is marked **uncalibrated**, the flag appears on every result, and the production profile refuses it.

### 8.7 Fusion policy, version 1

Version 1 combines the two three-state decisions, so it needs no weights.

| Face | Fingerprint | Outcome |
| --- | --- | --- |
| Match | Match | Match |
| No match | No match | No match |
| Match | No match | Inconclusive |
| Inconclusive or unusable sample | Any completed result or unusable sample | Inconclusive |
| Error | Any | Error |

The table applies in either order. A person not enrolled in a requested modality, or a missing sample, gives Inconclusive with a reason code. No single-modality fallback is allowed in version 1.

Requiring both to match is expected to reduce false acceptances and increase false rejections. The size of each effect must be measured. **Manual review** means the operator follows the organization’s fallback procedure; an in-system review queue is FE-05.

**Score-level fusion (FE-08)** would convert each score to a comparable, calibrated value and combine them with weights, possibly taking quality into account. Weights chosen by intuition can let a weak modality override a strong one, so they must be fitted and tested on separate data. Pairing faces and fingerprints from unrelated datasets creates artificial people. That is useful for testing software, but weak evidence of real combined accuracy.

Every policy is immutable once activated. It records its version, thresholds, rules, the matcher versions it was validated for, a validation note and who activated it. A matcher version the policy does not list produces Error, not a silent reuse of old thresholds.

### 8.8 Audit and evaluation

Each attempt stores per-modality scores, quality reason codes, matcher and model versions, policy version, timing and outcome, but no images or templates. Operational history is not accuracy evidence, because the true identity of each claimant is unknown. Accuracy is measured offline with labelled genuine (same person) and impostor (different person) pairs, as set out in section 12.

## 9. Database design

PostgreSQL holds records, encrypted templates and audit events. Encrypted image files live outside it. The schema is **normalized** (each fact stored once) and split into `app` for ordinary data and `bio` for biometric data.

### 9.1 Entities and relationships

| Entity | Purpose | Relationships |
| --- | --- | --- |
| app\_user, role, permission | Operators and their rights | Many-to-many through user\_role and role\_permission |
| person | Identity metadata | One person, many enrollments and legal bases |
| legal\_basis | Why biometrics may be processed | One basis, many enrollments of the same person |
| enrollment | Lifecycle of a person’s biometrics | One enrollment, many templates |
| modality | Face, fingerprint, later iris | Referenced by templates and results |
| biometric\_template | Encrypted template | Zero or one retained sample here; the table permits more |
| biometric\_sample | Pointer to an encrypted file | Belongs to one template |
| matcher\_registration | Exact engine and model versions | Needed for BR-07 and BR-09 |
| fusion\_policy | Versioned thresholds and rules | One policy, many attempts |
| verification\_attempt | One verification request | One to two modality results |
| modality\_result | Score and decision per modality | Belongs to one attempt |
| idempotency\_record | Stops duplicate requests | Belongs to a user |
| audit\_event | Append-only history | Holds IDs without foreign keys, so it outlives records |

No device table exists yet, because there are no devices (FE-02). Modality is a lookup table so that iris can be added by migration.

### 9.2 Initial schema

The script below was run successfully on PostgreSQL 16. Its constraints have not yet been exercised by tests. UUID identifiers are generated by the application.

```sql
CREATE SCHEMA app;
CREATE SCHEMA bio;

CREATE TABLE app.app_user (
  id uuid PRIMARY KEY,
  username text NOT NULL,
  password_hash text NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  failed_logins int NOT NULL DEFAULT 0 CHECK (failed_logins >= 0),
  locked_until timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_user_name ON app.app_user (lower(username));
CREATE TABLE app.role (code text PRIMARY KEY);
CREATE TABLE app.permission (code text PRIMARY KEY);
CREATE TABLE app.role_permission (
  role_code text REFERENCES app.role,
  permission_code text REFERENCES app.permission,
  PRIMARY KEY (role_code, permission_code));
CREATE TABLE app.user_role (
  user_id uuid REFERENCES app.app_user,
  role_code text REFERENCES app.role,
  PRIMARY KEY (user_id, role_code));

CREATE TABLE app.person (
  id uuid PRIMARY KEY,
  external_ref varchar(64) NOT NULL UNIQUE,
  full_name varchar(200),
  date_of_birth date,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  anonymized_at timestamptz,
  version int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (full_name IS NOT NULL OR anonymized_at IS NOT NULL));
CREATE INDEX ix_person_name ON app.person (lower(full_name) text_pattern_ops);

CREATE TABLE app.legal_basis (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  basis_type text NOT NULL,
  evidence_ref varchar(200) NOT NULL,
  recorded_by uuid NOT NULL REFERENCES app.app_user,
  recorded_at timestamptz NOT NULL DEFAULT now(),
  withdrawn_at timestamptz,
  UNIQUE (id, person_id));

CREATE TABLE app.enrollment (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  legal_basis_id uuid NOT NULL,
  status text NOT NULL CHECK (status IN ('DRAFT','ACTIVE','REVOKED')),
  rejected_face int NOT NULL DEFAULT 0 CHECK (rejected_face BETWEEN 0 AND 5),
  rejected_finger int NOT NULL DEFAULT 0 CHECK (rejected_finger BETWEEN 0 AND 5),
  activated_at timestamptz,
  revoked_at timestamptz,
  revoke_reason varchar(500),
  deletion_requested_at timestamptz,
  deleted_at timestamptz,
  version int NOT NULL DEFAULT 0,
  UNIQUE (id, person_id),
  FOREIGN KEY (legal_basis_id, person_id) REFERENCES app.legal_basis (id, person_id),
  CHECK (status <> 'REVOKED' OR (revoked_at IS NOT NULL AND revoke_reason IS NOT NULL)));
CREATE UNIQUE INDEX uq_one_active_enrollment ON app.enrollment (person_id) WHERE status = 'ACTIVE';

CREATE TABLE app.modality (code text PRIMARY KEY);
INSERT INTO app.modality VALUES ('FACE'), ('FINGERPRINT');

CREATE TABLE app.matcher_registration (
  id uuid PRIMARY KEY,
  modality text NOT NULL REFERENCES app.modality,
  engine text NOT NULL,
  model_version text NOT NULL,
  template_format text NOT NULL,
  simulated boolean NOT NULL,
  registered_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (engine, model_version, template_format));

CREATE TABLE bio.biometric_template (
  id uuid PRIMARY KEY,
  enrollment_id uuid NOT NULL REFERENCES app.enrollment,
  modality text NOT NULL REFERENCES app.modality,
  finger_position smallint CHECK (finger_position BETWEEN 1 AND 10),
  matcher_id uuid NOT NULL REFERENCES app.matcher_registration,
  ciphertext bytea NOT NULL,
  nonce bytea NOT NULL CHECK (octet_length(nonce) = 12),
  key_id text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE NULLS NOT DISTINCT (enrollment_id, modality, finger_position),
  CHECK ((modality = 'FINGERPRINT') = (finger_position IS NOT NULL)));

CREATE TABLE bio.biometric_sample (
  id uuid PRIMARY KEY,
  template_id uuid NOT NULL REFERENCES bio.biometric_template ON DELETE RESTRICT,
  storage_key text NOT NULL UNIQUE,
  key_id text NOT NULL,
  content_type text NOT NULL,
  size_bytes int NOT NULL CHECK (size_bytes BETWEEN 1 AND 5242880),
  dpi int CHECK (dpi > 0));
CREATE INDEX ix_sample_template ON bio.biometric_sample (template_id);

CREATE TABLE app.fusion_policy (
  id uuid PRIMARY KEY,
  version int NOT NULL UNIQUE,
  status text NOT NULL CHECK (status IN ('DRAFT','ACTIVE','RETIRED')),
  calibrated boolean NOT NULL DEFAULT false,
  rules jsonb NOT NULL,
  validation_note text,
  activated_by uuid REFERENCES app.app_user,
  activated_at timestamptz,
  CHECK (status = 'DRAFT' OR (validation_note IS NOT NULL AND activated_at IS NOT NULL)));
CREATE UNIQUE INDEX uq_one_active_policy ON app.fusion_policy ((true)) WHERE status = 'ACTIVE';

CREATE TABLE app.verification_attempt (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  enrollment_id uuid NOT NULL,
  operator_id uuid NOT NULL REFERENCES app.app_user,
  policy_id uuid NOT NULL REFERENCES app.fusion_policy,
  mode text NOT NULL CHECK (mode IN ('FACE','FINGERPRINT','MULTIMODAL')),
  outcome text NOT NULL CHECK (outcome IN ('PENDING','MATCH','NO_MATCH','INCONCLUSIVE','ERROR')),
  simulated boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz,
  FOREIGN KEY (enrollment_id, person_id) REFERENCES app.enrollment (id, person_id),
  CHECK ((outcome = 'PENDING') = (completed_at IS NULL)));
CREATE INDEX ix_attempt_person ON app.verification_attempt (person_id, created_at DESC);
CREATE INDEX ix_attempt_operator ON app.verification_attempt (operator_id, created_at DESC);
CREATE INDEX ix_attempt_time ON app.verification_attempt (created_at DESC);

CREATE TABLE app.modality_result (
  attempt_id uuid REFERENCES app.verification_attempt ON DELETE CASCADE,
  modality text REFERENCES app.modality,
  matcher_id uuid REFERENCES app.matcher_registration,
  score double precision,
  decision text NOT NULL CHECK (decision IN ('MATCH','NO_MATCH','INCONCLUSIVE','ERROR')),
  reason_code text,
  sample_digest bytea,
  duration_ms int CHECK (duration_ms >= 0),
  PRIMARY KEY (attempt_id, modality),
  CHECK (decision <> 'NO_MATCH' OR score IS NOT NULL));
CREATE INDEX ix_result_digest ON app.modality_result (sample_digest);

CREATE TABLE app.idempotency_record (
  user_id uuid REFERENCES app.app_user,
  idem_key uuid,
  request_hash bytea NOT NULL,
  resource_id uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, idem_key));

CREATE TABLE app.audit_event (
  seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  occurred_at timestamptz NOT NULL,
  actor_id uuid,
  action text NOT NULL,
  target_type text,
  target_id uuid,
  result text NOT NULL CHECK (result IN ('SUCCESS','DENIED','FAILURE')),
  details jsonb NOT NULL DEFAULT '{}',
  prev_hash bytea NOT NULL UNIQUE,
  hash bytea NOT NULL UNIQUE);
CREATE INDEX ix_audit_time ON app.audit_event (occurred_at);
CREATE INDEX ix_audit_target ON app.audit_event (target_id, occurred_at);
CREATE INDEX ix_audit_actor ON app.audit_event (actor_id, occurred_at);

CREATE FUNCTION app.reject_change() RETURNS trigger LANGUAGE plpgsql AS
$$ BEGIN RAISE EXCEPTION 'audit events are append-only'; END $$;
CREATE TRIGGER audit_no_update BEFORE UPDATE ON app.audit_event
  FOR EACH ROW EXECUTE FUNCTION app.reject_change();
```

### 9.3 Integrity, lifecycle and deletion

- Foreign keys restrict deletion by default. Only modality results are removed together with their attempt.
- Deleting biometrics (FR-019) removes sample files, then sample rows, then template rows, and finally sets `deleted_at`. A failed step is retried.
- A person is anonymized by clearing name and date of birth. History keeps the random ID, and the external reference should be replaced with a random value.
- The application’s database account may insert and read audit events, but not delete them. A separate maintenance account purges expired events and keeps the last removed hash as the new chain anchor.
- Audit appends are serialized with a database lock, so two events cannot follow the same predecessor.

### 9.4 Where biometric files go

| Option | Strengths | Weaknesses | Verdict |
| --- | --- | --- | --- |
| Large objects or bytea in PostgreSQL | One transaction and one backup | Growing backups; images mixed with records | Not for images |
| Encrypted files on a volume | Simple and free on one host | Files and rows can drift apart; needs cleanup job | **Recommended** |
| Object storage service | Scales and supports lifecycle rules | Another service to secure and operate | FE-09 |

Templates are small, so they stay in the `bio` schema as encrypted bytes. Each encryption also binds the record ID, enrollment ID and modality, so a template copied onto another record fails to decrypt.

Only the enrollment and verification services can read `bio`. Data transfer objects (the shapes the API returns) have no fields for templates, storage keys or samples, and logging never records request bodies. A separate schema is an organizing boundary, not protection if the application itself is compromised.

### 9.5 Migrations with Flyway

Version files are immutable once merged: `V1__schema.sql` (above), `V2__roles_permissions.sql`, then one file per change. Migrations run under an owner account, and the application runs under a restricted account. Fixes are new migrations. Every build applies all migrations to an empty database. No default user or password is seeded; the first administrator is created by a one-time setup command.

## 10. API specification

The API is REST over HTTPS under `/api/v1`, using JSON, with multipart form data for uploads.

### 10.1 Common rules

- **Authentication:** a secure, HTTP-only, same-site session cookie. Every state-changing request also needs `X-CSRF-Token`. Only sign-in and the token request are open.
- **Idempotency:** `Idempotency-Key` (a UUID) is required where marked. The same key and content returns the original result. Different content gives 422, and a request still running gives 409.
- **Pagination:** `page` starts at 0, `size` defaults to 20 with a maximum of 100. Lists are newest first and return `items`, `page`, `size` and `total`.
- **Concurrency:** updates send the record’s `version`; a stale value gives 409.
- **Common statuses:** 400 invalid input, 401 not signed in, 403 not permitted, 404 not found or not yours, 409 conflict, 413 too large, 415 wrong file type, 422 cannot process, 429 rate limited, 500 unexpected, 503 unavailable. They apply wherever relevant and are not repeated below.

### 10.2 Endpoints

Key means an idempotency key is required.

| Method and path | Purpose | Permission | Success | Specific errors | Key |
| --- | --- | --- | --- | --- | --- |
| GET /auth/csrf | Get CSRF token | Open | 200 |  |  |
| POST /auth/login | Sign in | Open | 200 | 401, 429 |  |
| POST /auth/logout | End session | Signed in | 204 |  |  |
| GET /auth/me | Current user and permissions | Signed in | 200 |  |  |
| POST /persons | Register | PERSON\_WRITE | 201 | 409 duplicate | Yes |
| GET /persons | Search by `externalRef` or `name` | PERSON\_READ | 200 |  |  |
| GET /persons/{id} | View | PERSON\_READ | 200 |  |  |
| PATCH /persons/{id} | Correct or deactivate | PERSON\_WRITE | 200 | 409 stale |  |
| POST /persons/{id}/legal-bases | Record basis | ENROLLMENT\_WRITE | 201 |  | Yes |
| POST /legal-bases/{id}/withdrawal | Record withdrawal | ENROLLMENT\_WRITE | 200 | 409 |  |
| POST /persons/{id}/enrollments | Create draft | ENROLLMENT\_WRITE | 201 | 422 no basis | Yes |
| GET /enrollments/{id} | Status and modalities | PERSON\_READ | 200 |  |  |
| POST /enrollments/{id}/samples | Add sample | ENROLLMENT\_WRITE | 201 | 409, 422, 503, 504 | Yes |
| POST /enrollments/{id}/activation | Activate | ENROLLMENT\_WRITE | 200 | 409, 422 no template |  |
| POST /enrollments/{id}/revocation | Revoke | ENROLLMENT\_REVOKE | 200 | 409 |  |
| POST /enrollments/{id}/deletion-requests | Delete biometrics | ENROLLMENT\_REVOKE | 202 | 409 not revoked |  |
| POST /verifications/face | Verify by face | VERIFY | 201 | 409 no active enrollment | Yes |
| POST /verifications/fingerprint | Verify by fingerprint | VERIFY | 201 | 409 | Yes |
| POST /verifications/multimodal | Verify by both | VERIFY | 201 | 409 | Yes |
| GET /verifications | History | HISTORY\_READ\_OWN or ALL | 200 |  |  |
| GET /verifications/{id} | One attempt | HISTORY\_READ\_OWN or ALL | 200 |  |  |
| GET /audit-events | Filtered events | AUDIT\_READ | 200 |  |  |
| POST /audit-events/integrity-checks | Check hash chain | AUDIT\_READ | 200 |  |  |
| GET, POST /users | List or create users | USER\_MANAGE | 200, 201 | 409 |  |
| PATCH /users/{id} | Disable or change roles | USER\_MANAGE | 200 | 409 |  |
| GET, POST /policies | List or draft policies | POLICY\_MANAGE | 200, 201 |  |  |
| POST /policies/{id}/activation | Activate | POLICY\_MANAGE | 200 | 409, 422 |  |
| GET /matchers/health | Matcher status | MATCHER\_HEALTH\_READ | 200 |  |  |

The verification operator’s PERSON\_READ returns only ID, external reference, name and enrolled modalities. Scores appear only for users with SCORE\_READ.

A matcher failure during verification still returns 201, because an attempt was recorded; its outcome is `ERROR`. A failed enrollment sample creates nothing and returns 503 or 504.

### 10.3 Schemas and validation

| Operation | Request | Validation | Response |
| --- | --- | --- | --- |
| Sign in | username, password | Both required; same error for unknown user and wrong password | user, permissions |
| Register or correct | externalRef, fullName, dateOfBirth; reason and version to correct | Reference 1 to 64 characters of letters, digits or hyphens; name 1 to 200; date not in the future | id, externalRef, fullName, status, version |
| Legal basis | basisType, evidenceRef | Type from the organization’s list | id, recordedAt |
| Create enrollment | legalBasisId | Belongs to the person and not withdrawn | id, status |
| Add sample | modality, file, fingerPosition, dpi | NFR-016; finger position 1 to 10 and dpi required for fingerprint | modality, quality result, rejected count |
| Activate | version | At least one template | id, status |
| Revoke | reason, version | Reason 1 to 500 characters | id, status, revokedAt |
| Verify | personId plus faceImage, or fingerImage with fingerPosition and dpi, or both | As for samples | Verification object |
| History filters | personId, from, to, outcome, mode | from not after to | Page of attempts |
| Audit filters | actorId, action, targetId, from, to | from not after to | Page of events |
| User | username, password, roles, enabled | NFR-013; known roles; cannot disable yourself | id, username, roles |
| Policy | thresholds per modality, matcher IDs, validationNote | Reject threshold not above accept threshold; note required to activate | version, status, calibrated |
| Matcher health | None |  | modality, engine, modelVersion, available, simulated |

### 10.4 Examples

A recorded verification:

```json
{
  "attemptId": "7b0e2a54-1c3f-4f0a-9a57-2f9d6c1e8b10",
  "outcome": "INCONCLUSIVE",
  "reasonCodes": ["MODALITIES_DISAGREE"],
  "retryable": true,
  "simulated": false,
  "calibrated": false,
  "policyVersion": 1,
  "completedAt": "2027-01-15T09:30:00Z"
}
```

Errors use the problem details format (RFC 9457):

```json
{
  "type": "urn:biofusion:problem:low-quality",
  "title": "Sample quality too low",
  "status": 422,
  "code": "LOW_QUALITY",
  "traceId": "c41f0d9a",
  "errors": [{"field": "file", "message": "Image is too blurred"}]
}
```

### 10.5 OpenAPI outline

This outline passes OpenAPI 3.1 validation and shows one operation in full. The other paths in 10.2 follow the same pattern.

```yaml
openapi: 3.1.0
info: {title: BioFusion API, version: "1.0.0"}
servers: [{url: /api/v1}]
security: [{sessionCookie: []}]
tags: [{name: auth}, {name: persons}, {name: enrollments}, {name: verifications}, {name: audit}, {name: admin}]
paths:
  /verifications/face:
    post:
      tags: [verifications]
      summary: Verify a claimed person by face
      x-permission: VERIFY
      parameters:
        - {$ref: '#/components/parameters/IdempotencyKey'}
        - {$ref: '#/components/parameters/CsrfToken'}
      requestBody:
        required: true
        content:
          multipart/form-data:
            schema:
              type: object
              required: [personId, faceImage]
              properties:
                personId: {type: string, format: uuid}
                faceImage: {type: string, contentMediaType: application/octet-stream}
      responses:
        "201":
          description: Attempt recorded
          content:
            application/json:
              schema: {$ref: '#/components/schemas/Verification'}
        "4XX":
          description: Request refused
          content:
            application/problem+json:
              schema: {$ref: '#/components/schemas/Problem'}
components:
  securitySchemes:
    sessionCookie: {type: apiKey, in: cookie, name: BIOFUSION_SESSION}
  parameters:
    IdempotencyKey: {name: Idempotency-Key, in: header, required: true, schema: {type: string, format: uuid}}
    CsrfToken: {name: X-CSRF-Token, in: header, required: true, schema: {type: string}}
  schemas:
    Verification:
      type: object
      required: [attemptId, outcome, retryable, simulated, calibrated]
      properties:
        attemptId: {type: string, format: uuid}
        outcome: {type: string, enum: [MATCH, NO_MATCH, INCONCLUSIVE, ERROR]}
        reasonCodes: {type: array, items: {type: string}}
        retryable: {type: boolean}
        simulated: {type: boolean}
        calibrated: {type: boolean}
        policyVersion: {type: integer}
        completedAt: {type: string, format: date-time}
    Problem:
      type: object
      required: [type, title, status, code]
      properties:
        type: {type: string}
        title: {type: string}
        status: {type: integer}
        code: {type: string}
        traceId: {type: string}
        errors:
          type: array
          items:
            type: object
            properties: {field: {type: string}, message: {type: string}}
```

## 11. Security and privacy threat model

The largest risks are misuse by legitimate users, theft of biometric data and fake samples. The first two have layered controls. **Fake samples have no effective defence in the first release**, so it must not guard anything of real value.

Protected assets are samples, templates, identity records, encryption keys, policies and matcher models, credentials and audit events. The trust boundaries are those in section 7.6. STRIDE sorts threats into spoofing (S), tampering (T), repudiation (R), information disclosure (I), denial of service (D) and elevation of privilege (E).

### 11.1 Threats and controls

| ID | Threat | STRIDE | Controls | Remaining risk |
| --- | --- | --- | --- | --- |
| TH-01 | Unauthorized or fraudulent enrollment | S, E | Separate permission, legal-basis record, audit, periodic review | A dishonest operator can enroll an impostor under another name |
| TH-02 | Account takeover | S, E | Argon2id, lockout, per-address sign-in limit, session expiry | No multi-factor sign-in yet (FE-10) |
| TH-03 | Insider misuse | R, I, E | Least privilege, no bulk export, audit of views and changes, separate auditor | Collusion, or a server administrator |
| TH-04 | Biometric data theft | I | Encryption, keys outside database, no raw data in API or logs, limited retention | A compromised running application can decrypt |
| TH-05 | Replay of a captured or saved image | S | TLS, idempotency, keyed digest flags an exact reuse (BR-15) | A slightly altered copy passes |
| TH-06 | Photo, mask, screen or fake finger | S | Operator supervision and fallback only | **High**: no presentation attack detection (FE-04) |
| TH-07 | Malicious upload | T, D, E | Content check, size and pixel limits, patched decoders, server-chosen file names, unprivileged containers | Unknown decoder flaws |
| TH-08 | API abuse and guessing | S, D | Rate limits, lockout, no scores to operators, random IDs | Slow attempts spread across accounts |
| TH-09 | Matcher service compromised | T, I | Internal network only, service secret, no database access, no outbound network | It can see submitted images and return false scores |
| TH-10 | Insecure storage or backups | I, T | Encrypted backups, separate key custody, 30-day expiry, restore drill | Loss of the key loses the data |
| TH-11 | Excessive retention | I | Scheduled deletion, withdrawal flow, retention report | Copies made outside the system |
| TH-12 | Audit log altered | T, R | No updates, restricted deletion, hash chain, daily copy of the latest hash kept off the host | A database superuser can rewrite events since the last copy |
| TH-13 | Model or threshold manipulated | T, E | Model checksums verified at startup, immutable versioned policies, audited activation | One administrator can activate a weak policy |
| TH-14 | Denial of service | D | Upload and rate limits, bounded queues, timeouts, circuit breaker | A single host is easily overwhelmed |

**BR-15:** an image identical to one used in an earlier completed verification is Inconclusive with reason REUSED\_SAMPLE. Attempts that ended in Error are ignored, so a genuine retry still works.

### 11.2 Controls

| Area | Design |
| --- | --- |
| Authentication | Password, lockout and session rules in FR-001 and NFR-013 |
| Authorization | Deny by default (NFR-014), including ownership checks |
| Encryption | TLS in transit, AES-256-GCM for templates and samples, encrypted host disk for the database |
| Secrets | Mounted secret files, never in source or images; key IDs allow rotation |
| Uploads | NFR-016; decode in memory with limits; strip image metadata before storage |
| Rate limits | 5 verifications per person in 10 minutes (NFR-017); 20 sign-ins per address in 10 minutes (NFR-020) |
| Logging | Audit for accountability, application logs for faults, neither containing biometric data |
| Retention | Section 5.6, with automated jobs |
| Backups | Encrypted, access restricted, restore tested, deletions reapplied |
| Access reviews | NFR-021: an administrator and the auditor review accounts and roles every 3 months |
| Dependencies | Vulnerability and secret scanning in CI (NFR-019); pinned versions and model checksums |
| Security testing | Role matrix tests, upload tests, static analysis, dynamic scan before release |

The proposed limit of 20 sign-ins and the 3-month review interval are new targets to confirm.

### 11.3 What a match does not prove

A Match says two samples scored above a threshold. It does not show that the sample came from a living person present at that moment (**liveness**). It does not show that the enrollment details were true, or that the person is legally who the record says. Error rates also vary with image quality, equipment and population.

### 11.4 Privacy

- **Lawful ground:** identify it before collecting anything. Consent is one possibility, and it may not be freely given where refusal costs someone a job or a service.
- **Minimization:** collect only the details and modalities the purpose needs, and do not store verification images.
- **Alternative:** offer a non-biometric route with no unfair disadvantage.
- **Rights:** support access, correction, withdrawal and deletion through operator procedures.
- **Impact assessment:** complete a privacy impact assessment before any real deployment, covering purpose, necessity, risks, retention, access and transfers.
- **Local law:** have a qualified person check the laws that apply (OQ-04). This design makes no claim of legal compliance.

## 12. Testing and evaluation plan

Two different questions need two kinds of testing. **Software tests** ask whether the system does what the requirements say. **Biometric evaluation** asks how often a matcher is wrong on particular data. Passing one says nothing about the other.

### 12.1 Software tests

| Level | Scope | Tools | Exit criterion |
| --- | --- | --- | --- |
| Unit | Decision table, thresholds, lifecycle, permissions | JUnit, pytest | NFR-009 met |
| API integration | Status codes, validation, idempotency | Spring test support | Every endpoint covered |
| Database integration | Migrations, constraints, concurrency | Testcontainers with PostgreSQL | Each unique and check rule has a failing-input test |
| Matcher contract | Same suite against every adapter, including error codes | JUnit | All adapters pass |
| End to end | The journeys in section 3 | Playwright | All journeys pass |
| Authorization | Every role against every endpoint, plus ownership | Parameterized tests | No unexpected access |
| File upload | Wrong type, oversized, corrupt, pixel bombs, traversal names | Fixture files | All rejected safely |
| Failure injection | Slow, stopped or erroring matcher; database and disk faults | Simulated matcher, container controls | No false outcome, no partial record |
| Performance | NFR-001 and NFR-002 | k6 or Gatling | Targets met and results recorded |
| Security | Static analysis, dependency and secret scans, dynamic scan | CI scanners, OWASP ZAP | No open critical or high finding |

Tests use generated images and simulated matchers wherever recognition itself is not being tested.

### 12.2 Biometric measures

A **genuine** comparison uses two samples from the same source (person or finger). An **impostor** comparison uses samples from different sources.

| Measure | Meaning |
| --- | --- |
| FMR, False Match Rate | Share of impostor comparisons wrongly accepted by the matcher |
| FNMR, False Non-Match Rate | Share of genuine comparisons wrongly rejected by the matcher |
| FAR, False Acceptance Rate | Share of impostor transactions the whole system accepts, including its retry and policy rules |
| FRR, False Rejection Rate | Share of genuine transactions the whole system rejects |
| Failure to acquire or enroll | Share of attempts that yield no usable sample or template |
| ROC curve | Trade-off between true and false matches across all thresholds |
| EER, Equal Error Rate | Point where the two error rates are equal; a summary, not an operating threshold |

Inconclusive results must be reported separately. Counting them as neither success nor failure would hide errors.

### 12.3 Evaluation protocol

1. Record the dataset, its terms, the model checksums and the software versions.
2. Split by person, so nobody appears in both calibration and test sets.
3. Choose thresholds on the calibration set only.
4. Measure once on the test set, with counts and confidence intervals.
5. Report failures to acquire, quality distribution and timing.

**Sample size limits claims.** With no errors in N independent trials, the 95% upper bound on the error rate is about 3/N. Supporting an FMR below 0.1% therefore needs at least 3,000 independent impostor comparisons with no false match. Repeated use of the same people weakens independence.

### 12.4 Datasets

| Candidate | Contents | Caution |
| --- | --- | --- |
| FVC2004 DB4, set B | Synthetic fingerprints: 10 fingers with 8 impressions, 500 dpi | [Listed as free to download with no stated licence](https://github.com/robertvazan/fingerprint-datasets). Gives only 280 genuine pairs and, using one image per finger, 45 impostor pairs |
| Larger synthetic fingerprint and face sets | To be selected | Check licence, and that each identity has several samples |
| Labeled Faces in the Wild and similar | Photographs of real people | Licence statements and consent need checking on the official source |

**Conflict to resolve (OQ-06).** C-03 forbids real people’s biometric data, yet most public face and fingerprint sets come from real people. The default here is synthetic data only. That is enough to test software, but its error rates do not show real-world accuracy. Using a real-person research set would need your explicit decision and a check of its terms.

**Quality and demographics.** Break results down by quality level. Demographic comparisons need reliable, lawfully obtained labels and enough people in each group. Without them, report that fairness is unassessed. BioFusion never infers demographics from images.

## 13. Development roadmap

The minimum viable product (MVP) is about **415 hours**, or about **520 hours with a 25% contingency**. At 10 hours a week that is roughly 12 months. These are planning estimates for one junior developer and should be revised after phase 2.

| Phase | Hours | Depends on |
| --- | --- | --- |
| 1. Requirements and architecture review | 20 | None |
| 2. Project skeleton and migrations | 30 | 1 |
| 3. Person registration and enrollment | 50 | 2 |
| 4. Authentication, authorization and audit | 50 | 3 |
| 5. Face matcher | 60 | 4 |
| 6. Fingerprint matcher | 40 | 4 |
| 7. Multimodal fusion | 30 | 5, 6 |
| 8. React dashboard | 60 | 7 |
| 9. Testing and security hardening | 50 | 8 |
| 10. Docker deployment and demonstration | 25 | 9 |

Tests are written in every phase; phase 9 closes gaps. Phase 2 includes deny-by-default security and an audit interface, so nothing is built unprotected.

### Phase 1: Requirements and architecture

- **Goal and features:** agree the scope; settle OQ-01, OQ-02 and OQ-06.
- **Deliverables:** reviewed specification and a backlog linked to requirement IDs.
- **Done when:** no open question blocks phase 2. **Risk:** endless design.

### Phase 2: Skeleton and migrations

- **Goal and features:** a buildable repository, Compose database, Flyway scripts, CI.
- **Deliverables:** running empty application and schema tests.
- **Done when:** a clean checkout builds and passes. **Risk:** library support for Spring Boot 4.2.

### Phase 3: Registration and enrollment

- **Goal and features:** FR-003 to FR-007, encrypted storage, matcher interface and simulated matcher.
- **Deliverables:** person and enrollment API.
- **Done when:** UC-01 and UC-02 pass. **Risk:** encryption and file cleanup mistakes.

### Phase 4: Security and audit

- **Goal and features:** users, roles, sessions, CSRF, rate limits, hash-chained audit.
- **Deliverables:** FR-001, FR-002, FR-016, FR-017.
- **Done when:** the role matrix tests pass. **Risk:** ownership checks missed.

### Phase 5: Face matcher

- **Goal and features:** FastAPI service, quality checks, enrollment, verification, first evaluation run.
- **Deliverables:** FR-008, FR-010, FR-011, FR-014, FR-020.
- **Done when:** contract and failure tests pass. **Risk:** preprocessing errors that silently lower accuracy; test against reference outputs.

### Phase 6: Fingerprint matcher

- **Goal and features:** SourceAFIS adapter, resolution handling, synthetic data evaluation.
- **Deliverables:** FR-009, FR-012.
- **Done when:** UC-04 and UC-06 pass. **Risk:** wrong resolution distorts scores.

### Phase 7: Fusion

- **Goal and features:** versioned policy and decision table.
- **Deliverables:** FR-013, FR-021.
- **Done when:** every decision-table case passes. **Risk:** uncalibrated thresholds mistaken for validated ones.

### Phase 8: Dashboard

- **Goal and features:** screens for enrollment, verification, history, audit, administration, health; FR-015 and FR-018.
- **Deliverables:** React and TypeScript interface.
- **Done when:** end-to-end journeys pass. **Risk:** visual polish consuming time.

### Phase 9: Hardening

- **Goal and features:** performance, security scans, deletion and restore drills; FR-019.
- **Deliverables:** test and evaluation reports.
- **Done when:** section 5.8 criteria 1 to 3 and 5 are met. **Risk:** late design flaws.

### Phase 10: Deployment and demonstration

- **Goal and features:** production-like Compose profile, backup, README, demo script.
- **Deliverables:** reproducible demonstration.
- **Done when:** section 5.8 criterion 4 is met. **Risk:** works only on the developer’s machine.

Because the production profile refuses uncalibrated policies, a demonstration without validated thresholds runs under a separate `demo` profile that shows the warning.

### Future enhancements

| ID | Enhancement |
| --- | --- |
| FE-01 | Iris matching |
| FE-02 | Capture device adapters |
| FE-03 | External API clients |
| FE-04 | Presentation attack detection |
| FE-05 | Manual review queue |
| FE-06 | 1:N identification |
| FE-07 | Fingerprint quality scoring with NFIQ 2 |
| FE-08 | Calibrated score-level fusion |
| FE-09 | Object storage |
| FE-10 | Multi-factor sign-in |

## 14. Developer implementation guide

### 14.1 Repository and packages

| Path | Contents |
| --- | --- |
| backend/ | Spring Boot application |
| face-matcher/ | FastAPI service and tests |
| frontend/ | React and TypeScript |
| deploy/ | Compose files and proxy configuration |
| docs/ | Specification, decision records, evaluation reports |
| scripts/ | Setup and dataset preparation; no datasets committed |

Java packages follow features: `com.biofusion.<module>` with the modules of section 7.4, each split into `api`, `application`, `domain` and `infrastructure`. Classes use PascalCase with role suffixes (`PersonController`, `PersonService`, `PersonResponse`). Database names use snake\_case, and JSON uses camelCase.

### 14.2 Dependencies

Use Java 21 and Spring Boot 4.2.x with its starters for web MVC, security, data JPA, validation, actuator and Flyway, plus the Flyway PostgreSQL module. Let Spring Boot manage versions where it can. Add [springdoc-openapi 3.x for Spring Boot 4](https://github.com/springdoc/springdoc-openapi), choosing the minor version from its compatibility notes. Add SourceAFIS, Testcontainers 2.x and ArchUnit. Spring Boot 4 uses Jackson 3, so avoid examples written for Jackson 2. This combination has not been built or tested; prove it in phase 2.

### 14.3 Configuration and environment

Defaults live in `application.yml`; profiles are `dev`, `test`, `demo` and `prod`. Secrets are files mounted into containers. `.env.example` lists names only, and `.env` is ignored by Git.

| Variable | Purpose |
| --- | --- |
| SPRING\_PROFILES\_ACTIVE | Profile |
| BIOFUSION\_DB\_URL, BIOFUSION\_DB\_USER | Database connection |
| BIOFUSION\_DB\_PASSWORD\_FILE | Runtime account password |
| BIOFUSION\_DATA\_KEY\_FILE, BIOFUSION\_DATA\_KEY\_ID | Encryption key and its label |
| BIOFUSION\_SAMPLE\_DIR | Encrypted sample location |
| BIOFUSION\_FACE\_URL, BIOFUSION\_FACE\_SECRET\_FILE | Face service and its secret |
| BIOFUSION\_SIMULATED\_MATCHER | Off by default; refused in prod |

### 14.4 Local setup and Compose

| Service | Contents | Exposed |
| --- | --- | --- |
| proxy | TLS and built frontend | 443 |
| app | Spring Boot | Internal |
| face-matcher | FastAPI with checksummed models | Internal, no outbound access |
| db | PostgreSQL with health check | Internal; localhost only in dev |

The intended setup is: install Docker, JDK 21 and Node.js; run the secret-generation script; start the database; start the app and face service; create the first administrator; start the frontend. The README gives exact commands once they exist and have been tested.

### 14.5 Coding conventions

- **Migrations:** add a new versioned file, test on an empty database, never edit a merged one.
- **Errors:** modules raise typed exceptions, and one handler maps them to problem details. No stack traces reach clients.
- **Logging:** structured logs with a trace ID. Never log bodies, images, templates, secrets or names.
- **API versioning:** breaking changes go to `/api/v2`; added optional fields do not.
- **DTOs:** separate request and response types with Bean Validation. Database entities are never returned.
- **Tests:** mirror source packages; name integration tests `*IT`.
- **CI:** format check, build, unit tests, integration tests, frontend and Python tests, scans, image build.

The README covers purpose and limits, the no-real-data rule, architecture, prerequisites, setup, tests, demo steps, dataset sources and third-party licences.

## 15. Risks and Architecture Decision Records

### 15.1 Risk register

Probability and impact are rated L (low), M (medium) or H (high).

| ID | Risk | P | I | Mitigation | Owner |
| --- | --- | --- | --- | --- | --- |
| R-01 | No capture hardware, so behaviour with devices is unknown | H | M | Upload interface and adapter boundary; state the limit | Developer |
| R-02 | Dataset terms or C-03 block evaluation | H | H | Settle OQ-06 in phase 1; keep a record of terms | Developer |
| R-03 | Matcher or model licence blocks commercial use | M | H | Licence register; avoid research-only models; resolve SFace data question | Developer |
| R-04 | Model or library incompatibility | M | M | Pin versions and checksums; compare with reference outputs | Developer |
| R-05 | Poor image quality causes many failures | M | M | Quality checks, clear advice, fallback | Developer; operators if deployed |
| R-06 | Thresholds and fusion poorly calibrated | H | H | Uncalibrated flag; separate test data; no accuracy claims | Developer |
| R-07 | Personal or biometric data leaks | L | H | Synthetic data, encryption, log scanning | Developer |
| R-08 | Scope grows | H | H | MVP list; new ideas go to the FE table | Developer |
| R-09 | Limited time | H | H | Deliver in working slices; defer FR-021 and dashboard extras first | Developer |
| R-10 | Performance fails at larger scale | L | M | Stated load assumptions; measure; separate matcher scaling | Developer |
| R-11 | Third-party library or service is abandoned or unavailable | M | M | Matcher interface; local models; dependency scanning | Developer |

### 15.2 Architecture Decision Records

An Architecture Decision Record (ADR) captures one choice and its consequences. All are **Proposed** until you accept them.

| ADR | Decision | Why | Alternatives rejected | Consequences and when to revisit |
| --- | --- | --- | --- | --- |
| 001 | Modular monolith | Small team, simple transactions | Microservices: operational cost | Revisit if parts need separate scaling or teams |
| 003 | SourceAFIS in process | Native Java library | Separate service: extra deployment | Shared memory and CPU; move out if it affects stability |
| 004 | YuNet and SFace | Openly licensed candidates | InsightFace pretrained models: research-only | Verify official licences and training data before reliance |
| 005 | Templates in PostgreSQL, images in encrypted files | Small records stay transactional; large files stay out | All in database; object storage now | Needs orphan cleanup; revisit for multiple hosts |
| 006 | Server-side sessions | Immediate revocation, one client | Self-contained tokens | Add client authentication for FE-03 |
| 007 | Decision-level fusion, both must match | No unvalidated weights | Weighted score sum | More inconclusive or rejected genuine users; revisit with data |
| 008 | Spring Boot 4.2.x | 3.5 has no free support | Stay on 3.5 | Fewer examples online; fall back to 4.1.x if a library blocks |
| 009 | Synthetic data first | Satisfies C-03 | Public real-person datasets | No real-world accuracy evidence |

### ADR-002: Separate face-matching service

- **Context:** the backend is Java, while the proposed face models are commonly used through Python and OpenCV tooling. Image decoding and native inference can crash a process or exhaust memory.
- **Decision:** run face detection and embedding in a stateless FastAPI service on the internal network. Spring Boot keeps permissions, data, policy and audit.
- **Alternative 1:** run the ONNX models inside Java. This removes a service, but alignment and preprocessing would need reimplementing and verifying.
- **Alternative 2:** move all business logic to Python. This discards the project’s Java goal and the developer’s strength.
- **Consequences:** an extra container, a network timeout to handle and a contract to version. Faults are contained, and the engine can be replaced without touching business logic.
- **Revisit when:** a supported Java implementation passes the same contract and evaluation tests.

## 16. Requirements traceability matrix

Each row links a business objective to a requirement, use case, component, interface or data element, and test. Components are the modules in section 7.4; UI is the React app and FACE the face service.

| Objective | Requirement | Use case | Component | API or data | Test |
| --- | --- | --- | --- | --- | --- |
| BO-05 | FR-001 | All | IAM | /auth | T-01 session expiry and logout |
| BO-05 | FR-002 | All | IAM | /users | T-02 disabled user |
| BO-01 | FR-003 | UC-01 | PERSON | POST /persons | T-03 duplicate race |
| BO-01 | FR-004 | UC-01 | PERSON | GET /persons | T-04 pagination |
| BO-01 | FR-005 | UC-01 | PERSON | PATCH /persons/{id} | T-05 reason required |
| BO-05 | FR-006 | UC-02 | ENROL | legal-bases | T-06 upload blocked |
| BO-01 | FR-007 | UC-02 | ENROL | enrollments | T-07 one active |
| BO-02 | FR-008 | UC-03 | ENROL, FACE | samples | T-08 zero and many faces |
| BO-02 | FR-009 | UC-04 | ENROL, MATCH | samples | T-09 missing resolution |
| BO-02 | FR-010 | UC-03, 04, 08 | MATCH, FACE | samples | T-10 quality fixtures |
| BO-02 | FR-011 | UC-05 | VERIFY, FACE | /verifications/face | T-11 genuine, impostor, poor |
| BO-02 | FR-012 | UC-06 | VERIFY, MATCH | /verifications/fingerprint | T-12 finger and person cases |
| BO-02 | FR-013 | UC-07 | VERIFY, POLICY | /verifications/multimodal | T-13 decision table |
| BO-02 | FR-014 | UC-09 | VERIFY, MATCH | modality\_result | T-14 failure injection |
| BO-04 | FR-015 | UC-10 | VERIFY, UI | GET /verifications | T-15 role filtering |
| BO-04 | FR-016 | All | AUDIT | audit\_event | T-16 event per action |
| BO-04 | FR-017 | UC-12 | AUDIT | /audit-events | T-17 no modification |
| BO-01 | FR-018 | UC-11 | ENROL | revocation | T-18 refused after revoke |
| BO-05 | FR-019 | UC-11 | ENROL, STORE | deletion-requests | T-19 files and rows removed |
| BO-03 | FR-020 | UC-09 | MATCH | /matchers/health | T-20 stopped matcher |
| BO-03 | FR-021 | UC-07 | POLICY | /policies | T-21 version immutability |
| BO-06 | NFR-001 | UC-05 to 07 | VERIFY, FACE | /verifications | P-01 verification load |
| BO-06 | NFR-002 | UC-01, 10 | All | Indexes | P-02 general load |
| BO-02 | NFR-003 | UC-09 | MATCH | Matcher calls | T-22 timeout isolation |
| BO-04 | NFR-004 | UC-05 to 07 | VERIFY, ENROL | idempotency\_record | T-23 repeated key |
| BO-06 | NFR-005 | All | Deployment | Compose | O-01 host restart |
| BO-05 | NFR-006 | UC-11 | STORE, deployment | Backups | O-02 restore drill |
| BO-03 | NFR-007 | UC-09 | MATCH | Configuration | O-03 relocate matcher |
| BO-03 | NFR-008 | UC-05 to 07 | MATCH | Interface | T-24 architecture rule |
| BO-06 | NFR-009 | All | All | CI | T-25 coverage gate |
| BO-06 | NFR-010 | UC-03 to 06 | UI | Guide | U-01 observed session |
| BO-05 | NFR-011 | All | Proxy | TLS | S-01 TLS scan |
| BO-05 | NFR-012 | UC-03, 04 | STORE, ENROL | bio tables, files | S-02 inspect and tamper |
| BO-05 | NFR-013 | All | IAM | app\_user | S-03 lockout |
| BO-05 | NFR-014 | All | IAM | All endpoints | S-04 role matrix |
| BO-05 | NFR-015 | All | All | Logs, responses | S-05 marker scan |
| BO-05 | NFR-016 | UC-03 to 07 | ENROL, VERIFY | Uploads | S-06 malformed files |
| BO-05 | NFR-017 | UC-05 to 07 | VERIFY | /verifications | S-07 rate limit |
| BO-04 | NFR-018 | UC-12 | AUDIT | Hash chain | S-08 alteration |
| BO-05 | NFR-019 | All | CI | Dependencies | S-09 scan gate |
| BO-05 | NFR-020 | All | IAM, proxy | /auth/login | S-10 address limit |
| BO-05 | NFR-021 | UC-12 | IAM | /users, audit | O-04 review record |

## 17. Open questions for stakeholders

| ID | Question | Working assumption | Needed by |
| --- | --- | --- | --- |
| OQ-01 | Portfolio only, or possible commercial use? | Portfolio | Phase 1 |
| OQ-02 | Which datasets can you lawfully obtain? | Terms checked first | Phase 1 |
| OQ-03 | May you test with your own face? | No | Phase 5 |
| OQ-04 | Which country’s law would govern deployment? | Undecided | Before deployment |
| OQ-05 | How many hours a week are available? | 10 | Phase 1 |
| OQ-06 | Synthetic data only, or also real-person research sets? | Synthetic only | Phase 1 |
| OQ-07 | Is SFace’s unstated training data acceptable? | For portfolio use only | Phase 5 |
| OQ-08 | Which legal bases and retention periods apply? | Section 5.6 values | Before deployment |
| OQ-09 | Is strict two-match fusion right for the intended use? | Yes | Phase 7 |
| OQ-10 | Is multi-factor sign-in needed in the first release? | No | Phase 4 |
| OQ-11 | Who runs the manual fallback procedure? | The client organization | Before deployment |
