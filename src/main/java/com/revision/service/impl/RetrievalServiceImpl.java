package com.revision.service.impl;

import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.config.AppProperties;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.CourseMapper;
import com.revision.service.EmbeddingService;
import com.revision.service.IndexService;
import com.revision.service.RetrievalService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class RetrievalServiceImpl implements RetrievalService {

    private final CourseMapper courseMapper;
    private final ChunkMapper chunkMapper;
    private final IndexService indexService;
    private final EmbeddingService embeddingService;
    private final AppProperties appProperties;

    public RetrievalServiceImpl(CourseMapper courseMapper,
                                ChunkMapper chunkMapper,
                                IndexService indexService,
                                EmbeddingService embeddingService,
                                AppProperties appProperties) {
        this.courseMapper = courseMapper;
        this.chunkMapper = chunkMapper;
        this.indexService = indexService;
        this.embeddingService = embeddingService;
        this.appProperties = appProperties;
    }

    @Override
    public RetrievalResult retrieve(Long courseId, String question) {
        log.info("retrieve courseId={}, questionLength={}", courseId,
                question == null ? 0 : question.length());
        if (courseMapper.countSuccessFiles(courseId) == 0) {
            throw new BizException(ErrorCode.NO_AVAILABLE_FILE, "该课程暂无可用课件");
        }

        AppProperties.Retrieval config = appProperties.getRetrieval();
        float[] query = normalize(embeddingService.embed(question));
        IndexService.CourseIndex index = indexService.getIndex(courseId);
        int size = index.size();
        if (size == 0) {
            return new RetrievalResult(List.of(), 0.0);
        }

        double[] scores = new double[size];
        Integer[] order = new Integer[size];
        for (int i = 0; i < size; i++) {
            scores[i] = dot(query, index.vectors()[i]);
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(scores[b], scores[a]));

        double bestScore = scores[order[0]];
        if (bestScore < config.getThreshold()) {
            log.info("retrieve noRelevant courseId={}, bestScore={}", courseId, round(bestScore));
            return new RetrievalResult(List.of(), bestScore);
        }

        int topK = Math.min(config.getTopK(), size);
        List<Long> topIds = new ArrayList<>(topK);
        for (int i = 0; i < topK; i++) {
            topIds.add(index.chunkIds()[order[i]]);
        }
        Map<Long, Map<String, Object>> details = loadDetails(topIds);

        List<RetrievedChunk> chunks = new ArrayList<>(topK);
        for (int i = 0; i < topK; i++) {
            long chunkId = index.chunkIds()[order[i]];
            Map<String, Object> row = details.get(chunkId);
            if (row == null) {
                continue;
            }
            chunks.add(new RetrievedChunk(
                    chunkId,
                    ((Number) row.get("fileId")).longValue(),
                    (String) row.get("fileName"),
                    (String) row.get("fileType"),
                    ((Number) row.get("pageNo")).intValue(),
                    (String) row.get("content"),
                    scores[order[i]]));
        }
        log.info("retrieve done courseId={}, returned={}, bestScore={}, scores={}",
                courseId, chunks.size(), round(bestScore), topScores(scores, order, topK));
        return new RetrievalResult(chunks, bestScore);
    }

    private Map<Long, Map<String, Object>> loadDetails(List<Long> ids) {
        Map<Long, Map<String, Object>> details = new HashMap<>();
        for (Map<String, Object> row : chunkMapper.selectDetailByIds(ids)) {
            long chunkId = ((Number) row.get("chunkId")).longValue();
            details.put(chunkId, row);
        }
        return details;
    }

    private float[] normalize(float[] vector) {
        double sum = 0;
        for (float v : vector) {
            sum += (double) v * v;
        }
        float norm = (float) Math.sqrt(sum);
        if (norm == 0f) {
            return vector;
        }
        float[] out = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            out[i] = vector[i] / norm;
        }
        return out;
    }

    private double dot(float[] a, float[] b) {
        int length = Math.min(a.length, b.length);
        double sum = 0;
        for (int i = 0; i < length; i++) {
            sum += (double) a[i] * b[i];
        }
        return sum;
    }

    private List<Double> topScores(double[] scores, Integer[] order, int topK) {
        List<Double> top = new ArrayList<>(topK);
        for (int i = 0; i < topK; i++) {
            top.add(round(scores[order[i]]));
        }
        return top;
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

}
