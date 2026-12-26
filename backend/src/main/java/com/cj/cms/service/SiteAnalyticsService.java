package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.entity.SiteVisitEvent;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteInquiryMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteVisitEventMapper;
import com.cj.cms.security.AuthPrincipal;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 逐页访问与来源分析（#66）、工作空间询盘转化看板（#67）及按站点时区导出访问明细（#68）服务。
 */
@Service
public class SiteAnalyticsService {

    private static final DateTimeFormatter LOCAL_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern BOT_UA_PATTERN = Pattern.compile(
            "(?i)(googlebot|bingbot|gptbot|claudebot|perplexitybot|ccbot|bytespider|baiduspider|yandexbot|slurp|duckduckbot|crawler|spider|headlesschrome|bot/)"
    );
    private static final Set<String> AI_REFERRER_HOSTS = Set.of(
            "chatgpt.com", "chat.openai.com", "perplexity.ai", "www.perplexity.ai",
            "claude.ai", "gemini.google.com", "copilot.microsoft.com", "kimi.moonshot.cn", "chat.deepseek.com"
    );
    private static final Set<String> SEARCH_HOSTS = Set.of(
            "google.com", "www.google.com", "bing.com", "www.bing.com", "baidu.com", "www.baidu.com", "duckduckgo.com", "yahoo.com"
    );
    private static final Set<String> SOCIAL_HOSTS = Set.of(
            "linkedin.com", "www.linkedin.com", "facebook.com", "www.facebook.com", "youtube.com", "www.youtube.com",
            "x.com", "twitter.com", "instagram.com", "tiktok.com", "wa.me"
    );

    private final SiteMapper siteMapper;
    private final SiteCustomDomainMapper domainMapper;
    private final SiteVisitEventMapper visitMapper;
    private final SiteInquiryMapper inquiryMapper;
    private final SitePagePublishService sitePagePublishService;

    public SiteAnalyticsService(
            SiteMapper siteMapper,
            SiteCustomDomainMapper domainMapper,
            SiteVisitEventMapper visitMapper,
            SiteInquiryMapper inquiryMapper,
            SitePagePublishService sitePagePublishService
    ) {
        this.siteMapper = siteMapper;
        this.domainMapper = domainMapper;
        this.visitMapper = visitMapper;
        this.inquiryMapper = inquiryMapper;
        this.sitePagePublishService = sitePagePublishService;
    }

    /**
     * #66：记录公开站点页面访问事件：
     * - 精确区分爬虫（isBot=1, CRAWLER）与 AI 引荐访客（isBot=0, AI_REFERRAL）；
     * - 站内跳转自动继承同 session 首跳来源，绝不丢失来源归因；
     * - 支持传入精确 UTC 时间戳（用于跨日/跨时区边界验收，默认当前 UTC）。
     */
    public Map<String, Object> recordPublicVisit(
            String rawHost,
            String path,
            String visitorId,
            String sessionId,
            String countryRegion,
            String deviceType,
            String referrerUrl,
            String userAgent,
            LocalDateTime occurredAtUtc
    ) {
        String host = SitePagePublishService.normalizeHost(rawHost);
        Site site = sitePagePublishService.findPublicSiteByHost(host);
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }

        String safeVisitor = (visitorId == null || visitorId.isBlank()) ? "anon-" + System.nanoTime() : visitorId.trim();
        String safeSession = sessionId == null ? "" : sessionId.trim();
        String safePath = SitePagePublishService.normalizePath(path);
        String safeUa = userAgent == null ? "" : userAgent.trim();
        String safeRegion = (countryRegion == null || countryRegion.isBlank()) ? "UNKNOWN" : countryRegion.trim().toUpperCase(Locale.ROOT);
        String safeDevice = normalizeDevice(deviceType, safeUa);

        boolean isBot = BOT_UA_PATTERN.matcher(safeUa).find();
        String refHost = extractHost(referrerUrl);
        String source;

