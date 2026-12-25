package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SiteArticle;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 站点文章表 Mapper。
 */
@Mapper
public interface SiteArticleMapper extends BaseMapper<SiteArticle> {

    /**
     * 按主键、站点与工作空间加行级排他锁查询未删除文章。
     */
    @Select("SELECT * FROM site_article WHERE id = #{id} AND site_id = #{siteId} AND workspace_id = #{workspaceId} AND is_deleted = 0 FOR UPDATE")
    SiteArticle selectOwnedForUpdate(
            @Param("id") Long id,
            @Param("siteId") Long siteId,
            @Param("workspaceId") Long workspaceId
    );
}
