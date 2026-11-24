package com.revision.service.impl;

import com.revision.ai.Embedder;
import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.service.EmbeddingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmbeddingServiceImpl implements EmbeddingService {

    private final Embedder embedder;

    public EmbeddingServiceImpl(Embedder embedder) {
        this.embedder = embedder;
    }

    @Override
    public float[] embed(String text) {
        log.info("embed textLength={}", text == null ? 0 : text.length());
        if (!embedder.isAvailable()) {
            throw new BizException(ErrorCode.MODEL_CALL_FAILED, "Embedding 模型未加载");
        }
        try {
            return embedder.embed(text);
        } catch (IllegalStateException e) {
            log.error("embed failed", e);
            throw new BizException(ErrorCode.MODEL_CALL_FAILED, e.getMessage());
        }
    }

    @Override
    public int dimension() {
        return embedder.dimension();
    }

    @Override
    public boolean isAvailable() {
        return embedder.isAvailable();
    }

}
