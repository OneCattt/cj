package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SitePage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 站点页面表 Mapper。
 */
public interface SitePageMapper extends BaseMapper<SitePage> {

    /**
     * 按主键与工作空间、站点归属加悲观行锁查询页面，确保并发发布时版本号严格递增。
     *
     * @param id          页面主键 ID
     * @param siteId      所属站点 ID
     * @param workspaceId 所属工作空间 ID
     * @return 未删除的页面记录，不存在或无权访问时返回 null
     */
    @Select("SELECT * FROM site_page WHERE id = #{id} AND site_id = #{siteId} AND workspace_id = #{workspaceId} AND is_deleted = 0 FOR UPDATE")
    SitePage selectOwnedForUpdate(
            @Param("id") Long id,
            @Param("siteId") Long siteId,
            @Param("workspaceId") Long workspaceId
    );
}
