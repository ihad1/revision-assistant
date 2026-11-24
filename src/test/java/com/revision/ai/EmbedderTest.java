package com.revision.ai;

import com.revision.service.EmbeddingService;
import com.revision.service.impl.EmbeddingServiceImpl;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EmbedderTest {

    private static final Path MODEL_DIR = Path.of("data/models/bge-small-zh");

    private static Embedder embedder;

    @BeforeAll
    static void loadModel() throws Exception {
        embedder = Embedder.load(MODEL_DIR);
    }

    @AfterAll
    static void closeModel() {
        if (embedder != null) {
            embedder.close();
        }
    }

    private static double norm(float[] vector) {
        double sum = 0;
        for (float v : vector) {
            sum += (double) v * v;
        }
        return Math.sqrt(sum);
    }

    @Test
    void modelIsAvailableWith512Dimensions() {
        assertThat(embedder.isAvailable()).isTrue();
        assertThat(embedder.dimension()).isEqualTo(512);
    }

    @Test
    void embedReturnsL2Normalized512Vector() {
        float[] vector = embedder.embed("截断误差是指舍入之前先截断有效数字产生的误差。");
        assertThat(vector).hasSize(512);
        assertThat(norm(vector)).isCloseTo(1.0, within(1e-3));
    }

    @Test
    void sameTextProducesSameVector() {
        float[] first = embedder.embed("概率论与数理统计");
        float[] second = embedder.embed("概率论与数理统计");
        assertThat(first).containsExactly(second);
    }

    @Test
    void longTextIsTruncatedWithoutError() {
        float[] vector = embedder.embed("长".repeat(2000));
        assertThat(vector).hasSize(512);
        assertThat(norm(vector)).isCloseTo(1.0, within(1e-3));
    }

    @Test
    void embeddingServiceDelegatesToEmbedder() {
        EmbeddingService service = new EmbeddingServiceImpl(embedder);
        assertThat(service.isAvailable()).isTrue();
        assertThat(service.dimension()).isEqualTo(512);
        assertThat(service.embed("线性代数")).hasSize(512);
    }

}
