package com.revision.ai;

import com.revision.pojo.entity.Chunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class Chunker {

    static final int MIN_CHUNK = 120;
    static final int MAX_CHUNK = 500;
    static final int TINY = 40;

    public List<Chunk> chunk(List<PageText> pages) {
        List<Chunk> chunks = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        int pendingPage = -1;
        int seq = 0;

        for (PageText page : pages) {
            String text = normalize(page.text());
            if (text.isEmpty()) {
                continue;
            }
            if (text.length() >= MIN_CHUNK) {
                seq = flushPending(chunks, pending, pendingPage, seq);
                pending.setLength(0);
                pendingPage = -1;
                seq = emitLongPage(chunks, text, page.pageNo(), seq);
            } else {
                if (pending.length() == 0) {
                    pendingPage = page.pageNo();
                } else {
                    pending.append('\n');
                }
                pending.append(text);
            }
        }
        flushPending(chunks, pending, pendingPage, seq);
        log.info("chunkPages pages={}, chunks={}", pages.size(), chunks.size());
        return chunks;
    }

    private int flushPending(List<Chunk> chunks, StringBuilder pending, int pageNo, int seq) {
        if (pending.length() >= TINY) {
            chunks.add(build(pending.toString(), pageNo, seq++));
        }
        return seq;
    }

    private int emitLongPage(List<Chunk> chunks, String text, int pageNo, int seq) {
        if (text.length() <= MAX_CHUNK) {
            chunks.add(build(text, pageNo, seq++));
            return seq;
        }
        for (String piece : splitBySentence(text)) {
            chunks.add(build(piece, pageNo, seq++));
        }
        return seq;
    }

    private List<String> splitBySentence(String text) {
        List<String> sentences = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '；' || c == '\n') {
                sentences.add(text.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            sentences.add(text.substring(start));
        }

        List<String> pieces = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String raw : sentences) {
            String sentence = raw.strip();
            if (sentence.isEmpty()) {
                continue;
            }
            if (sentence.length() > MAX_CHUNK) {
                flushCurrent(pieces, current);
                for (int from = 0; from < sentence.length(); from += MAX_CHUNK) {
                    pieces.add(sentence.substring(from, Math.min(from + MAX_CHUNK, sentence.length())));
                }
                continue;
            }
            if (current.length() + sentence.length() > MAX_CHUNK) {
                flushCurrent(pieces, current);
            }
            current.append(sentence);
        }
        flushCurrent(pieces, current);
        return pieces;
    }

    private void flushCurrent(List<String> pieces, StringBuilder current) {
        if (current.length() > 0) {
            pieces.add(current.toString());
            current.setLength(0);
        }
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\r\n", "\n").replace('\r', '\n').strip();
    }

    private Chunk build(String content, int pageNo, int seq) {
        Chunk chunk = new Chunk();
        chunk.setPageNo(pageNo);
        chunk.setSeq(seq);
        chunk.setContent(content);
        chunk.setCharCount(content.length());
        return chunk;
    }

}
