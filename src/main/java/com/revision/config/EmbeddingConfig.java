package com.revision.config;

import com.revision.ai.Embedder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Paths;

@Slf4j
@Configuration
public class EmbeddingConfig {

    @Bean(destroyMethod = "close")
    public Embedder embedder(AppProperties appProperties) {
        String dir = appProperties.getModelDir();
        try {
            Embedder embedder = Embedder.load(Paths.get(dir));
            log.info("embedding model loaded dir={}, dim={}", dir, embedder.dimension());
            return embedder;
        } catch (Exception e) {
            // 模型缺失或加载失败不阻塞启动，健康检查标记 model=fail
            log.error("embedding model load failed dir={}", dir, e);
            return Embedder.unavailable();
        }
    }

}
