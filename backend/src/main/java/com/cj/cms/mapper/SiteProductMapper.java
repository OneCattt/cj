package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SiteProduct;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 站点产品表 Mapper（含 Issue #76 已发布内容数据库筛选、聚合与分页查询）。
 */
public interface SiteProductMapper extends BaseMapper<SiteProduct> {

    /**
     * 按主键、站点与工作空间归属加悲观行锁查询产品记录，确保草稿并发编辑与版本校验一致。
     */
    @Select("SELECT * FROM site_product WHERE id = #{id} AND site_id = #{siteId} AND workspace_id = #{workspaceId} AND is_deleted = 0 FOR UPDATE")
    SiteProduct selectOwnedForUpdate(
            @Param("id") Long id,
            @Param("siteId") Long siteId,
            @Param("workspaceId") Long workspaceId
    );

    /**
     * #76：按已发布查询列统计符合筛选条件的产品总数（绝不匹配草稿改动）。
     */
    @Select("""
            <script>
            SELECT COUNT(1) FROM site_product
            WHERE site_id = #{siteId}
              AND publish_status = 'PUBLISHED'
              AND published_snapshot_json IS NOT NULL
              AND is_deleted = 0
              <if test="categoryLower != null and categoryLower != ''">
                AND (LOWER(published_category_name) = #{categoryLower} OR published_category_slug = #{categorySlug})
              </if>
              <if test="tagQuotePattern != null and tagQuotePattern != ''">
                AND LOWER(COALESCE(published_tags_json, '')) LIKE #{tagQuotePattern}
              </if>
              <if test="keywordPattern != null and keywordPattern != ''">
                AND (LOWER(published_name) LIKE #{keywordPattern}
                     OR LOWER(published_model_no) LIKE #{keywordPattern}
                     OR LOWER(published_summary) LIKE #{keywordPattern})
              </if>
            </script>
            """)
    long countPublishedFiltered(
            @Param("siteId") Long siteId,
            @Param("categoryLower") String categoryLower,
            @Param("categorySlug") String categorySlug,
            @Param("tagQuotePattern") String tagQuotePattern,
            @Param("keywordPattern") String keywordPattern
    );

    /**
     * #76：按已发布查询列数据库分页（仅取当页轻量字段，稳定排序 last_published_time DESC, id DESC，零全站加载）。
     */
    @Select("""
            <script>
            SELECT id, slug, published_name, published_model_no, published_category_name,
                   published_tags_json, published_summary, published_cover_asset_id,
                   published_image_count, published_version_no, last_published_time
            FROM site_product
            WHERE site_id = #{siteId}
              AND publish_status = 'PUBLISHED'
              AND published_snapshot_json IS NOT NULL
              AND is_deleted = 0
              <if test="categoryLower != null and categoryLower != ''">
                AND (LOWER(published_category_name) = #{categoryLower} OR published_category_slug = #{categorySlug})
              </if>
              <if test="tagQuotePattern != null and tagQuotePattern != ''">
                AND LOWER(COALESCE(published_tags_json, '')) LIKE #{tagQuotePattern}
              </if>
              <if test="keywordPattern != null and keywordPattern != ''">
                AND (LOWER(published_name) LIKE #{keywordPattern}
                     OR LOWER(published_model_no) LIKE #{keywordPattern}
                     OR LOWER(published_summary) LIKE #{keywordPattern})
              </if>
            ORDER BY last_published_time DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<SiteProduct> selectPublishedFilteredPage(
            @Param("siteId") Long siteId,
            @Param("categoryLower") String categoryLower,
            @Param("categorySlug") String categorySlug,
            @Param("tagQuotePattern") String tagQuotePattern,
            @Param("keywordPattern") String keywordPattern,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    /**
     * #76：数据库层按已发布分类聚合产品数。
     */
    @Select("""
            SELECT published_category_name AS categoryName, COUNT(1) AS cnt
            FROM site_product
            WHERE site_id = #{siteId}
              AND publish_status = 'PUBLISHED'
              AND published_snapshot_json IS NOT NULL
              AND is_deleted = 0
              AND published_category_name IS NOT NULL
              AND published_category_name <> ''
            GROUP BY published_category_name
            """)
    List<Map<String, Object>> aggregatePublishedCategoryCounts(@Param("siteId") Long siteId);

    /**
     * #76：数据库层读取去重后的已发布标签 JSON 集合（避免全量加载产品快照）。
     */
    @Select("""
            SELECT DISTINCT published_tags_json
            FROM site_product
            WHERE site_id = #{siteId}
              AND publish_status = 'PUBLISHED'
              AND published_snapshot_json IS NOT NULL
              AND is_deleted = 0
              AND published_tags_json IS NOT NULL
              AND published_tags_json <> ''
              AND published_tags_json <> '[]'
            """)
    List<String> selectDistinctPublishedTagsJson(@Param("siteId") Long siteId);
}