        if (isBot) {
            source = "CRAWLER";
        } else {
            boolean internalReferrer = !refHost.isEmpty() && isSiteOwnHost(site, refHost);
            if (internalReferrer || refHost.isEmpty()) {
                // 站内跳转不丢来源：若同 session 已有非直连初始来源，继承首跳来源与 referrerHost（#66）
                SiteVisitEvent first = safeSession.isEmpty() ? null : visitMapper.selectOne(
                        new LambdaQueryWrapper<SiteVisitEvent>()
                                .eq(SiteVisitEvent::getSiteId, site.getId())
                                .eq(SiteVisitEvent::getSessionId, safeSession)
                                .eq(SiteVisitEvent::getIsBot, 0)
                                .orderByAsc(SiteVisitEvent::getOccurredAt)
                                .orderByAsc(SiteVisitEvent::getId)
                                .last("LIMIT 1")
                );
                if (first != null) {
                    source = first.getTrafficSource();
                    refHost = first.getReferrerHost();
                } else {
                    source = "DIRECT";
                    refHost = "";
                }
            } else {
                source = classifyExternalReferrer(refHost);
            }
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime eventTime = occurredAtUtc == null ? now : occurredAtUtc;

        SiteVisitEvent event = new SiteVisitEvent();
        event.setWorkspaceId(site.getWorkspaceId());
        event.setSiteId(site.getId());
        event.setVisitorId(safeVisitor);
        event.setSessionId(safeSession);
        event.setPagePath(safePath);
        event.setCountryRegion(safeRegion);
        event.setDeviceType(safeDevice);
        event.setReferrerHost(refHost);
        event.setTrafficSource(source);
        event.setIsBot(isBot ? 1 : 0);
        event.setUserAgent(safeUa.length() > 500 ? safeUa.substring(0, 500) : safeUa);
        event.setOccurredAt(eventTime);
        event.setCreateUserId(0L);
        event.setUpdateUserId(0L);
        event.setCreateTime(now);
        event.setUpdateTime(now);
        event.setIsDeleted(0);
        visitMapper.insert(event);

        return Map.of(
                "id", String.valueOf(event.getId()),
                "siteId", String.valueOf(site.getId()),
                "trafficSource", event.getTrafficSource(),
                "isBot", isBot,
                "referrerHost", event.getReferrerHost()
        );
    }

    /**
     * #66 & #68：按站点时区查询逐页访问分析（时段、路径、地区、设备、来源、PV、UV、AI 引荐与爬虫独立统计）。
     */
    public Map<String, Object> getSiteAnalyticsSummary(
            Long siteId,
            String startDate,
            String endDate,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        ZoneId zone = resolveZone(site.getTimezone());
        UtcRange range = resolveUtcRange(startDate, endDate, zone);

        List<SiteVisitEvent> events = querySiteEvents(site.getId(), range);
        long pv = 0L;
        long crawlerHits = 0L;
        long aiReferralPv = 0L;
        Set<String> uvSet = new HashSet<>();
        Map<String, Long> byPathPv = new LinkedHashMap<>();
        Map<String, Set<String>> byPathUv = new HashMap<>();
        Map<String, Long> bySource = new LinkedHashMap<>();
        Map<String, Long> byDevice = new LinkedHashMap<>();
        Map<String, Long> byRegion = new LinkedHashMap<>();
        Map<String, Long> byDate = new LinkedHashMap<>();

        for (SiteVisitEvent ev : events) {
            if (ev.getIsBot() != null && ev.getIsBot() == 1) {
                crawlerHits++;
                bySource.merge("CRAWLER", 1L, Long::sum);
                continue;
            }
            pv++;
            uvSet.add(ev.getVisitorId());
            if ("AI_REFERRAL".equals(ev.getTrafficSource())) {
                aiReferralPv++;
            }
            byPathPv.merge(ev.getPagePath(), 1L, Long::sum);
            byPathUv.computeIfAbsent(ev.getPagePath(), k -> new HashSet<>()).add(ev.getVisitorId());
            bySource.merge(ev.getTrafficSource(), 1L, Long::sum);
            byDevice.merge(ev.getDeviceType(), 1L, Long::sum);
            byRegion.merge(ev.getCountryRegion(), 1L, Long::sum);
            String localDay = ev.getOccurredAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate().toString();
            byDate.merge(localDay, 1L, Long::sum);
        }

        List<Map<String, Object>> pageStats = byPathPv.entrySet().stream()
                .map(e -> Map.<String, Object>of(
                        "path", e.getKey(),
                        "pv", e.getValue(),
                        "uv", byPathUv.getOrDefault(e.getKey(), Set.of()).size()
                ))
                .toList();

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("siteId", String.valueOf(site.getId()));
        resp.put("timezone", zone.getId());
        resp.put("startDate", range.startDateStr());
        resp.put("endDate", range.endDateStr());
        resp.put("pv", pv);
        resp.put("uv", uvSet.size());
        resp.put("aiReferralPv", aiReferralPv);
        resp.put("crawlerHits", crawlerHits);
        resp.put("byPage", pageStats);
        resp.put("bySource", bySource);
        resp.put("byDevice", byDevice);
        resp.put("byRegion", byRegion);
        resp.put("byDate", byDate);
        return resp;
    }

