package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.AiTask;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AI 任务持久化 Mapper（Issues #53–#59）。
 */
public interface AiTaskMapper extends BaseMapper<AiTask> {

    /**
     * 按任务 ID 与工作空间加悲观行锁查询，防止并发重复结算或重复释放。
     */
    @Select("SELECT * FROM ai_task WHERE id = #{id} AND workspace_id = #{workspaceId} AND is_deleted = 0 FOR UPDATE")
    AiTask selectOwnedForUpdate(@Param("id") Long id, @Param("workspaceId") Long workspaceId);
}
