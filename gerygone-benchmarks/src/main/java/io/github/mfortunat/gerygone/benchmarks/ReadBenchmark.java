package io.github.mfortunat.gerygone.benchmarks;

import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.jackson3.GerygoneModule;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import tools.jackson.databind.json.JsonMapper;

/** Reads the same payload with and without Gerygone. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class ReadBenchmark {

    public record Plain(String id, String title, List<PlainLine> lines, Map<String, Object> metadata) {}

    public record PlainLine(String sku, String description, int quantity, double price) {}

    @Sanitised
    public record Checked(String id, String title, List<PlainLine> lines, Map<String, Object> metadata) {}

    /** Order lines: 1 gives a payload of about 0.3 KB, 100 about 14 KB. */
    @Param({"1", "100"})
    int lines;

    private final JsonMapper plain = JsonMapper.builder().build();
    private final JsonMapper gerygone = JsonMapper.builder().addModule(new GerygoneModule()).build();
    private byte[] json;

    @Setup
    public void setUp() {
        var line = "{\"sku\":\"SKU-12345\",\"description\":\"Caff\u00E8 in grani, tostatura media, confezione da un chilo\","
                + "\"quantity\":3,\"price\":17.5}";
        json = ("{\"id\":\"0b7e6c1e-7f0c-4a56-9a0e-0d4c2f1f3b11\",\"title\":\"Weekly order for the office kitchen\",\"lines\":["
                + String.join(",", java.util.Collections.nCopies(lines, line))
                + "],\"metadata\":{\"source\":\"web\",\"tags\":[\"a\",\"b\"],\"nested\":{\"k\":\"v\"}}}").getBytes(StandardCharsets.UTF_8);
    }

    @Benchmark
    public Object plainJackson() {
        return plain.readValue(json, Plain.class);
    }

    /** The module is installed but the class has no annotation. */
    @Benchmark
    public Object moduleWithoutAnnotation() {
        return gerygone.readValue(json, Plain.class);
    }

    @Benchmark
    public Object defaultChecks() {
        return gerygone.readValue(json, Checked.class);
    }
}
