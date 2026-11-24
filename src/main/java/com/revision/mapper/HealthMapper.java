package com.revision.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface HealthMapper {

    @Select("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")
    int countTables();

}
