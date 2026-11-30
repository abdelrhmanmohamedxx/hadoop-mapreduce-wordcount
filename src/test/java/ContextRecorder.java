import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.hadoop.io.IntWritable;
import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.MapContext;
import org.apache.hadoop.mapreduce.Mapper;
import org.apache.hadoop.mapreduce.ReduceContext;
import org.apache.hadoop.mapreduce.Reducer;
import org.apache.hadoop.mapreduce.lib.map.WrappedMapper;
import org.apache.hadoop.mapreduce.lib.reduce.WrappedReducer;

/**
 * Test helper: builds real Hadoop {@code Mapper.Context} / {@code Reducer.Context}
 * objects (via Hadoop's own WrappedMapper / WrappedReducer) whose only supported
 * operation is {@code write}. Every emitted (key, value) pair is copied into
 * {@link #output}, because Hadoop reuses the same Text / IntWritable instances.
 */
final class ContextRecorder {

    final List<Map.Entry<String, Integer>> output = new ArrayList<>();

    private Object recordingProxy(Class<?> contextInterface) {
        return Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {contextInterface},
                (proxy, method, args) -> {
                    if ("write".equals(method.getName())) {
                        output.add(new java.util.AbstractMap.SimpleImmutableEntry<>(
                                args[0].toString(), ((IntWritable) args[1]).get()));
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    Mapper<LongWritable, Text, Text, IntWritable>.Context mapperContext() {
        MapContext<LongWritable, Text, Text, IntWritable> base =
                (MapContext<LongWritable, Text, Text, IntWritable>) recordingProxy(MapContext.class);
        return new WrappedMapper<LongWritable, Text, Text, IntWritable>().getMapContext(base);
    }

    @SuppressWarnings("unchecked")
    Reducer<Text, IntWritable, Text, IntWritable>.Context reducerContext() {
        ReduceContext<Text, IntWritable, Text, IntWritable> base =
                (ReduceContext<Text, IntWritable, Text, IntWritable>) recordingProxy(ReduceContext.class);
        return new WrappedReducer<Text, IntWritable, Text, IntWritable>().getReducerContext(base);
    }
}
