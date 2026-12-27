# Local model benchmark

How fast do the assistant's candidate models run on an ordinary laptop with no dedicated GPU?
Measured on 27 December 2026. **This measures speed only.** Answer quality is measured separately,
with a hand-checked question set.

## Decision

- **Chat model: `qwen3.5:4b`** by default. `qwen3.5:2b` stays as a configured alternative, to be
  compared on answer quality later.
- **Prompt budget: about 750 estimated source tokens**, at most 4 chunks. That makes a whole prompt of
  about 1,000 tokens. It is a token budget and not a chunk count because real chunks (median 316
  tokens) are larger than the ones used here (about 250).

The pass mark was set before measuring: median time to first token of at most 20 s, and median total
time of at most 45 s.

## Results

Median / slowest of 3 warm runs:

| Model | Chunks | Whole prompt tokens | First token s | Write tok/s | Total s | Pass mark |
|---|---|---|---|---|---|---|
| `qwen3.5:4b` | 4 | 1,233 | 21.6 / 22.1 | 10.0 / 9.7 | 45.1 / 53.4 | Fail |
| `qwen3.5:4b` | 3 | 985 | 19.5 / 23.2 | 9.4 / 9.3 | 44.0 / 47.7 | **Pass** |
| `qwen3.5:4b` | 2 | 724 | 12.5 / 12.9 | 10.2 / 10.1 | 33.2 / 33.9 | Pass |
| `qwen3.5:2b` | 4 | 1,234 | 25.1 / 25.9 | 15.1 / 14.7 | 39.0 / 39.5 | Fail |
| `qwen3.5:2b` | 3 | 985 | 17.1 / 17.3 | 16.4 / 16.3 | 25.8 / 30.8 | Pass |
| `qwen3.5:2b` | 2 | 724 | 12.8 / 13.2 | 16.1 / 16.0 | 22.7 / 23.7 | Pass |

Embeddings with `qwen3-embedding:0.6b`, in batches of 16 texts of about 327 tokens: **0.43 chunks/s**
(slowest 0.40), or about 37 s per batch.

Every run, including cold starts: [benchmark-results.md](benchmark-results.md).

## What we learned

- **The smaller model doesn't start answering much sooner.** Both read the prompt at a similar speed
  (about 54 to 63 tokens/s on cold calls), and reading the prompt is nearly all of the wait for the
  first word. `2b` was quicker with 3 chunks and slower with 4.
- **The smaller model writes about 60% faster**, so its total time is shorter.
- **Prompt length matters most.** For `4b`, going from 4 chunks to 2 cut the first-token wait from
  21.6 s to 12.5 s.

## Caveats

- **Placeholder text.** The tax sources in the prompts are invented, with made-up section numbers and
  amounts. Only their length matters here.
- **Chunks were smaller than planned:** about 250 tokens each, not 300. The embedding texts were also
  shorter than planned: about 327 tokens, not 400.
- **The margin is thin.** `4b` with 3 chunks passed by 0.5 s and 1.0 s, and one of its three runs missed
  both limits.
- **No visible gain from prompt reuse.** A unique line follows the system prompt, so Ollama could reuse
  the system prompt but not the sources, as in the real app. Warm runs still read the prompt at about
  the same speed as cold ones.
- **Answer length varied** from 99 to 213 words, although the prompt asks for under 150. That affects
  the total times.
- **Different quantizations.** Ollama's default downloads are Q4_K_M for `4b` and Q8_0 for `2b`, so this
  compares those downloads, not model size alone.
- One laptop, one session, three warm runs per case.

## Setup

| | |
|---|---|
| Laptop | HP Laptop 15-fd0xxx |
| CPU | 13th Gen Intel Core i7-1355U (10 cores, 12 threads) |
| Memory | 16 GB DDR4-3200 (2 x 8 GB) |
| Graphics | Integrated Intel Iris Xe |
| OS | Windows 11 Home, plugged in, power mode "Best performance", other apps closed |
| Ollama | 0.40.26 |
| Model settings | Thinking off, temperature 0.1, context window 4,096 tokens (the app's own settings) |

Time to first token and total time come from a stopwatch in the test. Token counts, reading speed,
writing speed and load time are Ollama's own figures.

## Run it again

With Ollama running, in PowerShell from the repository root:

```powershell
ollama pull qwen3.5:4b
ollama pull qwen3.5:2b
ollama pull qwen3-embedding:0.6b
.\mvnw.cmd -pl mintwise-llm test "-Dgroups=benchmark" "-Dtest=OllamaBenchmark" "-Dtest.excludedTags=none"
```

It took about 17 minutes here. Close other apps first and don't use the laptop while it runs. The
results go to `mintwise-llm/target/benchmark-results.md`, which `mvnw clean` deletes, so copy them
here to keep them. The normal build skips this test.
