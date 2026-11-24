package com.revision.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String uploadDir;
    private String modelDir;
    private String deepseekKey;
    private Retrieval retrieval = new Retrieval();
    private Limits limits = new Limits();

    @Data
    public static class Retrieval {
        private double threshold = 0.48;
        private int topK = 5;
    }

    @Data
    public static class Limits {
        private long maxFileSize = 31457280L;
        private int maxFilesPerCourse = 20;
        private long maxTotalSizePerCourse = 524288000L;
    }

}
