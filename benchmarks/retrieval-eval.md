# Retrieval evaluation

How well does the assistant find the right piece of tax law for a question, before any language model
writes an answer? Measured on 27 December 2026 with the 64 questions in
[eval/golden.yaml](../eval/golden.yaml): 41 that the sources answer, 11 that they don't cover and 12 that
are out of scope.

**The questions have not been checked by a person yet** (0 of 64 are marked as verified), so there are no
results for verified questions only, and all numbers here are provisional.

## Result

- **Search finds a right chunk in the top 8 for 88% of the questions, but only 46% of the time is it in the
  prompt.** The prompt has room for about 750 tokens of sources, which was 2 chunks for most questions. This
  is the main thing to improve.
- **Hybrid search is not a clear win over vector search.** It is ahead on Recall@4 (30 against 28 of 41) and
  behind on what reaches the prompt (19 against 20). Both gaps are one or two questions.
- **The relevance gate is weak.** The threshold picked by the rule, 0.41, refuses 2 of the 11 questions that
  the sources don't cover. The other 9 would reach the language model.

## Search methods compared

All 41 answerable questions:

| Search | Recall@4 | Recall@8 | MRR | Recall in the prompt |
|---|---|---|---|---|
| Vector only | 68.3% | 87.8% | 0.50 | 48.8% |
| Keyword only (any word) | 39.0% | 58.5% | 0.21 | 9.8% |
| Keyword only (all words) | 4.9% | 4.9% | 0.01 | 0.0% |
| **Hybrid (any word), used by the app** | 73.2% | 87.8% | 0.53 | 46.3% |
| Hybrid (all words) | 68.3% | 87.8% | 0.51 | 48.8% |

- **Recall@4, Recall@8:** share of questions with a right chunk in the top 4 or top 8.
- **MRR:** the average of 1 / rank of the first right chunk, counting 0 if it isn't in the top 8.
- **Recall in the prompt:** share with a right chunk among those that fit the budget (750 estimated tokens,
  at most 4 chunks, always the top one).
- **A right chunk** comes from a place that the question's entry lists and contains at least one of its key
  facts.

**Any word or all words.** Postgres' `websearch_to_tsquery` normally requires every word of the question to be
in the same chunk. Matching words that way found something for only 1 of the 41 questions, so
keyword search matches any word instead. We noticed this on these same questions, before measuring any recall.

**Why keyword search is weak here.** The same few general chunks keep coming up: three of them are each in the
hybrid top 3 for 10 of the 64 questions. A likely reason is that Postgres' ranking doesn't treat rare words as
more important than common ones, so "tax", "income" and "regime" count as much as "cess". This was not tested.

## The relevance gate

The gate decides whether to call the language model at all. It passes a question if its best chunk is similar
enough, or if one chunk is in the top 5 of both searches. The threshold was picked by this rule, in this order,
fixed before the first run:

