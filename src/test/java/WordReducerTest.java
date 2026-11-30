import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.apache.hadoop.io.IntWritable;
import org.apache.hadoop.io.Text;
import org.junit.Test;

/** Unit tests for {@code WordCount.WordReducer}, which the driver uses as both combiner and reducer. */
public class WordReducerTest {

    private static List<Map.Entry<String, Integer>> reduce(String key, int... counts) throws Exception {
        ContextRecorder recorder = new ContextRecorder();
        IntWritable[] values = new IntWritable[counts.length];
        for (int i = 0; i < counts.length; i++) {
            values[i] = new IntWritable(counts[i]);
        }
        new WordCount.WordReducer().reduce(new Text(key), Arrays.asList(values), recorder.reducerContext());
        return recorder.output;
    }

    private static int single(List<Map.Entry<String, Integer>> out, String key) {
        assertEquals(1, out.size());
        assertEquals(key, out.get(0).getKey());
        return out.get(0).getValue();
    }

    @Test
    public void sumsOnesForRepeatedWord() throws Exception {
        assertEquals(5, single(reduce("a", 1, 1, 1, 1, 1), "a"));
    }

    @Test
    public void singleOccurrence() throws Exception {
        assertEquals(1, single(reduce("Neon", 1), "Neon"));
    }

    @Test
    public void sumsPartialCountsProducedByTheCombiner() throws Exception {
        assertEquals(10, single(reduce("city", 3, 5, 2), "city"));
    }

    @Test
    public void combinerThenReducerGivesSameTotalAsReducerAlone() throws Exception {
        // Two map tasks each combine their own ones locally; the reducer then sums the partial counts.
        int partial1 = single(reduce("the", 1, 1, 1), "the");
        int partial2 = single(reduce("the", 1, 1), "the");
        int combined = single(reduce("the", partial1, partial2), "the");
        int direct = single(reduce("the", 1, 1, 1, 1, 1), "the");
        assertEquals(direct, combined);
        assertEquals(5, combined);
    }

    @Test
    public void noValuesGivesZero() throws Exception {
        ContextRecorder recorder = new ContextRecorder();
        new WordCount.WordReducer().reduce(new Text("x"), Collections.<IntWritable>emptyList(),
                recorder.reducerContext());
        assertEquals(0, single(recorder.output, "x"));
    }
}
