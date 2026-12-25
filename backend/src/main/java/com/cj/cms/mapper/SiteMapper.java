package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.Site;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 外贸企业站点表 Mapper。
 */
public interface SiteMapper extends BaseMapper<Site> {

    /**
     * 按站点主键加悲观行锁查询，用于并发续期与到期停服扫描互斥，防止旧停服任务误停已续期站点（Q29、Q56）。
     */
    @Select("SELECT * FROM site WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Site selectByIdForUpdate(@Param("id") Long id);
}
