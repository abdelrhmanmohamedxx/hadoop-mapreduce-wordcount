# Hadoop MapReduce WordCount

![CI](https://github.com/abdelrhmanmohamedxx/hadoop-mapreduce-wordcount/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-8%20%7C%2011-orange)
![Hadoop](https://img.shields.io/badge/Hadoop-3.2.1-yellow)
![License](https://img.shields.io/badge/license-MIT-green)

A classic **word count** job written with the Apache Hadoop MapReduce Java API, packaged as a Maven project, tested with JUnit, and run end to end on a Dockerized Hadoop cluster (HDFS + YARN). It was built for a Big Data course to practise the full workflow: put data into HDFS, submit a job to YARN, and read the result back from HDFS.

## Table of Contents

- [Concepts](#concepts)
- [How the Job Works](#how-the-job-works)
- [Project Structure](#project-structure)
- [Build](#build)
- [Run on a Dockerized Hadoop Cluster](#run-on-a-dockerized-hadoop-cluster)
- [Sample Input and Output](#sample-input-and-output)
- [Testing](#testing)
- [Original Execution & Results](#original-execution--results)
- [Changes From the Original Coursework Version](#changes-from-the-original-coursework-version)
- [Limitations](#limitations)
- [Future Improvements](#future-improvements)
- [Acknowledgements and License](#acknowledgements-and-license)

## Concepts

| Component | Role in this project |
|---|---|
| **Hadoop** | Open-source framework for storing and processing large data sets across a cluster of machines. |
| **HDFS** | The distributed file system. The input file is uploaded to `/input` and the job writes its result to `/output`. The **NameNode** keeps the file system metadata; **DataNodes** store the blocks. |
| **YARN** | The resource manager. The **ResourceManager** schedules the job; **NodeManagers** run its map and reduce tasks in containers. |
| **MapReduce** | The programming model: a *map* phase turns input records into key/value pairs, the framework groups them by key, and a *reduce* phase aggregates each group. |
| **Mapper** | `WordMapper` splits each line on whitespace and emits `(word, 1)` for every word. |
| **Combiner** | `WordReducer` is also registered as the combiner. It pre-sums counts on the map side, so less data crosses the network. This is valid because addition is associative and commutative. |
| **Shuffle & Sort** | The framework partitions map output by key, sorts it, and delivers all values for a word to the same reducer. Keys are `Text`, so they are sorted by byte order (upper-case letters before lower-case). |
| **Reducer** | `WordReducer` sums the counts for each word and writes `word<TAB>count`. |

## How the Job Works

```mermaid
flowchart LR
    A["data2.txt<br/>(local disk)"] -->|hdfs dfs -put| B["HDFS<br/>/input/data2.txt"]
    B --> C["InputSplit(s)"]
    C --> M["Mapper<br/>(word, 1)"]
    M --> K["Combiner<br/>local sums"]
    K --> S["Shuffle & Sort<br/>group by word"]
    S --> R["Reducer<br/>total per word"]
    R --> O["HDFS<br/>/output/part-r-00000"]
    O -->|hdfs dfs -cat| P["results/part-r-00000"]
```

Example for the line `the city the`:

```text
Mapper:          (the,1) (city,1) (the,1)
Combiner:        (city,1) (the,2)
Shuffle & Sort:  city -> [1]   the -> [2]
Reducer:         city 1        the 2
```

### Cluster architecture (Docker)

```mermaid
flowchart TB
    subgraph host["One Docker host (single machine)"]
        subgraph hdfs["HDFS"]
            NN["namenode<br/>:9000 / UI :9870"]
            DN["datanode"]
        end
        subgraph yarn["YARN"]
            RM["resourcemanager<br/>UI :8088"]
            NM["nodemanager<br/>(map/reduce containers)"]
        end
        HS["historyserver<br/>UI :8188"]
    end
    Client["hadoop jar (run inside namenode)"] --> RM
    RM --> NM
    NM <--> DN
    NN --- DN
```

### Driver configuration (`WordCount.main`)

| Setting | Value |
|---|---|
| Mapper | `WordCount.WordMapper` |
| Combiner | `WordCount.WordReducer` |
| Reducer | `WordCount.WordReducer` |
| Output key / value | `Text` / `IntWritable` |
| Input / output | `args[0]` / `args[1]` (exits with code 2 if there are not exactly 2 arguments) |

## Project Structure

```text
hadoop-mapreduce-wordcount/
├── src/main/java/WordCount.java       # Mapper, Combiner/Reducer and driver (original logic, unchanged)
├── src/test/java/
│   ├── WordMapperTest.java            # Mapper unit tests
│   ├── WordReducerTest.java           # Reducer/combiner unit tests
│   ├── WordCountJobTest.java          # Integration tests: real MapReduce job in local mode
│   └── ContextRecorder.java           # Test helper capturing context.write(...)
├── data/data2.txt                     # Sample input (540 bytes)
├── sample-output/part-r-00000         # Expected job output for data2.txt
├── docker/docker-compose.yml          # Single-host Hadoop 3.2.1 cluster (HDFS + YARN)
├── docker/hadoop.env                  # Hadoop configuration for the containers
├── scripts/run-wordcount.sh           # Upload to HDFS, run on YARN, fetch the output
├── docs/screenshots/                  # Original execution screenshots
├── .github/workflows/ci.yml           # Maven tests + end-to-end cluster run
├── pom.xml
└── LICENSE
```

## Build

Requirements: **JDK 8 or 11** and **Maven 3.6+**.

```bash
mvn clean verify      # compile, run unit + integration tests, build target/wordcount.jar
mvn -DskipTests package   # build the JAR only
```

The JAR contains only the WordCount classes (a few KB). Hadoop is a `provided` dependency: the cluster supplies it when the job runs with `hadoop jar`.

## Run on a Dockerized Hadoop Cluster

Requirements: Docker with Docker Compose and about 4 GB of free memory.

**1. Start the cluster**

```bash
docker compose -f docker/docker-compose.yml up -d
```

Web UIs (bound to `127.0.0.1` only): NameNode <http://localhost:9870>, ResourceManager <http://localhost:8088>, History <http://localhost:8188>.

**2. Upload, run, retrieve (one command)**

```bash
bash scripts/run-wordcount.sh target/wordcount.jar data/data2.txt
```

**Or step by step:**

```bash
# copy the JAR and input into the namenode container
docker cp target/wordcount.jar namenode:/tmp/wordcount.jar
docker cp data/data2.txt namenode:/tmp/data2.txt

# upload the input into HDFS
docker exec namenode hdfs dfs -mkdir -p /input
docker exec namenode hdfs dfs -put -f /tmp/data2.txt /input/data2.txt
docker exec namenode hdfs dfs -ls /input

# run the job on YARN (the output directory must not exist)
docker exec namenode hdfs dfs -rm -r -f /output
docker exec namenode hadoop jar /tmp/wordcount.jar WordCount /input/data2.txt /output

# retrieve the output
docker exec namenode hdfs dfs -ls /output
docker exec namenode hdfs dfs -cat /output/part-r-00000
docker exec namenode hdfs dfs -get /output/part-r-00000 /tmp/part-r-00000
docker cp namenode:/tmp/part-r-00000 ./part-r-00000
```

**3. Stop the cluster**

```bash
docker compose -f docker/docker-compose.yml down -v   # -v also deletes the HDFS volumes
```

> On Windows PowerShell, the `docker cp` / `docker exec` commands are the same; the helper script needs Git Bash or WSL.

## Sample Input and Output

Input (`data/data2.txt`, one line, 90 words):

```text
In the bustling city streets, the cacophony of sounds filled the air. Cars honked impatiently, ...
```

Output (`sample-output/part-r-00000`, 68 distinct words, 593 bytes), first lines:

```text
Amidst	1
Cars	1
Despite	1
In	1
It	1
Neon	1
a	5
about,	1
air.	1
...
the	12
```

Because tokenization is whitespace-only, punctuation stays attached (`chaos,` and `air.` are separate keys) and counting is case-sensitive (`In` and `in` are different words). This is the original behaviour and is intentionally preserved; see [Future Improvements](#future-improvements).

## Testing

```bash
mvn test
```

| Test class | Type | What it checks |
|---|---|---|
| `WordMapperTest` (9 tests) | Unit | `(word, 1)` per word; repeated words; runs of spaces/tabs; leading/trailing whitespace; empty and whitespace-only lines emit nothing; case sensitivity; punctuation kept; non-ASCII words |
| `WordReducerTest` (5 tests) | Unit | Summing ones; single occurrence; summing combiner partial counts; combiner + reducer equals reducer alone; no values gives 0 |
| `WordCountJobTest` (4 tests) | Integration | Runs the unmodified `WordCount.main` as a real MapReduce job (Hadoop LocalJobRunner) in a separate JVM: `data2.txt` output equals both an independent calculation and `sample-output/part-r-00000`; mixed case/punctuation/blank lines across several lines; empty input gives empty output; wrong argument count exits with code 2 |

The unit tests drive the Mapper and Reducer through Hadoop's own `WrappedMapper` / `WrappedReducer` contexts, so no mocking library is needed.

**Continuous integration** ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs on every push:

1. `mvn clean verify` on JDK 8 and JDK 11 (all tests above).
2. An end-to-end job that starts the Docker cluster from this repository, runs `scripts/run-wordcount.sh` (HDFS upload, YARN job, HDFS download) and diffs the result against `sample-output/part-r-00000`.

**Verified results (first CI run, 30 Nov 2026):**

- JDK 8 and JDK 11 (Temurin): `Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`; `target/wordcount.jar` is 5.3 KB and contains only the three `WordCount` classes.
- Dockerized cluster: the job ran on YARN and completed successfully (1 map task). Counters: 90 map output records, 68 combine output records, 68 reduce output records, `Bytes Written=593`. The output retrieved from HDFS was identical to `sample-output/part-r-00000`.

## Original Execution & Results

Screenshots from the original coursework run on a Docker-based Hadoop 3.2.1 cluster (single Windows machine, VS Code terminal). That run reported `Bytes Written=593`, the same size as [`sample-output/part-r-00000`](sample-output/part-r-00000).

| Step | What it shows |
|---|---|
| 1. Upload & submit | Input and JAR copied into the `namenode` container, `data2.txt` put into HDFS, job submitted to YARN |
| 2. Job completed | Map and reduce reach 100% and the job completes successfully |
| 3. Execution log | Full YARN submission log, from the ResourceManager connection to completion |
| 4. Output in HDFS | `/output` listing (`_SUCCESS`, `part-r-00000`) and the word counts read with `hdfs dfs -cat` |

<details open>
<summary><b>1. Uploading the input to HDFS and submitting the job</b></summary>

`docker cp` copies `data2.txt` and the JAR into the `namenode` container; `hdfs dfs -mkdir`, `-put`, `-ls` and `-cat` create `/input` and verify the 540-byte file; `hadoop jar ... WordCount /input/data2.txt /output` submits the job to the ResourceManager.

![Uploading data2.txt to HDFS and submitting the WordCount job](docs/screenshots/Screenshot_01.png)

</details>

<details>
<summary><b>2. Job progress and successful completion on YARN</b></summary>

YARN accepts the application, the job runs (not in uber mode), progresses from `map 0% reduce 0%` to `map 100% reduce 100%`, and is reported as completed successfully with 54 counters.

![MapReduce job progress and completion on YARN](docs/screenshots/Screenshot_02.png)

</details>

<details>
<summary><b>3. Complete job submission and execution log</b></summary>

The same run viewed from the HDFS check through job submission, the application tracking URL, task progress, and the start of the file system counters.

![Full job submission and execution log](docs/screenshots/Screenshot_04.png)

</details>

<details>
<summary><b>4. Output listed and read from HDFS</b></summary>

The last counters (`Bytes Read=540`, `Bytes Written=593`), then `hdfs dfs -ls /output` showing `_SUCCESS` and `part-r-00000`, and `hdfs dfs -cat /output/part-r-00000` printing the sorted word counts (`a 5`, `and 2`, `chaos, 2`, ...).

![Word count output read from HDFS](docs/screenshots/Screenshot_03.webp)

</details>

## Changes From the Original Coursework Version

- **Kept unchanged:** `WordCount.java` (Mapper, Combiner, Reducer and driver), the sample input, and the whitespace tokenization. The only edit to `WordCount.java` is converting Windows (CRLF) line endings to LF.
- **Removed:** IntelliJ files (`.idea/`, `*.iml`), machine-specific library paths, compiled classes in `out/`, and two copies of a 54.5 MB "fat" JAR that bundled Hadoop's own libraries.
- **Added:** Maven build, unit and integration tests, Docker cluster definition, run script, CI, and this README.
- **Hadoop version:** kept at **3.2.1**, the same as the original project and the cluster images. No upgrade was needed: the dependency is `provided` (only used to compile and test), and the JAR is built for Java 8 so it runs on the Java 8 based 3.2.1 images.

## Limitations

- Tokenization only splits on whitespace: no lower-casing, no punctuation stripping, no stop words.
- Single reducer (Hadoop's default), so the output is one file.
- The Docker cluster runs all daemons on one machine with one DataNode and one NodeManager (replication factor 1). It demonstrates HDFS and YARN but is **not** a multi-node cluster, and no multi-node cluster was tested.
- The driver does not implement `Tool`, so generic options such as `-D mapreduce.job.reduces=2` are not parsed (Hadoop prints a warning about this).
- Hadoop 3.2.1 is an older release; the Docker images are for learning, not production.

## Future Improvements

- Optional normalisation (lower-case, strip punctuation) behind a configuration flag, keeping the current behaviour as the default.
- Implement `Tool` / `ToolRunner` to accept generic Hadoop options.
- Several reducers with a custom partitioner, and a second job to sort words by frequency (top-N).
- Upgrade to Hadoop 3.3.x / 3.4.x and Java 11+ once matching cluster images are used.
- Run on a real multi-node cluster and compare runtimes with and without the combiner.

## Acknowledgements and License

- The program follows the **WordCount** example from the official [Apache Hadoop MapReduce Tutorial](https://hadoop.apache.org/docs/stable/hadoop-mapreduce-client/hadoop-mapreduce-client-core/MapReduceTutorial.html) (Apache License 2.0).
- The Docker cluster uses the [Big Data Europe Hadoop images](https://github.com/big-data-europe/docker-hadoop) (`bde2020/hadoop-*`).
- Apache Hadoop is a trademark of the Apache Software Foundation.

Author: **Abdelrhman Mohamed**. Released under the [MIT License](LICENSE).
