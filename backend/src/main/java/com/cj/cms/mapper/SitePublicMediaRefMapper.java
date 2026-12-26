package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SitePublicMediaRef;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 站点公开媒体有效发布引用索引 Mapper（Issue #75）。
 */
public interface SitePublicMediaRefMapper extends BaseMapper<SitePublicMediaRef> {

    /**
     * 按 (site_id, asset_id, is_deleted) 走联合索引 O(1) 判断素材在目标站点是否存在有效发布引用。
     */
    @Select("SELECT COUNT(1) FROM site_public_media_ref WHERE site_id = #{siteId} AND asset_id = #{assetId} AND is_deleted = 0")
    long countActiveRef(@Param("siteId") Long siteId, @Param("assetId") Long assetId);
}
