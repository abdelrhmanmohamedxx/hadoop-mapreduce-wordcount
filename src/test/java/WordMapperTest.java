import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.junit.Test;

/** Unit tests for {@code WordCount.WordMapper} (whitespace tokenization, unchanged from the original). */
public class WordMapperTest {

    private static List<Map.Entry<String, Integer>> map(String line) throws Exception {
        ContextRecorder recorder = new ContextRecorder();
        new WordCount.WordMapper().map(new LongWritable(0), new Text(line), recorder.mapperContext());
        return recorder.output;
    }

    private static List<String> keys(List<Map.Entry<String, Integer>> pairs) {
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, Integer> p : pairs) {
            keys.add(p.getKey());
        }
        return keys;
    }

    @Test
    public void emitsOnePairPerWordWithValueOne() throws Exception {
        List<Map.Entry<String, Integer>> out = map("big data big");
        assertEquals(java.util.Arrays.asList("big", "data", "big"), keys(out));
        for (Map.Entry<String, Integer> p : out) {
            assertEquals(Integer.valueOf(1), p.getValue());
        }
    }

    @Test
    public void repeatedWordsAreEmittedSeparately() throws Exception {
        assertEquals(java.util.Arrays.asList("go", "go", "go"), keys(map("go go go")));
    }

    @Test
    public void collapsesRunsOfSpacesTabsAndOtherWhitespace() throws Exception {
        assertEquals(java.util.Arrays.asList("a", "b", "c", "d"),
                keys(map("a    b\t\tc \t\f d")));
    }

    @Test
    public void ignoresLeadingAndTrailingWhitespace() throws Exception {
        assertEquals(java.util.Arrays.asList("hadoop", "yarn"), keys(map("   hadoop yarn \t ")));
    }

    @Test
    public void emptyLineEmitsNothing() throws Exception {
        assertTrue(map("").isEmpty());
    }

    @Test
    public void whitespaceOnlyLineEmitsNothing() throws Exception {
        assertTrue(map(" \t  ").isEmpty());
    }

    @Test
    public void isCaseSensitive() throws Exception {
        assertEquals(java.util.Arrays.asList("The", "the", "THE"), keys(map("The the THE")));
    }

    @Test
    public void keepsPunctuationAttachedToWords() throws Exception {
        assertEquals(java.util.Arrays.asList("chaos,", "chaos", "air.", "it's", "(x)"),
                keys(map("chaos, chaos air. it's (x)")));
    }

    @Test
    public void keepsNonAsciiCharacters() throws Exception {
        assertEquals(java.util.Arrays.asList("café", "naïve"), keys(map("café naïve")));
    }
}
