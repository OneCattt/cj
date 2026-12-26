package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.SiteVisitEvent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 站点访问事件表 Mapper（Issues #66–#68、#77 数据库聚合与分页下推）。
 */
public interface SiteVisitEventMapper extends BaseMapper<SiteVisitEvent> {

    /**
     * #77：按站点与 UTC 时间范围统计真实访客总 PV、去重 UV 与 AI 引荐 PV（过滤爬虫与逻辑删除记录）。
     */
    @Select("""
            <script>
            SELECT COUNT(1) AS pv,
                   COUNT(DISTINCT visitor_id) AS uv,
                   COALESCE(SUM(CASE WHEN traffic_source = 'AI_REFERRAL' THEN 1 ELSE 0 END), 0) AS aiReferralPv
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            </script>
            """)
    Map<String, Object> aggregateHumanTotals(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：统计爬虫访问次数（独立统计，不计入真实访客 PV/UV）。
     */
    @Select("""
            <script>
            SELECT COUNT(1)
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 1
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            </script>
            """)
    long countCrawlerHits(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：按页面路径聚合真实访客 PV 与去重 UV。
     */
    @Select("""
            <script>
            SELECT page_path AS pagePath,
                   COUNT(1) AS pv,
                   COUNT(DISTINCT visitor_id) AS uv
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            GROUP BY page_path
            ORDER BY pv DESC, page_path ASC
            </script>
            """)
    List<Map<String, Object>> aggregateByPage(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：按流量来源聚合真实访客 PV。
     */
    @Select("""
            <script>
            SELECT traffic_source AS bucketKey, COUNT(1) AS cnt
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            GROUP BY traffic_source
            ORDER BY cnt DESC, bucketKey ASC
            </script>
            """)
    List<Map<String, Object>> aggregateBySource(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：按设备类型聚合真实访客 PV。
     */
    @Select("""
            <script>
            SELECT device_type AS bucketKey, COUNT(1) AS cnt
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            GROUP BY device_type
            ORDER BY cnt DESC, bucketKey ASC
            </script>
            """)
    List<Map<String, Object>> aggregateByDevice(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：按访客地区聚合真实访客 PV。
     */
    @Select("""
            <script>
            SELECT country_region AS bucketKey, COUNT(1) AS cnt
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            GROUP BY country_region
            ORDER BY cnt DESC, bucketKey ASC
            </script>
            """)
    List<Map<String, Object>> aggregateByRegion(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：按 UTC 15 分钟时间桶聚合真实访客 PV，供服务层无损换算至任意 IANA 站点时区（含夏令时及半/刻钟时区）且不加载原始明细。
     */
    @Select("""
            <script>
            SELECT EXTRACT(YEAR FROM occurred_at) AS yr,
                   EXTRACT(MONTH FROM occurred_at) AS mo,
                   EXTRACT(DAY FROM occurred_at) AS dy,
                   EXTRACT(HOUR FROM occurred_at) AS hr,
                   FLOOR(EXTRACT(MINUTE FROM occurred_at) / 15) AS qtr,
                   COUNT(1) AS cnt
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              AND is_bot = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            GROUP BY EXTRACT(YEAR FROM occurred_at),
                     EXTRACT(MONTH FROM occurred_at),
                     EXTRACT(DAY FROM occurred_at),
                     EXTRACT(HOUR FROM occurred_at),
                     FLOOR(EXTRACT(MINUTE FROM occurred_at) / 15)
            ORDER BY yr DESC, mo DESC, dy DESC, hr DESC, qtr DESC
            </script>
            """)
    List<Map<String, Object>> aggregateHumanByUtcQuarterHour(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：统计指定站点与时间范围内的访问明细总条数（含真实访客与爬虫，与原明细列表口径一致）。
     */
    @Select("""
            <script>
            SELECT COUNT(1)
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            </script>
            """)
    long countSiteVisits(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc
    );

    /**
     * #77：数据库层分页查询访问明细（稳定排序 occurred_at DESC, id DESC）。
     */
    @Select("""
            <script>
            SELECT id, workspace_id, site_id, visitor_id, session_id, page_path,
                   country_region, device_type, referrer_host, traffic_source,
                   is_bot, occurred_at
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
            ORDER BY occurred_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<SiteVisitEvent> selectSiteVisitsPage(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    /**
     * #77：基于 (occurred_at, id) 游标的分批导出查询，支持全量范围恒定内存流式导出。
     */
    @Select("""
            <script>
            SELECT id, workspace_id, site_id, visitor_id, session_id, page_path,
                   country_region, device_type, referrer_host, traffic_source,
                   is_bot, occurred_at
            FROM site_visit_event
            WHERE site_id = #{siteId}
              AND is_deleted = 0
              <if test="startUtc != null">AND occurred_at &gt;= #{startUtc}</if>
              <if test="endExclusiveUtc != null">AND occurred_at &lt; #{endExclusiveUtc}</if>
              <if test="cursorTime != null">
                AND (occurred_at &lt; #{cursorTime} OR (occurred_at = #{cursorTime} AND id &lt; #{cursorId}))
              </if>
            ORDER BY occurred_at DESC, id DESC
            LIMIT #{limit}
            </script>
            """)
    List<SiteVisitEvent> selectSiteVisitsBatch(
            @Param("siteId") Long siteId,
            @Param("startUtc") LocalDateTime startUtc,
            @Param("endExclusiveUtc") LocalDateTime endExclusiveUtc,
            @Param("cursorTime") LocalDateTime cursorTime,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit
    );
}
