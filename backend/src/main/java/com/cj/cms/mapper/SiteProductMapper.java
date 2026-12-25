package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SiteProduct;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 站点产品表 Mapper。
 */
public interface SiteProductMapper extends BaseMapper<SiteProduct> {

    /**
     * 按主键、站点与工作空间归属加悲观行锁查询产品记录，确保草稿并发编辑与版本校验一致。
     *
     * @param id          产品主键 ID
     * @param siteId      所属站点 ID
     * @param workspaceId 所属工作空间 ID
     * @return 未删除的产品记录，不存在或无权访问时返回 null
     */
    @Select("SELECT * FROM site_product WHERE id = #{id} AND site_id = #{siteId} AND workspace_id = #{workspaceId} AND is_deleted = 0 FOR UPDATE")
    SiteProduct selectOwnedForUpdate(
            @Param("id") Long id,
            @Param("siteId") Long siteId,
            @Param("workspaceId") Long workspaceId
    );
}
