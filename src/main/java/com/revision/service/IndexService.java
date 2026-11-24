package com.revision.service;

public interface IndexService {

    CourseIndex getIndex(Long courseId);

    void evict(Long courseId);

    record CourseIndex(long[] chunkIds, float[][] vectors) {
        public int size() {
            return chunkIds.length;
        }
    }

}