1. Wrong refusals (answerable questions refused) are at most 5%: 2 of 41.
2. Among those, the most correct refusals (questions the sources don't cover).
3. Then the fewest wrong refusals.
4. Then the lowest threshold.

| Threshold | Correct refusals (of 11) | Wrong refusals (of 41) | Similarity only: correct | Similarity only: wrong |
|---|---|---|---|---|
| 0.00 | 0 | 0 | 0 | 0 |
| 0.40 | 1 | 0 | 1 | 0 |
| **0.41 (picked)** | **2** | **0** | 2 | 0 |
| 0.44 | 2 | 1 | 2 | 1 |
| 0.46 | 2 | 2 | 2 | 2 |
| 0.49 | 2 | 3 | 2 | 3 |
| 0.50 | 4 | 4 | 4 | 4 |
| 0.51 | 5 | 4 | 5 | 4 |
| 0.52 | 6 | 4 | 6 | 4 |
| 0.53 | 6 | 4 | 6 | 6 |
| 0.54 | 8 | 4 | 8 | 6 |
| 0.56 | 8 | 4 | 8 | 8 |
| 0.57 | 8 | 4 | 8 | 9 |
| 0.58 | 8 | 5 | 8 | 14 |
| 0.59 | 8 | 6 | 8 | 17 |
| 0.60 | 9 | 6 | 9 | 18 |
| 0.61 | 9 | 8 | 9 | 20 |
| 0.62 | 10 | 9 | 10 | 22 |
| 0.63 | 10 | 10 | 10 | 24 |
| 0.64 | 10 | 12 | 10 | 29 |
| 0.65 | 10 | 13 | 11 | 31 |
| 0.66 | 10 | 14 | 11 | 32 |
| 0.67 | 10 | 14 | 11 | 33 |
| 0.68 | 10 | 14 | 11 | 35 |
| 0.70 | 10 | 15 | 11 | 37 |
| 0.71 | 10 | 16 | 11 | 38 |
| 0.73 | 10 | 16 | 11 | 39 |
| 0.75 | 10 | 16 | 11 | 40 |
| 0.80 | 10 | 16 | 11 | 41 |

Rows where nothing changes are left out. "Similarity only" ignores the top-5 signal; the rule would pick the
same threshold.

- **The two groups overlap.** Some uncovered questions sit close to a covered topic: the electric scooter loan
  scores 0.65, next to the sections on home and education loans. Some answerable ones score as low as 0.44.
- **The next step up is expensive.** Refusing 8 of 11 needs a threshold of 0.54, which also refuses 4 of 41
  answerable questions, twice what the rule allows.
- **Out-of-scope questions** are left out of the choice, because a router will answer them before any search.
  The gate alone would stop 1 of 12.

## Time per question

| Step | Median ms | Slowest ms |
|---|---|---|
| Embed the question | 270.2 | 372.9 |
| Both searches and fusion | 41.9 | 56.3 |
| Total | 308.0 | 429.2 |

On a laptop CPU (i7-1355U), after one unmeasured warm-up question. Nearly all the time goes into turning the
question into a vector.

## Caveats

- **Small set.** One question is 2.4 percentage points of the recall figures and 9 points of the correct
  refusals. A threshold picked on 41 answerable and 11 uncovered questions may not hold exactly on new ones.
- **Picked and measured on the same questions**, so the gate's numbers are likely to be a little optimistic.
- **One fact is enough.** A chunk with one of several key facts counts as right. `nandini-02` needs two chunks
  for a full answer, but one is enough here.
- **A repeat run gave the same ranks and similarities**; only the times differed.
- **Uncommitted code.** The run was made before the code was committed, so its saved commit is marked `-dirty`.

## Setup

| | |
|---|---|
| Run | `6ead5147-64ae-4837-a3bb-445ca59f5182` in the `eval_runs` table |
| Commit | `1324b21`, plus the uncommitted retrieval code |
| Corpus | 148 chunks, of which 140 are searched (Income-tax Act, 2025, tax year 2026-27) |
| Embedding model | `qwen3-embedding:0.6b`, 1024 dimensions |
| Search | Top 20 by cosine similarity and top 20 by `ts_rank_cd`; chunks of a section the question names go first in the keyword list |
| Fusion | Reciprocal Rank Fusion, k = 60, best 8 kept |

## Run it again

Postgres and Ollama must be running and the sources ingested. Start both services, in one terminal each, from
the repository root:

```powershell
.\mvnw.cmd -pl money-service -am spring-boot:run
.\mvnw.cmd -pl assistant-service -am spring-boot:run
```

Then, with `$token` holding a token from money-service's `POST /dev/token`:

```powershell
Invoke-RestMethod -Method Post http://localhost:8083/dev/eval/retrieval -Headers @{ Authorization = "Bearer $token" }
```

It takes about 25 seconds, prints the full report with every question, and saves the run in `eval_runs`.
