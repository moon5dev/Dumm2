# mini-mes

A small MES (Manufacturing Execution System) built end to end as a learning project.

The goal is not a complete MES. It is to walk the whole production flow — master data → process standards → work orders → execution → control point records → traceability — and to record *why* each design decision was made.

Design docs are written in Korean: [`CONCEPT.md`](CONCEPT.md) for scope and roadmap, [`docs/adr/`](docs/adr) for decisions, [`docs/learning/`](docs/learning) for domain notes.

## Scenario

DM series 12V BLDC cooling fan motors for automotive use.

- **DM-100** (standard) and **DM-200** (high airflow) share one routing and differ only in specification values
- Process flow: winding → shaft press-fit → housing assembly → PCB screw fastening → EOL test → labeling

## Domain model

Master data (4 tables)

| Table | Meaning |
|---|---|
| `item` | finished / semi-finished / raw materials |
| `work_center` | line, cell or equipment group |
| `operation` | standard operation reused across routings |
| `operation_characteristic` | what is measured in that operation (no spec values) |

Standard documents, revisioned and approved (4 tables)

| Table | Meaning |
|---|---|
| `routing` | sequence of operations — **independent of item**, shared by many items |
| `routing_operation` | one step in a routing (junction with seq, work center, standard time) |
| `control_plan` | **item × routing revision** — the approved standard for that item |
| `control_plan_item` | one control point: spec limits, sampling, reaction plan |

```
item ──┐
       ├─ control_plan ─── control_plan_item ──→ operation_characteristic
routing ┘                                  └──→ routing_operation
```

Two points worth knowing:

- A routing holds the flow only. Item-specific numbers live in the control plan, so DM-100 and DM-200 reuse one routing with different torque limits.
- A *run sheet* is not a table. It is the control plan expanded in operation order for shop-floor printing.

See [ADR-0001](docs/adr/0001-shared-routing-and-control-plan.md) for the reasoning, and [`docs/erd/mini-mes.svg`](../docs/erd/mini-mes.svg) for the diagram.

## Tech stack

- Spring Boot 3.5.6, Java 17, Gradle
- Spring Data JPA, H2 (file mode)
- React + TypeScript planned for the UI ([ADR-0002](docs/adr/0002-react-frontend.md)) — not built yet

## Run

```bash
./gradlew bootRun     # port 8083
./gradlew test
```

Schema and seed data are recreated on every start (`ddl-auto: create` + `data.sql`).

```bash
curl localhost:8083/api/items/FG-DM100/control-plans
curl localhost:8083/api/control-plans/3/run-sheet
```

H2 console: http://localhost:8083/h2-console (JDBC URL `jdbc:h2:file:./data/mini-mes`, user `sa`)

## Status — v0.1

Done

- Master data, routing and control plan entities with revisions
- Control plan list API and run sheet view API
- Seed data for DM-100 / DM-200, including a draft revision that raises the torque spec
- Domain rules: spec judgment, routing approval, control plan approval

Next

- BOM: modeling, explosion, where-used, requirement calculation
- Revision copy, obsoleting the previous approved revision
- CRUD and UI

Later versions: work orders with revision-pinned standards (v0.2), interlocks (v0.3), 4M change points and first-article inspection (v0.4), lot traceability and external integrations (v0.5).
