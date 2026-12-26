package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.Site;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 外贸企业站点表 Mapper。
 */
public interface SiteMapper extends BaseMapper<Site> {

    /**
     * 按站点主键加悲观行锁查询，用于并发续期与到期停服扫描互斥，防止旧停服任务误停已续期站点（Q29、Q56）。
     */
    @Select("SELECT * FROM site WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Site selectByIdForUpdate(@Param("id") Long id);

    /**
     * 原子递增站点内容缓存版本号（Issue #79：确保新版本原子切换，旧刷新任务晚到绝不覆盖）。
     */
    @Update("UPDATE site SET cache_epoch = COALESCE(cache_epoch, 1) + 1, update_time = CURRENT_TIMESTAMP(3) WHERE id = #{siteId} AND is_deleted = 0")
    int incrementCacheEpoch(@Param("siteId") Long siteId);

    /**
     * 读取站点当前最新缓存版本号。
     */
    @Select("SELECT COALESCE(cache_epoch, 1) FROM site WHERE id = #{siteId} AND is_deleted = 0")
    Long selectCurrentCacheEpoch(@Param("siteId") Long siteId);
}
