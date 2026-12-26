package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SiteInquiry;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 买家询盘收件表 Mapper（含 Issue #77 站点询盘转化数据库聚合查询）。
 */
public interface SiteInquiryMapper extends BaseMapper<SiteInquiry> {

    /**
     * #77：按工作空间、站点与 UTC 时间范围统计询盘总条数与去重询盘访客数。
     * 去重口径与原逻辑严格一致：优先按非空 visitor_key 去重，否则按小写 buyer_email 去重，兜底按主键 ID。
     */
    @Select("""
            <script>
            SELECT COUNT(1) AS inquiryCount,
                   COUNT(DISTINCT CASE
                       WHEN visitor_key IS NOT NULL AND TRIM(visitor_key) &lt;&gt; '' THEN CONCAT('vk:', TRIM(visitor_key))
                       WHEN buyer_email IS NOT NULL AND TRIM(buyer_email) &lt;&gt; '' THEN CONCAT('em:', LOWER(TRIM(buyer_email)))
                       ELSE CONCAT('id:', id)
                   END) AS inquiryVisitorCount
            FROM site_inquiry
            WHERE workspace_id = #{workspaceId}
              AND site_id = #{siteId}
              AND is_deleted = 0
              <if test="startUtc != null">AND create_time &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND create_time &lt; #{endExclusiveUtc}</if>
            </script>
            """)
    Map<String, Object> aggregateSiteConversion(
            @Param("workspaceId") Long workspaceId,
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );
}
