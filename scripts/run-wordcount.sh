#!/usr/bin/env bash
# Runs WordCount on the Docker Hadoop cluster started from docker/docker-compose.yml:
#   1. waits for HDFS (1 live DataNode) and YARN (1 running NodeManager),
#   2. uploads the input file into HDFS (/input),
#   3. runs the MapReduce job with `hadoop jar`,
#   4. copies /output/part-r-00000 from HDFS to results/part-r-00000.
# Usage: scripts/run-wordcount.sh [jar] [input-file]
set -euo pipefail

JAR="${1:-target/wordcount.jar}"
INPUT="${2:-data/data2.txt}"
NAME="$(basename "$INPUT")"

wait_for() {  # wait_for <description> <command...>
  local what="$1"; shift
  for _ in $(seq 1 60); do
    if "$@" >/dev/null 2>&1; then echo "Ready: $what"; return 0; fi
    sleep 5
  done
  echo "Timed out waiting for $what" >&2
  return 1
}

wait_for "HDFS NameNode (out of safe mode)" docker exec namenode hdfs dfsadmin -safemode wait
wait_for "1 live DataNode" bash -c "docker exec namenode hdfs dfsadmin -report 2>/dev/null | grep -q 'Live datanodes (1)'"
wait_for "1 running NodeManager" bash -c "docker exec resourcemanager yarn node -list 2>/dev/null | grep -q RUNNING"

echo "== Copying JAR and input into the namenode container"
docker cp "$JAR" namenode:/tmp/wordcount.jar
docker cp "$INPUT" "namenode:/tmp/$NAME"

echo "== Uploading input to HDFS"
docker exec namenode hdfs dfs -mkdir -p /input
docker exec namenode hdfs dfs -put -f "/tmp/$NAME" "/input/$NAME"
docker exec namenode hdfs dfs -ls /input

echo "== Running the MapReduce job on YARN"
docker exec namenode hdfs dfs -rm -r -f /output
docker exec namenode hadoop jar /tmp/wordcount.jar WordCount "/input/$NAME" /output

echo "== Retrieving the output from HDFS"
docker exec namenode hdfs dfs -ls /output
mkdir -p results
docker exec namenode hdfs dfs -cat /output/part-r-00000 > results/part-r-00000
echo "Saved results/part-r-00000 ($(wc -l < results/part-r-00000) distinct words)"
