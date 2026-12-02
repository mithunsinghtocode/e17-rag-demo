# E17: The RAG assistant opened the wrong manual

Two fictional coffee machines use the same error code. The first manual the search returns recommends a button the caller's machine doesn't have. This Java demo shows why retrieving a genuine passage is not enough: it has to apply to the device being repaired.

The devices, manuals, and procedures are made up. This is not appliance advice.

## Run it

You need JDK 21 or newer. From this directory:

```sh
java src/main/java/sunny/e17/E17Demo.java "What does E17 mean?" --model SUNNY-100 --revision R2
```

```text
baseline: answered | Hold the blue button to clear the prompt. [sunny-200-r1-current#page=9]
grounded: answered | Pause the machine and check whether the removable reservoir is seated correctly. [sunny-100-r2-current#page=7]
```

Try removing the revision and then asking for an error the selected manual doesn't cover:

```sh
java src/main/java/sunny/e17/E17Demo.java E17 --model SUNNY-100
java src/main/java/sunny/e17/E17Demo.java E99 --model SUNNY-100 --revision R2
sh scripts/test.sh
```

The guarded path asks for the revision in the first case and declines to give a procedure in the second. The script runs nine evidence checks and exercises the exact documented CLI. It uses the JDK compiler module directly, so this repository needs no Maven, JUnit, dependency install, credentials, or service.

## Follow the evidence

```mermaid
flowchart LR
  Q["Question with E17"] --> A["Baseline: search every manual"]
  A --> W["Wrong device: SUNNY-200 R1"]
  Q --> B{"Confirmed model and revision?"}
  B -- No --> C["Ask for the product label"]
  B -- Yes --> F["Keep applicable active sections"]
  F --> S["Find E17"]
  S --> V{"One supported procedure?"}
  V -- No --> R["Return a specific abstention reason"]
  V -- Yes --> G["Return the step and page citation"]
```

Read [E17Demo.java](src/main/java/sunny/e17/E17Demo.java) from `baseline` and `grounded` first. Both use the same search. Only one limits what it is allowed to search. The [tests](src/test/java/sunny/e17/EvidenceTest.java) show why the evidence gate also checks document status, conflicting procedures and whether a valid citation actually supports the step.

## Where the demo stops

The ranking is controlled so that the failure is reproducible. The answer copies a curated step from a fixture; there is no LLM or vector database here. The exact-string support check is not a general entailment test. The model and revision are assumed to come from a confirmed product label, not inferred from the question.

A production version could use [Qdrant payload filtering](https://qdrant.tech/documentation/search/filtering/) for candidate selection and [claim-level faithfulness evaluation](https://docs.ragas.io/en/stable/concepts/metrics/available_metrics/faithfulness/) to test generated answers. Measure applicability and answer grounding separately: a faithful quote from the wrong manual is still the wrong answer.
