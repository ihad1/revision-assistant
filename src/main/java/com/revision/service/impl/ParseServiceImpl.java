package com.revision.service.impl;

import com.revision.ai.Chunker;
import com.revision.ai.DocumentParser;
import com.revision.ai.PageText;
import com.revision.config.AppProperties;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.DocFileMapper;
import com.revision.pojo.entity.Chunk;
import com.revision.pojo.entity.DocFile;
import com.revision.service.EmbeddingService;
import com.revision.service.IndexService;
import com.revision.service.ParseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ParseServiceImpl implements ParseService {

    private static final int BATCH_SIZE = 20;

    private final DocFileMapper docFileMapper;
    private final ChunkMapper chunkMapper;
    private final DocumentParser documentParser;
    private final Chunker chunker;
    private final EmbeddingService embeddingService;
    private final IndexService indexService;
    private final AppProperties appProperties;

    public ParseServiceImpl(DocFileMapper docFileMapper,
                            ChunkMapper chunkMapper,
                            DocumentParser documentParser,
                            Chunker chunker,
                            EmbeddingService embeddingService,
                            IndexService indexService,
                            AppProperties appProperties) {
        this.docFileMapper = docFileMapper;
        this.chunkMapper = chunkMapper;
        this.documentParser = documentParser;
        this.chunker = chunker;
        this.embeddingService = embeddingService;
        this.indexService = indexService;
        this.appProperties = appProperties;
    }

    @Async("parseExecutor")
    @Override
    public void parse(Long fileId) {
        log.info("parseFile start fileId={}", fileId);
        DocFile file = docFileMapper.selectById(fileId);
        if (file == null) {
            log.warn("parseFile skip, file not found fileId={}", fileId);
            return;
        }
        try {
            docFileMapper.updateProgress(fileId, "PARSING", 5, "解析中");

            Path path = Paths.get(appProperties.getUploadDir(),
                    String.valueOf(file.getCourseId()), file.getStoredName());
            List<PageText> pages = documentParser.parse(path);
            int pageCount = pages.size();
            int emptyPages = (int) pages.stream()
                    .filter(p -> p.text() == null || p.text().isBlank())
                    .count();
            docFileMapper.updatePageInfo(fileId, pageCount, emptyPages, 30);

            docFileMapper.updateProgress(fileId, "PARSING", 50, "切块中");
            List<Chunk> chunks = chunker.chunk(pages);
            for (Chunk chunk : chunks) {
                chunk.setCourseId(file.getCourseId());
                chunk.setFileId(fileId);
            }

            docFileMapper.updateProgress(fileId, "PARSING", 50, "向量化中");
            int total = chunks.size();
            int done = 0;
            List<Chunk> batch = new ArrayList<>(BATCH_SIZE);
            for (Chunk chunk : chunks) {
                float[] vector = embeddingService.embed(chunk.getContent());
                chunk.setEmbedding(toBytes(vector));
                chunk.setDim(vector.length);
                batch.add(chunk);
                done++;
                if (batch.size() >= BATCH_SIZE) {
                    chunkMapper.batchInsert(batch);
                    batch.clear();
                    docFileMapper.updateProgress(fileId, "PARSING", progressOf(done, total), "向量化中");
                }
            }
            if (!batch.isEmpty()) {
                chunkMapper.batchInsert(batch);
            }

            if (docFileMapper.selectById(fileId) == null) {
                log.info("parseFile aborted, file deleted during parse fileId={}", fileId);
                chunkMapper.deleteByFile(fileId);
                indexService.evict(file.getCourseId());
                return;
            }

            docFileMapper.updateChunkCount(fileId, total, 100);
            docFileMapper.updateProgress(fileId, "SUCCESS", 100, "完成");
            indexService.evict(file.getCourseId());
            log.info("parseFile success fileId={}, pages={}, emptyPages={}, chunks={}",
                    fileId, pageCount, emptyPages, total);
        } catch (Exception e) {
            log.error("parseFile failed fileId={}", fileId, e);
            docFileMapper.markFailed(fileId, truncate(e));
        }
    }

    private int progressOf(int done, int total) {
        if (total == 0) {
            return 95;
        }
        int progress = 50 + (int) (done * 45.0 / total);
        return Math.min(progress, 95);
    }

    private byte[] toBytes(float[] vector) {
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * 4);
        for (float v : vector) {
            buffer.putFloat(v);
        }
        return buffer.array();
    }

    private String truncate(Exception e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }

}
