package com.revision.service;

import org.springframework.scheduling.annotation.Async;

public interface ParseService {

    @Async("parseExecutor")
    void parse(Long fileId);

}
