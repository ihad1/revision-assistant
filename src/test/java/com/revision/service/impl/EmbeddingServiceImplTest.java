package com.revision.service.impl;

import com.revision.ai.Embedder;
import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmbeddingServiceImplTest {

    @Test
    void unavailableModel_throwsModelCallFailed() {
        EmbeddingServiceImpl service = new EmbeddingServiceImpl(Embedder.unavailable());

        assertThat(service.isAvailable()).isFalse();
        assertThatThrownBy(() -> service.embed("任意文本"))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode())
                        .isEqualTo(ErrorCode.MODEL_CALL_FAILED.getCode()));
    }

}
