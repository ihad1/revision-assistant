package com.revision.service;

import java.util.List;

public interface RetrievalService {

    RetrievalResult retrieve(Long courseId, String question);

    record RetrievedChunk(Long chunkId, Long fileId, String fileName, String fileType,
                          int pageNo, String content, double score) {
    }

    record RetrievalResult(List<RetrievedChunk> chunks, double bestScore) {
        public boolean isEmpty() {
            return chunks.isEmpty();
        }
    }

}
