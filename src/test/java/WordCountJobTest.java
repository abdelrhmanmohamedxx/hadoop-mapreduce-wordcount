import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Integration tests: run the unmodified {@code WordCount.main} driver as a real MapReduce job
 * (Hadoop LocalJobRunner on the local file system) in a separate JVM, because main() calls System.exit.
 */
public class WordCountJobTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static int runDriver(String... args) throws Exception {
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        String[] cmd = new String[args.length + 4];
        cmd[0] = java;
        cmd[1] = "-cp";
        cmd[2] = System.getProperty("java.class.path");
        cmd[3] = "WordCount";
        System.arraycopy(args, 0, cmd, 4, args.length);
        Process p = new ProcessBuilder(cmd).inheritIO().start();
        assertTrue("WordCount job timed out", p.waitFor(180, TimeUnit.SECONDS));
        return p.exitValue();
    }

    /** Independent expectation: whitespace split, then sort keys by byte order (as Hadoop sorts Text). */
    private static String expectedCounts(String text) {
        Map<String, Integer> counts = new TreeMap<>();
        for (String w : text.split("\\s+")) {
            if (!w.isEmpty()) {
                counts.merge(w, 1, Integer::sum);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        return sb.toString();
    }

    private static String read(Path p) throws Exception {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test
    public void sampleDatasetProducesTheDocumentedOutput() throws Exception {
        Path input = Paths.get("data", "data2.txt");
        Path output = tmp.getRoot().toPath().resolve("output");

        assertEquals(0, runDriver(input.toString(), output.toString()));

        assertTrue(Files.exists(output.resolve("_SUCCESS")));
        String actual = read(output.resolve("part-r-00000"));
        assertEquals(expectedCounts(read(input)), actual);
        assertEquals(read(Paths.get("sample-output", "part-r-00000")), actual);
        assertEquals(68, actual.split("\n").length);
    }

    @Test
    public void handlesRepeatedWordsCaseAndPunctuationAcrossLines() throws Exception {
        String text = "Hadoop hadoop HADOOP\n\n  hadoop,  map\treduce map \n\t\nreduce.\n";
        File input = tmp.newFile("mixed.txt");
        Files.write(input.toPath(), text.getBytes(StandardCharsets.UTF_8));
        Path output = tmp.getRoot().toPath().resolve("mixed-out");

        assertEquals(0, runDriver(input.getPath(), output.toString()));

        String expected = "HADOOP\t1\nHadoop\t1\nhadoop\t1\nhadoop,\t1\nmap\t2\nreduce\t1\nreduce.\t1\n";
        assertEquals(expected, read(output.resolve("part-r-00000")));
        assertEquals(expectedCounts(text), expected);
    }

    @Test
    public void emptyInputProducesEmptyOutput() throws Exception {
        File input = tmp.newFile("empty.txt");
        Path output = tmp.getRoot().toPath().resolve("empty-out");

        assertEquals(0, runDriver(input.getPath(), output.toString()));

        assertTrue(Files.exists(output.resolve("_SUCCESS")));
        assertEquals("", read(output.resolve("part-r-00000")));
    }

    @Test
    public void wrongNumberOfArgumentsExitsWithUsageCode2() throws Exception {
        assertEquals(2, runDriver("only-one-argument"));
    }
}