    /**
     * #68：分页查询按站点时区过滤后的访问明细列表。
     */
    public Map<String, Object> listSiteVisits(
            Long siteId,
            String startDate,
            String endDate,
            int page,
            int pageSize,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        ZoneId zone = resolveZone(site.getTimezone());
        UtcRange range = resolveUtcRange(startDate, endDate, zone);

        List<SiteVisitEvent> all = querySiteEvents(site.getId(), range);
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());

        List<Map<String, Object>> items = all.subList(from, to).stream().map(ev -> {
            ZonedDateTime localTime = ev.getOccurredAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", String.valueOf(ev.getId()));
            row.put("visitorId", ev.getVisitorId());
            row.put("sessionId", ev.getSessionId());
            row.put("pagePath", ev.getPagePath());
            row.put("countryRegion", ev.getCountryRegion());
            row.put("deviceType", ev.getDeviceType());
            row.put("referrerHost", ev.getReferrerHost());
            row.put("trafficSource", ev.getTrafficSource());
            row.put("isBot", ev.getIsBot() != null && ev.getIsBot() == 1);
            row.put("occurredAtUtc", ev.getOccurredAt().toString() + "Z");
            row.put("occurredAtLocal", localTime.format(LOCAL_FMT));
            row.put("localDate", localTime.toLocalDate().toString());
            return row;
        }).toList();

