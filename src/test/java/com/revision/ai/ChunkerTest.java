package com.revision.ai;

import com.revision.pojo.entity.Chunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkerTest {

    private final Chunker chunker = new Chunker();

    private List<Chunk> chunk(PageText... pages) {
        return chunker.chunk(List.of(pages));
    }

    @Test
    void longPage_becomesSingleChunk() {
        List<Chunk> chunks = chunk(new PageText(1, "a".repeat(150)));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getPageNo()).isEqualTo(1);
        assertThat(chunks.get(0).getSeq()).isEqualTo(0);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(150);
    }

    @Test
    void pageAtMinChunkIsStandalone() {
        List<Chunk> chunks = chunk(new PageText(1, "b".repeat(120)));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(120);
    }

    @Test
    void shortPagesAccumulateIntoOneChunk() {
        List<Chunk> chunks = chunk(
                new PageText(1, "x".repeat(50)),
                new PageText(2, "y".repeat(50)));
        assertThat(chunks).hasSize(1);
        Chunk c = chunks.get(0);
        assertThat(c.getPageNo()).isEqualTo(1);
        assertThat(c.getCharCount()).isEqualTo(101);
        assertThat(c.getContent()).contains("x").contains("y");
    }

    @Test
    void tinyPendingBelowThresholdIsDiscarded() {
        List<Chunk> chunks = chunk(new PageText(1, "z".repeat(39)));
        assertThat(chunks).isEmpty();
    }

    @Test
    void pendingAtOrAboveThresholdIsKept() {
        List<Chunk> chunks = chunk(new PageText(1, "z".repeat(40)));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(40);
    }

    @Test
    void longPageIsNotDraggedByTinyPrecedingPages() {
        List<Chunk> chunks = chunk(
                new PageText(1, "s".repeat(30)),
                new PageText(2, "L".repeat(150)));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getPageNo()).isEqualTo(2);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(150);
    }

    @Test
    void shortThenLongProducesTwoChunks() {
        List<Chunk> chunks = chunk(
                new PageText(1, "s".repeat(50)),
                new PageText(2, "L".repeat(150)));
        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).getPageNo()).isEqualTo(1);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(50);
        assertThat(chunks.get(1).getPageNo()).isEqualTo(2);
        assertThat(chunks.get(1).getCharCount()).isEqualTo(150);
        assertThat(chunks.get(0).getSeq()).isEqualTo(0);
        assertThat(chunks.get(1).getSeq()).isEqualTo(1);
    }

    @Test
    void veryLongPageSplitsBySentenceUnderMax() {
        String sentence = "a".repeat(199) + "。";
        String page = sentence.repeat(3);
        List<Chunk> chunks = chunk(new PageText(1, page));
        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).getCharCount()).isEqualTo(400);
        assertThat(chunks.get(1).getCharCount()).isEqualTo(200);
        assertThat(chunks).allSatisfy(c -> {
            assertThat(c.getCharCount()).isLessThanOrEqualTo(500);
            assertThat(c.getPageNo()).isEqualTo(1);
        });
    }

    @Test
    void singleHugeSentenceIsHardSplit() {
        List<Chunk> chunks = chunk(new PageText(1, "c".repeat(1200)));
        assertThat(chunks).hasSize(3);
        assertThat(chunks).extracting(Chunk::getCharCount).containsExactly(500, 500, 200);
    }

    @Test
    void seqIsContinuousAcrossPages() {
        List<Chunk> chunks = chunk(
                new PageText(1, "a".repeat(150)),
                new PageText(2, "b".repeat(50)),
                new PageText(3, "c".repeat(160)));
        assertThat(chunks).extracting(Chunk::getSeq).containsExactly(0, 1, 2);
    }

    @Test
    void blankPagesAreIgnored() {
        List<Chunk> chunks = chunk(
                new PageText(1, "   "),
                new PageText(2, "d".repeat(150)));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getPageNo()).isEqualTo(2);
    }

    @Test
    void whitespaceAndCarriageReturnsAreNormalized() {
        List<Chunk> chunks = chunk(new PageText(1, "  " + "e".repeat(130) + "\r\n  "));
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getContent()).doesNotContain("\r");
        assertThat(chunks.get(0).getCharCount()).isEqualTo(130);
    }

}
