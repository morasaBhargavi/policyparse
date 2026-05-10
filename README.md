# PolicyParse — Insurance Document Intelligence Platform

Spring Boot 3 service that ingests insurance policy PDFs, extracts structured fields with an LLM, indexes the text in Elasticsearch, and produces side-by-side comparison reports. Built for the Indian BFSI use case (health, term life, motor, travel, home).

## Stack

- Java 17, Spring Boot 3.2
- Apache PDFBox 3 (PDF text extraction + comparison-report rendering)
- LangChain4j 0.34 with OpenAI or Anthropic backends (structured JSON output)
- PostgreSQL or H2 (dev) via Spring Data JPA
- Elasticsearch 8.x via REST (optional — degrades gracefully if absent)
- Spring Security with JWT (HS256)

## Run

```bash
mvn spring-boot:run
```

Defaults boot against in-memory H2 with no external services. Set `OPENAI_API_KEY` (or `ANTHROPIC_API_KEY` with `LLM_PROVIDER=anthropic`) to enable LLM extraction; without one, a stub LLM is used so the rest of the pipeline still works.

### Environment variables

| Var | Purpose | Default |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_DRIVER`, `HIBERNATE_DIALECT` | Switch to Postgres | H2 in-memory |
| `OPENAI_API_KEY` / `OPENAI_MODEL` | OpenAI provider | `gpt-4o-mini` |
| `ANTHROPIC_API_KEY` / `ANTHROPIC_MODEL` | Anthropic provider | `claude-haiku-4-5-20251001` |
| `LLM_PROVIDER` | `openai` or `anthropic` | `openai` |
| `ELASTICSEARCH_ENABLED` | Enable indexing/search | `false` |
| `ELASTICSEARCH_URI` | ES endpoint | `http://localhost:9200` |
| `JWT_SECRET` | HS256 signing secret (≥32 bytes) | dev-only default |
| `STORAGE_DIR` | Where uploaded PDFs are stored | `./storage` |

## API

All endpoints except `/api/auth/*` require `Authorization: Bearer <token>`.

### Auth

```
POST /api/auth/register   {"email","password"}  -> {"token"}
POST /api/auth/login      {"email","password"}  -> {"token"}
```

### Policies

```
POST   /api/policies                  multipart "file"            -> 202 {id, status:PENDING}
POST   /api/policies/bulk             multipart "files" (N)       -> 202 {accepted, rejected, queued}
GET    /api/policies                                              -> [PolicySummary]
GET    /api/policies/{id}                                         -> PolicyDetail (incl. risk score + grade)
POST   /api/policies/{id}/reextract                               -> 202 {status:queued}
GET    /api/policies/{id}/summary?language=Hindi                  -> {language, summary}    # cached per language
POST   /api/policies/{id}/ask         {"question":"..."}          -> {answer, citations[], excerpts[]}  # RAG-lite Q&A
GET    /api/policies/leaderboard?sort=value|premium|coverage|risk -> [LeaderboardRow]
POST   /api/policies/compare          {"policyIds":[1,2,3]}       -> ComparisonReport
POST   /api/policies/compare/pdf      {"policyIds":[1,2,3]}       -> application/pdf
POST   /api/policies/compare/csv      {"policyIds":[1,2,3]}       -> text/csv
GET    /api/policies/search?q=maternity                           -> {ready, hits:[{policyId, score, snippet}]}
```

### Q&A retrieval

`POST /api/policies/{id}/ask` runs lightweight retrieval over the policy text: chunks
the document into ~700-char overlapping windows, ranks each chunk by keyword overlap
with the question (cosine on stop-word-filtered terms), and sends the top 4 to the
LLM with a strict "answer only from provided excerpts, cite chunk numbers" prompt.
The response includes citation indices and the matching excerpts so the agent can
verify the answer.

### Risk score

Every policy gets a 0-100 risk score and an A-E grade computed from claim settlement
ratio (40 pts), waiting period (20 pts), exclusion count (15 pts), flagged anomalies
(15 pts), and premium-per-lakh (10 pts). Lower is better. The score is computed on
read — no migration needed if heuristics change.

### Leaderboard

Ranks all policies owned by the user. `sort=value` (default) ranks by ₹/lakh
(cheapest coverage first); other modes: `premium`, `coverage`, `risk`.

## Pipeline

```
upload -> store on disk -> PDFBox extract text
       -> SectionSplitter (regex over Coverage / Exclusions / Premium / etc.)
       -> LLM with strict JSON schema -> validate -> persist to JPA
       -> AnomalyDetector (heuristic: unusual exclusions, low claim ratio,
                           outlier waiting period)
       -> SearchService.index() into Elasticsearch (best-effort)
```

Comparison computes per-policy unique exclusions, ₹/lakh value, and picks "best value", "lowest premium", "highest coverage" verdicts. The PDF export uses PDFBox to render the report.

## Notes

- Extraction runs asynchronously on the `extractionExecutor` pool. Poll `GET /api/policies/{id}` until `extractionStatus == COMPLETED`.
- The Elasticsearch client is plain `java.net.http` and starts up tolerantly: if ES is unreachable, indexing and search become no-ops; the rest of the app still works.
- The stub LLM client is selected automatically when no API key is set, so you can demo the upload→storage→comparison flow without spending tokens.
- For Postgres production: set `DB_URL=jdbc:postgresql://...`, `DB_DRIVER=org.postgresql.Driver`, `HIBERNATE_DIALECT=org.hibernate.dialect.PostgreSQLDialect`.
