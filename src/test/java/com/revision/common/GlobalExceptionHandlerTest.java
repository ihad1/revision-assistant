package com.revision.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    @Test
    void maxUpload_returns1003WithLimitMessage() {
        Result<Void> result = new GlobalExceptionHandler().handleMaxUpload(null);

        assertThat(result.getCode()).isEqualTo(ErrorCode.FILE_TOO_LARGE.getCode());
        assertThat(result.getMessage()).isEqualTo("文件超过 30MB 限制");
    }

}