        return Map.of(
                "siteId", String.valueOf(site.getId()),
                "timezone", zone.getId(),
                "total", all.size(),
                "page", safePage,
                "pageSize", safeSize,
                "items", items
        );
    }

    /**
     * #68：按站点时区全量导出符合日期筛选条件的访问明细 Excel（包含跨分页全部数据，且 UTC 时间点不变）。
     */
    public byte[] exportSiteVisitsExcel(Long siteId, String startDate, String endDate, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        ZoneId zone = resolveZone(site.getTimezone());
        UtcRange range = resolveUtcRange(startDate, endDate, zone);
        List<SiteVisitEvent> all = querySiteEvents(site.getId(), range);

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("访问明细");
            Row header = sheet.createRow(0);
            String[] cols = {"事件ID", "当地日期(" + zone.getId() + ")", "当地时间(" + zone.getId() + ")", "UTC时间点", "路径", "访客ID", "来源类型", "来源域名", "地区", "设备", "是否爬虫"};
            for (int i = 0; i < cols.length; i++) header.createCell(i).setCellValue(cols[i]);

            int r = 1;
            for (SiteVisitEvent ev : all) {
                ZonedDateTime local = ev.getOccurredAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone);
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(String.valueOf(ev.getId()));
                row.createCell(1).setCellValue(local.toLocalDate().toString());
                row.createCell(2).setCellValue(local.format(LOCAL_FMT));
                row.createCell(3).setCellValue(ev.getOccurredAt().toString() + "Z");
                row.createCell(4).setCellValue(ev.getPagePath());
                row.createCell(5).setCellValue(ev.getVisitorId());
                row.createCell(6).setCellValue(ev.getTrafficSource());
                row.createCell(7).setCellValue(ev.getReferrerHost());
                row.createCell(8).setCellValue(ev.getCountryRegion());
                row.createCell(9).setCellValue(ev.getDeviceType());
                row.createCell(10).setCellValue(ev.getIsBot() != null && ev.getIsBot() == 1 ? "是" : "否");
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw BusinessException.badRequest("导出访问明细 Excel 失败");
        }
    }

    /**
     * #67：工作空间询盘转化看板：
     * - 汇总所选站点 UV（按站点分别统计后相加：同一访客访问两个站点合计 2 UV）；
     * - 汇总询盘访客数（同站同一访客/邮箱多次提交仅计 1 个询盘访客，重复提交不重复计人）；
     * - 转化率 = round(inquiryVisitorCount * 100 / totalUv, 2)（如 5 / 120 = 4.17%）。
     */
    public Map<String, Object> getWorkspaceConversionDashboard(
            List<Long> selectedSiteIds,
            String startDate,
            String endDate,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        List<Site> wsSites = siteMapper.selectList(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getWorkspaceId, workspaceId)
                        .orderByAsc(Site::getId)
        );
        List<Site> targetSites = (selectedSiteIds == null || selectedSiteIds.isEmpty())
                ? wsSites
                : wsSites.stream().filter(s -> selectedSiteIds.contains(s.getId())).toList();

        long totalPv = 0L;
        long totalUv = 0L;
        long totalInquiries = 0L;
        long totalInquiryVisitors = 0L;
        List<Map<String, Object>> perSiteBreakdown = new ArrayList<>();

        for (Site site : targetSites) {
            ZoneId zone = resolveZone(site.getTimezone());
            UtcRange range = resolveUtcRange(startDate, endDate, zone);

            List<SiteVisitEvent> visits = querySiteEvents(site.getId(), range);
            long sitePv = 0L;
            Set<String> siteUvSet = new HashSet<>();
            for (SiteVisitEvent ev : visits) {
                if (ev.getIsBot() != null && ev.getIsBot() == 1) continue;
                sitePv++;
                siteUvSet.add(ev.getVisitorId());
            }

            LambdaQueryWrapper<SiteInquiry> iqQuery = new LambdaQueryWrapper<SiteInquiry>()
                    .eq(SiteInquiry::getWorkspaceId, workspaceId)
                    .eq(SiteInquiry::getSiteId, site.getId());
            if (range.startUtc() != null) iqQuery.ge(SiteInquiry::getCreateTime, range.startUtc());
            if (range.endExclusiveUtc() != null) iqQuery.lt(SiteInquiry::getCreateTime, range.endExclusiveUtc());
            List<SiteInquiry> inquiries = inquiryMapper.selectList(iqQuery);

            Set<String> inquiryVisitorKeys = new HashSet<>();
            for (SiteInquiry iq : inquiries) {
                String dedupKey = (iq.getVisitorKey() != null && !iq.getVisitorKey().isBlank())
                        ? "vk:" + iq.getVisitorKey().trim()
                        : "em:" + (iq.getBuyerEmail() == null ? String.valueOf(iq.getId()) : iq.getBuyerEmail().trim().toLowerCase(Locale.ROOT));
                inquiryVisitorKeys.add(dedupKey);
            }

            long siteUv = siteUvSet.size();
            long siteIqVisitors = inquiryVisitorKeys.size();
            totalPv += sitePv;
            totalUv += siteUv;
            totalInquiries += inquiries.size();
            totalInquiryVisitors += siteIqVisitors;

            perSiteBreakdown.add(Map.of(
                    "siteId", String.valueOf(site.getId()),
                    "siteName", site.getName(),
                    "pv", sitePv,
                    "uv", siteUv,
                    "inquiryCount", inquiries.size(),
                    "inquiryVisitorCount", siteIqVisitors,
                    "conversionRatePercent", calcRate(siteIqVisitors, siteUv)
            ));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("selectedSiteCount", targetSites.size());
        result.put("totalPv", totalPv);
        result.put("totalUv", totalUv);
        result.put("totalInquiries", totalInquiries);
        result.put("inquiryVisitorCount", totalInquiryVisitors);
        result.put("conversionRatePercent", calcRate(totalInquiryVisitors, totalUv));
        result.put("sites", perSiteBreakdown);
        return result;
    }

    private BigDecimal calcRate(long numerator, long denominator) {
        if (denominator <= 0L) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerator)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private List<SiteVisitEvent> querySiteEvents(Long siteId, UtcRange range) {
        LambdaQueryWrapper<SiteVisitEvent> q = new LambdaQueryWrapper<SiteVisitEvent>()
                .eq(SiteVisitEvent::getSiteId, siteId);
        if (range.startUtc() != null) q.ge(SiteVisitEvent::getOccurredAt, range.startUtc());
        if (range.endExclusiveUtc() != null) q.lt(SiteVisitEvent::getOccurredAt, range.endExclusiveUtc());
        q.orderByDesc(SiteVisitEvent::getOccurredAt).orderByDesc(SiteVisitEvent::getId);
        return visitMapper.selectList(q);
    }

    private boolean isSiteOwnHost(Site site, String host) {
        if (host.equalsIgnoreCase(site.getTestDomain())) return true;
        Long cnt = domainMapper.selectCount(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getSiteId, site.getId())
                        .eq(SiteCustomDomain::getDomainName, host.toLowerCase(Locale.ROOT))
        );
        return cnt != null && cnt > 0L;
    }

    private String classifyExternalReferrer(String refHost) {
        String h = refHost.toLowerCase(Locale.ROOT);
        if (AI_REFERRER_HOSTS.contains(h) || h.endsWith(".openai.com") || h.endsWith(".perplexity.ai")) {
            return "AI_REFERRAL";
        }
        if (SEARCH_HOSTS.contains(h) || h.contains("google.") || h.contains("bing.") || h.contains("baidu.")) {
            return "SEARCH";
        }
        if (SOCIAL_HOSTS.contains(h)) {
            return "SOCIAL";
        }
        return "REFERRAL";
    }

    private String extractHost(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return "";
        try {
            String trimmed = rawUrl.trim();
            URI uri = URI.create(trimmed.contains("://") ? trimmed : "https://" + trimmed);
            return uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception ex) {
            return "";
        }
    }

    private String normalizeDevice(String explicit, String ua) {
        if (explicit != null && !explicit.isBlank()) {
            String d = explicit.trim().toUpperCase(Locale.ROOT);
            if ("MOBILE".equals(d) || "TABLET".equals(d) || "DESKTOP".equals(d)) return d;
        }
        String lower = ua == null ? "" : ua.toLowerCase(Locale.ROOT);
        if (lower.contains("ipad") || lower.contains("tablet")) return "TABLET";
        if (lower.contains("mobile") || lower.contains("iphone") || lower.contains("android")) return "MOBILE";
        return "DESKTOP";
    }

    private ZoneId resolveZone(String tz) {
        try {
            return (tz == null || tz.isBlank()) ? ZoneId.of("Asia/Shanghai") : ZoneId.of(tz.trim());
        } catch (Exception ex) {
            return ZoneId.of("Asia/Shanghai");
        }
    }

    private UtcRange resolveUtcRange(String startDateStr, String endDateStr, ZoneId zone) {
        LocalDateTime startUtc = null;
        LocalDateTime endExclUtc = null;
        if (startDateStr != null && !startDateStr.isBlank()) {
            LocalDate d = LocalDate.parse(startDateStr.trim());
            startUtc = d.atStartOfDay(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        }
        if (endDateStr != null && !endDateStr.isBlank()) {
            LocalDate d = LocalDate.parse(endDateStr.trim());
            endExclUtc = d.plusDays(1).atStartOfDay(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        }
        return new UtcRange(startUtc, endExclUtc, startDateStr == null ? "" : startDateStr, endDateStr == null ? "" : endDateStr);
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectById(siteId);
        if (site == null || !workspaceId.equals(site.getWorkspaceId())) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private record UtcRange(LocalDateTime startUtc, LocalDateTime endExclusiveUtc, String startDateStr, String endDateStr) {}
}
