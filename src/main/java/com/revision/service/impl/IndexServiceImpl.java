package com.revision.service.impl;

import com.revision.mapper.ChunkMapper;
import com.revision.service.IndexService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class IndexServiceImpl implements IndexService {

    private final ConcurrentHashMap<Long, CourseIndex> cache = new ConcurrentHashMap<>();
    private final ChunkMapper chunkMapper;

    public IndexServiceImpl(ChunkMapper chunkMapper) {
        this.chunkMapper = chunkMapper;
    }

    @Override
    public CourseIndex getIndex(Long courseId) {
        return cache.computeIfAbsent(courseId, this::load);
    }

    @Override
    public void evict(Long courseId) {
        if (cache.remove(courseId) != null) {
            log.info("evictIndex courseId={}", courseId);
        }
    }

    private CourseIndex load(Long courseId) {
        List<Map<String, Object>> rows = chunkMapper.selectVectorsByCourse(courseId);
        long[] chunkIds = new long[rows.size()];
        float[][] vectors = new float[rows.size()][];
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            chunkIds[i] = ((Number) row.get("id")).longValue();
            vectors[i] = toFloats((byte[]) row.get("embedding"));
        }
        log.info("loadIndex courseId={}, chunks={}", courseId, chunkIds.length);
        return new CourseIndex(chunkIds, vectors);
    }

    private float[] toFloats(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        float[] vector = new float[bytes.length / 4];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = buffer.getFloat();
        }
        return vector;
    }

}
